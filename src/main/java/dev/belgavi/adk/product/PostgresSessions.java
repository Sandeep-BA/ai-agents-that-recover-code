// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import com.google.adk.sessions.*;
import com.google.adk.events.Event;
import io.reactivex.rxjava3.core.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentMap;

/**
 * Original bounded session-only adapter, informed by the public reference's
 * PostgreSQL/JSON design. No Redis, shared app/user state or artifact backend.
 * See REFERENCE.md for the deliberate differences and attribution.
 */
public final class PostgresSessions implements BaseSessionService {
  private final JdbcBackend db;
  public PostgresSessions(JdbcBackend db) throws SQLException {
    if (!db.postgres()) throw new IllegalArgumentException("postgres_required");
    this.db=db; db.initializeSchema();
    try (var c=db.open();var s=c.createStatement()) {
      s.execute("CREATE TABLE IF NOT EXISTS agent_sessions(app TEXT,owner TEXT,id TEXT,payload JSONB NOT NULL,PRIMARY KEY(app,owner,id))");
    }
  }
  private static void scoped(Map<String,Object> state) {
    if (state!=null && state.keySet().stream().anyMatch(k->k.startsWith("app:")||k.startsWith("user:")||k.startsWith("temp:")))
      throw new IllegalArgumentException("session_only_adapter_no_shared_or_temp_state");
  }
  @Override public Single<Session> createSession(String app,String user,ConcurrentMap<String,Object> state,String id) {
    return Single.fromCallable(()->{
      scoped(state);
      var session=Session.builder(id==null?UUID.randomUUID().toString():id).appName(app).userId(user).state(state==null?Map.of():state).build();
      try(var c=db.open();var s=c.prepareStatement("INSERT INTO agent_sessions VALUES(?,?,?,?::jsonb)")) {
        s.setString(1,app);s.setString(2,user);s.setString(3,session.id());s.setString(4,session.toJson());s.executeUpdate();
      }
      return session;
    });
  }
  private Session read(Connection c,String app,String user,String id,boolean lock) throws SQLException {
    try(var s=c.prepareStatement("SELECT payload::text FROM agent_sessions WHERE app=? AND owner=? AND id=?"+(lock?" FOR UPDATE":""))) {
      s.setString(1,app);s.setString(2,user);s.setString(3,id);
      try(var r=s.executeQuery()){ return r.next()?Session.fromJson(r.getString(1)):null; }
    }
  }
  @Override public Maybe<Session> getSession(String app,String user,String id,Optional<GetSessionConfig> config) {
    return Maybe.fromCallable(()->{
      if(config!=null && config.isPresent()) throw new UnsupportedOperationException("event_filter_not_supported");
      try(var c=db.open()){ return read(c,app,user,id,false); }
    });
  }
  @Override public Single<ListSessionsResponse> listSessions(String app,String user) {
    return Single.fromCallable(()->{
      var sessions=new ArrayList<Session>();
      try(var c=db.open();var s=c.prepareStatement("SELECT payload::text FROM agent_sessions WHERE app=? AND owner=? ORDER BY id")) {
        s.setString(1,app);s.setString(2,user);
        try(var r=s.executeQuery()){while(r.next()) sessions.add(Session.fromJson(r.getString(1)));}
      }
      return ListSessionsResponse.builder().sessions(sessions).build();
    });
  }
  @Override public Completable deleteSession(String app,String user,String id) {
    return Completable.fromAction(()->{
      try(var c=db.open();var s=c.prepareStatement("DELETE FROM agent_sessions WHERE app=? AND owner=? AND id=?")) {
        s.setString(1,app);s.setString(2,user);s.setString(3,id);s.executeUpdate();
      }
    });
  }
  @Override public Single<ListEventsResponse> listEvents(String app,String user,String id) {
    return getSession(app,user,id,Optional.empty()).map(s->ListEventsResponse.builder().events(s.events()).build())
        .defaultIfEmpty(ListEventsResponse.builder().events(List.of()).build());
  }
  @Override public Single<Event> appendEvent(Session session,Event event) {
    return Single.fromCallable(()->{
      scoped(event.actions().stateDelta());
      try(var c=db.open()) {
        c.setAutoCommit(false);
        try {
          var stored=read(c,session.appName(),session.userId(),session.id(),true);
          if(stored==null) throw new IllegalArgumentException("session_not_found");
          if(stored.events().stream().anyMatch(e->e.id().equals(event.id())))
            throw new IllegalArgumentException("duplicate_event_id");
          BaseSessionService.super.appendEvent(stored,event).blockingGet();
          try(var s=c.prepareStatement("UPDATE agent_sessions SET payload=?::jsonb WHERE app=? AND owner=? AND id=?")) {
            s.setString(1,stored.toJson());s.setString(2,stored.appName());s.setString(3,stored.userId());s.setString(4,stored.id());s.executeUpdate();
          }
          c.commit();
        } catch(Exception e){c.rollback();throw e;}
      }
      return BaseSessionService.super.appendEvent(session,event).blockingGet();
    });
  }
}
