// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import java.nio.file.Path;
import java.sql.*;
import java.util.Optional;

/** Separate durable provider simulator; no real money or payment API. */
public final class PaymentSandbox {
  public enum Fault { NONE, BEFORE_EFFECT, AFTER_EFFECT }
  public record Receipt(int amount, String id) {}
  private final JdbcBackend backend;
  public PaymentSandbox(Path file) throws SQLException {
    this(JdbcBackend.sqlite(file));
  }
  public PaymentSandbox(JdbcBackend backend) throws SQLException {
    this.backend = backend;
    backend.initializeSchema();
    try (var c = open(); var s = c.createStatement()) {
      s.executeUpdate("""
          CREATE TABLE IF NOT EXISTS payments(
            tenant TEXT, op_key TEXT, amount INTEGER,
            receipt TEXT, PRIMARY KEY(tenant,op_key))
          """);
    }
  }
  private Connection open() throws SQLException {
    return backend.open();
  }
  public Optional<Receipt> lookup(String tenant, String key)
      throws SQLException {
    try (var c = open(); var s = c.prepareStatement(
        "SELECT amount,receipt FROM payments"
            + " WHERE tenant=? AND op_key=?")) {
      s.setString(1, tenant); s.setString(2, key);
      try (var r = s.executeQuery()) {
        return r.next()
            ? Optional.of(new Receipt(r.getInt(1), r.getString(2)))
            : Optional.empty();
      }
    }
  }
  public Receipt refund(String tenant, String key, int amount,
      Fault fault) throws SQLException {
    if (fault == Fault.BEFORE_EFFECT)
      throw new IllegalStateException("provider_unavailable");
    // Autocommit is an independent durability boundary.
    try (var c = open()) {
      SupportStore.update(c,
          "INSERT INTO payments VALUES(?,?,?,?) ON CONFLICT DO NOTHING",
          tenant, key, amount, "receipt-" + tenant + "-" + key);
    }
    var receipt = lookup(tenant, key).orElseThrow();
    if (receipt.amount() != amount)
      throw new IllegalArgumentException("provider_intent_conflict");
    if (fault == Fault.AFTER_EFFECT)
      throw new IllegalStateException("provider_response_lost");
    return receipt;
  }
  public int count() throws SQLException {
    try (var c = open(); var s = c.createStatement();
        var r = s.executeQuery("SELECT COUNT(*) FROM payments")) {
      r.next(); return r.getInt(1);
    }
  }
}
