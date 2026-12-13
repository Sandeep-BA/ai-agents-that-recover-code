// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import java.nio.file.Path;
import java.sql.*;
import java.util.*;

/**
 * Local business state, not an ADK session backend.
 * All amounts are integer minor units of the synthetic currency.
 */
public final class SupportStore {
  public record Actor(String tenant, String name, boolean approver) {
    public Actor {
      if (!safe(tenant) || !safe(name))
        throw new IllegalArgumentException("invalid_actor");
    }
  }
  public record Operation(String tenant, String key, int amount,
      int version, String state, int attempts, String receipt) {}
  private final JdbcBackend backend;

  public SupportStore(Path file) throws SQLException {
    this(JdbcBackend.sqlite(file));
  }
  public SupportStore(JdbcBackend backend) throws SQLException {
    this.backend = backend;
    backend.initializeSchema();
    try (var c = open(); var s = c.createStatement()) {
      s.executeUpdate("""
          CREATE TABLE IF NOT EXISTS orders(
            tenant TEXT PRIMARY KEY, version INTEGER NOT NULL,
            balance INTEGER NOT NULL CHECK(balance >= 0))
          """);
      s.executeUpdate("""
          CREATE TABLE IF NOT EXISTS operations(
            tenant TEXT, op_key TEXT, amount INTEGER NOT NULL,
            version INTEGER NOT NULL, state TEXT NOT NULL,
            attempts INTEGER NOT NULL DEFAULT 0, receipt TEXT,
            approved_by TEXT, PRIMARY KEY(tenant,op_key))
          """);
      s.executeUpdate(("""
          CREATE TABLE IF NOT EXISTS audit(
            id INTEGER PRIMARY KEY, tenant TEXT, op_key TEXT,
            kind TEXT, actor TEXT, created TEXT
              DEFAULT CURRENT_TIMESTAMP)
          """).replace("id INTEGER PRIMARY KEY", backend.postgres()
              ? "id BIGSERIAL PRIMARY KEY" : "id INTEGER PRIMARY KEY")
              .replace("created TEXT", backend.postgres() ? "created TIMESTAMP" : "created TEXT"));
      s.executeUpdate("""
          CREATE TABLE IF NOT EXISTS memory(
            tenant TEXT, name TEXT, value TEXT, expires BIGINT,
            PRIMARY KEY(tenant,name))
          """);
    }
  }
  static boolean safe(String value) {
    return value != null && value.matches("[A-Za-z0-9_-]{1,64}");
  }
  Connection open() throws SQLException {
    return backend.open();
  }
  @FunctionalInterface
  interface Work<T> { T run(Connection c) throws SQLException; }
  private <T> T transaction(Work<T> work) throws SQLException {
    try (var c = open(); var s = c.createStatement()) {
      s.execute(backend.postgres() ? "BEGIN" : "BEGIN IMMEDIATE");
      // Serialize this teaching store's short write transactions in PostgreSQL.
      // An exclusive table lock is deliberately simple, not a scaling design.
      if (backend.postgres()) s.execute("LOCK TABLE orders,operations,audit,memory IN EXCLUSIVE MODE");
      try {
        T value = work.run(c);
        s.execute("COMMIT");
        return value;
      } catch (SQLException | RuntimeException e) {
        s.execute("ROLLBACK");
        throw e;
      }
    }
  }
  static int update(Connection c, String sql, Object... args)
      throws SQLException {
    try (var s = c.prepareStatement(sql)) {
      for (int i = 0; i < args.length; i++)
        s.setObject(i + 1, args[i]);
      return s.executeUpdate();
    }
  }
  static void audit(Connection c, Actor a, String key, String kind)
      throws SQLException {
    update(c, "INSERT INTO audit(tenant,op_key,kind,actor)"
        + " VALUES(?,?,?,?)", a.tenant(), key, kind, a.name());
  }
  public void seed(Actor a) throws SQLException {
    transaction(c -> update(c,
        "INSERT INTO orders VALUES(?,1,10000) ON CONFLICT DO NOTHING",
        a.tenant()));
  }
  public Map<String, Object> order(Actor a) throws SQLException {
    try (var c = open(); var s = c.prepareStatement(
        "SELECT version,balance FROM orders WHERE tenant=?")) {
      s.setString(1, a.tenant());
      try (var r = s.executeQuery()) {
        if (!r.next()) throw new IllegalArgumentException("not_found");
        return Map.of("version", r.getInt(1),
            "balance", r.getInt(2), "order", "ORDER-5001");
      }
    }
  }
  static Operation find(Connection c, Actor a, String key)
      throws SQLException {
    try (var s = c.prepareStatement(
        "SELECT * FROM operations WHERE tenant=? AND op_key=?")) {
      s.setString(1, a.tenant()); s.setString(2, key);
      try (var r = s.executeQuery()) {
        if (!r.next()) throw new IllegalArgumentException("not_found");
        return new Operation(a.tenant(), key, r.getInt("amount"),
            r.getInt("version"), r.getString("state"),
            r.getInt("attempts"), r.getString("receipt"));
      }
    }
  }
  public Operation get(Actor a, String key) throws SQLException {
    try (var c = open()) { return find(c, a, key); }
  }
  public Operation propose(Actor a, String key, int amount,
      int version) throws SQLException {
    if (!safe(key) || amount < 1 || amount > 2000 || version < 1)
      throw new IllegalArgumentException("invalid_proposal");
    return transaction(c -> {
      update(c, """
          INSERT INTO operations
          (tenant,op_key,amount,version,state) VALUES(?,?,?,?,'WAITING') ON CONFLICT DO NOTHING
          """, a.tenant(), key, amount, version);
      var op = find(c, a, key);
      if (op.amount() != amount || op.version() != version)
        throw new IllegalArgumentException("intent_conflict");
      audit(c, a, key, "proposal_seen");
      return op;
    });
  }
  public Operation approve(Actor a, String key) throws SQLException {
    if (!a.approver()) throw new SecurityException("approval_denied");
    return transaction(c -> {
      var op = find(c, a, key);
      if (!op.state().equals("WAITING")) return op;
      update(c, """
          UPDATE operations SET state='APPROVED',approved_by=?
          WHERE tenant=? AND op_key=?
          """, a.name(), a.tenant(), key);
      audit(c, a, key, "approved");
      return find(c, a, key);
    });
  }
  /** Atomically reserve the balance before contacting the provider. */
  public Operation reserve(Actor a, String key) throws SQLException {
    return transaction(c -> {
      var op = find(c, a, key);
      if (Set.of("RESERVED", "UNKNOWN", "DONE", "EXHAUSTED",
          "STALE").contains(op.state())) return op;
      if (!op.state().equals("APPROVED"))
        throw new SecurityException("approval_required");
      int changed = update(c, """
          UPDATE orders SET balance=balance-?,version=version+1
          WHERE tenant=? AND version=? AND balance>=?
          """, op.amount(), a.tenant(), op.version(), op.amount());
      update(c, """
          UPDATE operations SET state=? WHERE tenant=? AND op_key=?
          """, changed == 1 ? "RESERVED" : "STALE",
          a.tenant(), key);
      audit(c, a, key, changed == 1 ? "reserved" : "stale");
      return find(c, a, key);
    });
  }
  public Operation attempt(Actor a, String key) throws SQLException {
    return transaction(c -> {
      var op = find(c, a, key);
      if (!Set.of("RESERVED", "UNKNOWN").contains(op.state()))
        return op;
      if (op.attempts() >= 3) {
        update(c, "UPDATE operations SET state='EXHAUSTED'"
            + " WHERE tenant=? AND op_key=?", a.tenant(), key);
      } else {
        // UNKNOWN is committed BEFORE the potentially remote call.
        update(c, "UPDATE operations SET state='UNKNOWN',"
            + " attempts=attempts+1 WHERE tenant=? AND op_key=?",
            a.tenant(), key);
        audit(c, a, key, "attempt_started");
      }
      return find(c, a, key);
    });
  }
  public Operation complete(Actor a, String key, String receipt)
      throws SQLException {
    return transaction(c -> {
      var op = find(c, a, key);
      if (op.state().equals("DONE")) return op;
      if (!Set.of("UNKNOWN", "EXHAUSTED").contains(op.state()))
        throw new IllegalStateException("invalid_completion");
      update(c, "UPDATE operations SET state='DONE',receipt=?"
          + " WHERE tenant=? AND op_key=?", receipt, a.tenant(), key);
      audit(c, a, key, "completed");
      return find(c, a, key);
    });
  }
  public void remember(Actor a, String name, String value,
      long expires) throws SQLException {
    if (!safe(name) || value == null || value.length() > 200)
      throw new IllegalArgumentException("invalid_memory");
    transaction(c -> update(c, """
        INSERT INTO memory VALUES(?,?,?,?)
        ON CONFLICT(tenant,name) DO UPDATE
        SET value=excluded.value,expires=excluded.expires
        """, a.tenant(), name, value, expires));
  }
  public Optional<String> recall(Actor a, String name, long now)
      throws SQLException {
    try (var c = open(); var s = c.prepareStatement(
        "SELECT value FROM memory WHERE tenant=?"
            + " AND name=? AND expires>?")) {
      s.setString(1, a.tenant()); s.setString(2, name);
      s.setLong(3, now);
      try (var r = s.executeQuery()) {
        return r.next() ? Optional.of(r.getString(1))
            : Optional.empty();
      }
    }
  }
}
