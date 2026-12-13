// Author: Sandeep Belgavi
package dev.belgavi.adk;

import java.nio.file.Path;
import java.sql.*;

/** Local transactional draft service. Identity is trusted input, not authentication. */
public final class DeskStore {
  public record Request(String tenant, String key, String caseId, boolean mayDraft) {
    public Request {
      if (tenant == null || !tenant.matches("[a-z][a-z0-9-]{0,31}")
          || key == null || !key.matches("[A-Za-z0-9_-]{1,64}")
          || caseId == null || !caseId.matches("CASE-[0-9]{4}"))
        throw new IllegalArgumentException("invalid_request");
    }
  }
  public record Receipt(String state, String caseId, String draft) {}
  public enum Fault { NONE, BEFORE_COMMIT, AFTER_COMMIT }
  private final String url;

  public DeskStore(Path database) throws SQLException {
    url = "jdbc:sqlite:" + database.toAbsolutePath();
    try (var c = connect(); var s = c.createStatement()) {
      s.executeUpdate("CREATE TABLE IF NOT EXISTS receipts (tenant TEXT NOT NULL, op_key TEXT NOT NULL, case_id TEXT NOT NULL, state TEXT NOT NULL, PRIMARY KEY(tenant,op_key))");
      s.executeUpdate("CREATE TABLE IF NOT EXISTS drafts (tenant TEXT NOT NULL, op_key TEXT NOT NULL, body TEXT NOT NULL, PRIMARY KEY(tenant,op_key))");
    }
  }

  private Connection connect() throws SQLException {
    var c = DriverManager.getConnection(url);
    try (var s = c.createStatement()) { s.execute("PRAGMA busy_timeout=5000"); }
    catch (SQLException e) { c.close(); throw e; }
    return c;
  }

  public Receipt prepare(Request r, Fault fault) throws SQLException {
    // Recheck current permission before returning even a previously committed draft.
    if (!r.mayDraft()) return new Receipt("denied", r.caseId(), "");
    try (var c = connect(); var tx = c.createStatement()) {
      tx.execute("BEGIN IMMEDIATE");
      boolean committed = false;
      try {
        Receipt receipt = find(c, r);
        if (receipt == null) {
          // Only the demo tenant owns the synthetic records. Absence is deliberately opaque.
          var data = new HelpDeskTools().lookupCase(r.caseId());
          boolean found = r.tenant().equals("demo") && !data.containsKey("error");
          String state = found ? "done" : "abstained";
          String body = found ? "Case " + r.caseId() + " is " + data.get("status")
              + ". Human review required; no message sent." : "";
          if (found) {
            try (var s = c.prepareStatement("INSERT INTO drafts VALUES(?,?,?)")) {
              s.setString(1,r.tenant()); s.setString(2,r.key()); s.setString(3,body); s.executeUpdate();
            }
          }
          if (fault == Fault.BEFORE_COMMIT) throw new IllegalStateException("injected_before_commit");
          try (var s = c.prepareStatement("INSERT INTO receipts VALUES(?,?,?,?)")) {
            s.setString(1,r.tenant()); s.setString(2,r.key()); s.setString(3,r.caseId());
            s.setString(4,state); s.executeUpdate();
          }
          receipt = new Receipt(state, r.caseId(), body);
        }
        tx.execute("COMMIT");
        committed = true;
        if (fault == Fault.AFTER_COMMIT) throw new IllegalStateException("injected_lost_response");
        return receipt;
      } finally {
        if (!committed) tx.execute("ROLLBACK");
      }
    }
  }

  private Receipt find(Connection c, Request r) throws SQLException {
    try (var s = c.prepareStatement("SELECT r.case_id,r.state,COALESCE(d.body,'') FROM receipts r LEFT JOIN drafts d ON r.tenant=d.tenant AND r.op_key=d.op_key WHERE r.tenant=? AND r.op_key=?")) {
      s.setString(1,r.tenant()); s.setString(2,r.key());
      try (var rows = s.executeQuery()) {
        if (!rows.next()) return null;
        if (!rows.getString(1).equals(r.caseId())) throw new IllegalArgumentException("intent_conflict");
        return new Receipt(rows.getString(2), rows.getString(1), rows.getString(3));
      }
    }
  }

  public int draftCount(String tenant) throws SQLException {
    try (var c = connect(); var s = c.prepareStatement("SELECT count(*) FROM drafts WHERE tenant=?")) {
      s.setString(1,tenant);
      try (var r = s.executeQuery()) { r.next(); return r.getInt(1); }
    }
  }
}
