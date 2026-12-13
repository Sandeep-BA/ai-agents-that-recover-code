// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import java.nio.file.Path;
import java.sql.*;

/** Connection ownership for the SQLite starter and PostgreSQL extension. */
public record JdbcBackend(String url, String user, String password, String schema) {
  public JdbcBackend {
    if (url == null || !(url.startsWith("jdbc:sqlite:") || url.startsWith("jdbc:postgresql:")))
      throw new IllegalArgumentException("unsupported_database");
    if (schema == null || !schema.matches("[a-z][a-z0-9_]{0,62}"))
      throw new IllegalArgumentException("invalid_schema");
  }
  public static JdbcBackend sqlite(Path file) {
    return new JdbcBackend("jdbc:sqlite:" + file.toAbsolutePath(), null, null, "main");
  }
  public boolean postgres() { return url.startsWith("jdbc:postgresql:"); }
  @Override public String toString() { return "JdbcBackend[" + (postgres() ? "postgres" : "sqlite") + "]"; }
  public Connection open() throws SQLException {
    Connection c = postgres() ? DriverManager.getConnection(url, user, password)
        : DriverManager.getConnection(url);
    try (var s = c.createStatement()) {
      if (postgres()) {
        s.execute("SET search_path TO " + schema);
        s.execute("SET statement_timeout TO '10s'");
        s.execute("SET lock_timeout TO '5s'");
      } else {
        s.execute("PRAGMA busy_timeout=5000");
        s.execute("PRAGMA foreign_keys=ON");
      }
      return c;
    } catch (SQLException e) { c.close(); throw e; }
  }
  public void initializeSchema() throws SQLException {
    if (postgres()) try (var c=open(); var s=c.createStatement()) {
      s.execute("CREATE SCHEMA IF NOT EXISTS " + schema);
    }
  }
}
