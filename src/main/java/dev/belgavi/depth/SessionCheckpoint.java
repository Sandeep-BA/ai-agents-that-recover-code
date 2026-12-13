// Author: Sandeep Belgavi
package dev.belgavi.depth;

import com.google.adk.sessions.Session;
import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;
import java.util.*;

/**
 * Application checkpoint experiment, NOT a BaseSessionService implementation.
 * Session-only state: rejects app/user scopes rather than restoring them with wrong semantics.
 * Atomic SQL compare-and-swap prevents a stale writer from replacing a newer checkpoint.
 */
public final class SessionCheckpoint {
  public record Loaded(Session session, int revision) {}
  private final String url;
  public SessionCheckpoint(Path database) throws SQLException {
    url="jdbc:sqlite:"+database.toAbsolutePath();
    try(var c=open(); var s=c.createStatement()) {
      s.executeUpdate("""
          CREATE TABLE IF NOT EXISTS session_checkpoints(
            app TEXT NOT NULL, user_id TEXT NOT NULL, session_id TEXT NOT NULL,
            revision INTEGER NOT NULL, body TEXT NOT NULL,
            PRIMARY KEY(app,user_id,session_id))
          """);
    }
  }
  private Connection open() throws SQLException {
    var c=DriverManager.getConnection(url);
    try(var s=c.createStatement()) { s.execute("PRAGMA busy_timeout=5000"); }
    return c;
  }
  public int save(Session session, int expectedRevision) throws SQLException {
    if(expectedRevision<0 || session.state().keySet().stream()
        .anyMatch(k->k.startsWith("app:") || k.startsWith("user:")))
      throw new IllegalArgumentException("session_scope_only");
    if(session.immutableEvents().stream().anyMatch(e -> e.actions()!=null &&
        e.actions().stateDelta().keySet().stream().anyMatch(k ->
            k.startsWith("temp:") || k.startsWith("app:") || k.startsWith("user:"))))
      throw new IllegalArgumentException("scoped_event_requires_full_session_backend");
    var state=new HashMap<>(session.state());
    state.keySet().removeIf(k->k.startsWith("temp:"));
    // Scoped event deltas are rejected above rather than silently dropping conversation events.
    var events=session.immutableEvents().stream().filter(e -> !e.partial().orElse(false))
        .toList();
    var snapshot=Session.builder(session.id()).appName(session.appName()).userId(session.userId())
        .state(state).events(events).lastUpdateTime(Instant.now()).build();
    String json=snapshot.toJson();
    if(json.length()>1_000_000) throw new IllegalArgumentException("checkpoint_too_large");
    try(var c=open()) {
      String sql=expectedRevision==0
          ? "INSERT INTO session_checkpoints VALUES(?,?,?,1,?) ON CONFLICT DO NOTHING"
          : "UPDATE session_checkpoints SET body=?,revision=revision+1"
            + " WHERE app=? AND user_id=? AND session_id=? AND revision=?";
      try(var s=c.prepareStatement(sql)) {
        if(expectedRevision==0) {
          s.setString(1,session.appName()); s.setString(2,session.userId());
          s.setString(3,session.id()); s.setString(4,json);
        } else {
          s.setString(1,json); s.setString(2,session.appName()); s.setString(3,session.userId());
          s.setString(4,session.id()); s.setInt(5,expectedRevision);
        }
        if(s.executeUpdate()!=1) throw new IllegalStateException("stale_checkpoint");
        return expectedRevision+1;
      }
    }
  }
  public Optional<Loaded> load(String app,String user,String id) throws SQLException {
    try(var c=open();var s=c.prepareStatement(
        "SELECT revision,body FROM session_checkpoints WHERE app=? AND user_id=? AND session_id=?")) {
      s.setString(1,app);s.setString(2,user);s.setString(3,id);
      try(var r=s.executeQuery()) {
        return r.next()?Optional.of(new Loaded(Session.fromJson(r.getString(2)),r.getInt(1))):Optional.empty();
      }
    }
  }
}
