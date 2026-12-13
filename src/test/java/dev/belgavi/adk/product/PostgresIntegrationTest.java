// Author: Sandeep Belgavi
package dev.belgavi.adk.product;
import com.google.adk.events.*;
import com.google.adk.sessions.*;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Opt-in real PostgreSQL checks; each test owns randomly named disposable schemas. */
class PostgresIntegrationTest {
  JdbcBackend db,provider;
  @BeforeEach void setup() throws Exception {
    assumeTrue("true".equals(System.getenv("BOOK_PG_TEST")),"Set BOOK_PG_TEST=true for PostgreSQL integration");
    String schema="test_"+UUID.randomUUID().toString().replace("-","");
    db=new JdbcBackend(System.getenv("DBURL"),System.getenv("DBUSER"),System.getenv("DBPASSWORD"),schema);
    provider=new JdbcBackend(db.url(),db.user(),db.password(),schema+"_provider");
  }
  @AfterEach void cleanup() throws Exception {
    if(db==null)return;
    try(var c=db.open();var s=c.createStatement()) {
      s.execute("DROP SCHEMA IF EXISTS "+db.schema()+" CASCADE");
      s.execute("DROP SCHEMA IF EXISTS "+provider.schema()+" CASCADE");
    }
  }
  @Test void recoveryReplayAndConcurrentExecutionPreserveOneEffect() throws Exception {
    var store=new SupportStore(db);var payments=new PaymentSandbox(provider);
    var actor=new SupportStore.Actor("demo","reviewer",true);store.seed(actor);
    store.propose(actor,"op",500,1);store.approve(actor,"op");
    assertThrows(IllegalStateException.class,()->new ResolutionService(store,payments).execute(actor,"op",PaymentSandbox.Fault.AFTER_EFFECT));
    assertEquals("UNKNOWN",store.get(actor,"op").state());assertEquals(1,payments.count());
    var pool=Executors.newFixedThreadPool(2);
    try {
      Callable<String> run=()->new ResolutionService(new SupportStore(db),new PaymentSandbox(provider)).execute(actor,"op",PaymentSandbox.Fault.NONE).state();
      for(var f:pool.invokeAll(List.of(run,run)))assertEquals("DONE",f.get());
    }finally{pool.shutdownNow();}
    assertEquals(1,payments.count());assertEquals(9500,store.order(actor).get("balance"));
    assertThrows(IllegalArgumentException.class,()->store.propose(actor,"op",600,1));
    assertThrows(IllegalArgumentException.class,()->store.get(new SupportStore.Actor("other","reviewer",true),"op"));
  }
  @Test void sessionsPersistAndAllOperationsRemainOwnerScoped() throws Exception {
    var service=new PostgresSessions(db);
    var session=service.createSession("app","owner",new ConcurrentHashMap<String,Object>(),"same-id").blockingGet();
    var event=Event.builder().id("event-1").invocationId("run-1").author("agent")
        .actions(EventActions.builder().stateDelta(Map.of("answer","saved")).build()).build();
    service.appendEvent(session,event).blockingGet();
    var reopened=new PostgresSessions(db);
    assertEquals("saved",reopened.getSession("app","owner","same-id",Optional.empty()).blockingGet().state().get("answer"));
    assertNull(reopened.getSession("app","intruder","same-id",Optional.empty()).blockingGet());
    assertEquals(0,reopened.listEvents("app","intruder","same-id").blockingGet().events().size());
    reopened.deleteSession("app","intruder","same-id").blockingAwait();
    assertEquals(1,reopened.listSessions("app","owner").blockingGet().sessions().size());
    assertThrows(RuntimeException.class,()->reopened.appendEvent(session,event).blockingGet());
    reopened.deleteSession("app","owner","same-id").blockingAwait();
    assertNull(reopened.getSession("app","owner","same-id",Optional.empty()).blockingGet());
  }
  @Test void actualAdkPipelinePersistsHistoryAndLeavesProposalUnapproved() throws Exception {
    var store=new SupportStore(db);
    var actor=new SupportStore.Actor("demo","operator",true);store.seed(actor);
    var agent=SupportAgents.create(store,new SupportStore.Actor("demo","assistant",false),"adk-op",false);
    try(var session=new dev.belgavi.adk.LabSession(agent,new PostgresSessions(db),"adk-session")) {
      assertFalse(session.turn("Investigate synthetic order; propose a remedy.").isBlank());
    }
    assertEquals("WAITING",store.get(actor,"adk-op").state());
    var saved=new PostgresSessions(db).getSession("belgavi_lab","demo_user","adk-session",Optional.empty()).blockingGet();
    assertTrue(saved.events().size()>1);assertTrue(saved.state().containsKey("proposal_evidence"));
  }
}
