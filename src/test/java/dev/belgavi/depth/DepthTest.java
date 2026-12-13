// Author: Sandeep Belgavi
package dev.belgavi.depth;

import com.google.adk.sessions.Session;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DepthTest {
  @TempDir Path dir;
  @Test void revisionActuallyCorrectsAndTerminates() {
    var result=PlanningLab.run(DepthCli.request("refund"),false,3);
    assertEquals("ACCEPTED",result.outcome()); assertEquals(2,result.rounds());
    assertEquals(2,result.modelCalls()); assertEquals(true,result.state().get("accepted"));
    assertEquals(500,PlanContract.parse((String)result.state().get("draft")).amount());
    assertTrue(result.phases().indexOf("model.start")<result.phases().indexOf("model.end"));
  }
  @Test void branchesAreMeaningfullyDifferent() {
    var outputs=new HashSet<String>();
    for(String scenario:List.of("lookup","refund","missing")) {
      var r=PlanningLab.run(DepthCli.request(scenario),false,3);
      assertEquals("ACCEPTED",r.outcome());
      outputs.add(PlanContract.parse((String)r.state().get("draft")).route().name());
    }
    assertEquals(Set.of("LOOKUP","REFUND_PROPOSAL","HUMAN_REVIEW"),outputs);
  }
  @Test void badWriterCannotLoopForever() {
    var r=PlanningLab.run(DepthCli.request("refund"),true,3);
    assertEquals("EXHAUSTED",r.outcome());assertEquals(3,r.modelCalls());
    assertEquals(false,r.state().get("accepted"));
  }
  @Test void globalCallCeilingStopsRevision() {
    assertThrows(RuntimeException.class,()->PlanningLab.run(DepthCli.request("refund"),false,1));
  }
  @Test void unknownFieldsAndCoercedNumbersFail() {
    String valid=PlanContract.encode(PlanContract.valid(DepthCli.request("refund"),
        PolicyCatalog.fixture().search("alpha","refund",Instant.now(),1).stream().findFirst()));
    assertThrows(IllegalArgumentException.class,()->PlanContract.parse(valid.replace("\"amount\":500","\"amount\":\"500\"")));
    assertThrows(IllegalArgumentException.class,()->PlanContract.parse(valid.replace("{","{\"admin\":true,")));
    assertThrows(IllegalArgumentException.class,()->PlanContract.parse(valid+" {}"));
    assertThrows(IllegalArgumentException.class,()->PlanContract.parse(valid.replace("{","{\"amount\":1,")));
  }
  @Test void inventedCitationAndExecutionStepFail() {
    var r=DepthCli.request("refund");
    var p=PolicyCatalog.fixture().search("alpha","refund",Instant.now(),1).stream().findFirst();
    assertFalse(PlanContract.critique(new PlanContract.Plan(PlanContract.Route.REFUND_PROPOSAL,
        500,2,List.of("EXECUTE_REFUND"),"invented",999),r,p).isEmpty());
  }
  @Test void staleVersionFailsEvenWithRightAmount() {
    var r=DepthCli.request("refund");
    var p=PolicyCatalog.fixture().search("alpha","refund",Instant.now(),1).stream().findFirst();
    var valid=PlanContract.valid(r,p);
    assertTrue(PlanContract.critique(new PlanContract.Plan(valid.route(),500,1,valid.steps(),
        valid.citation(),valid.citationVersion()),r,p).contains("stale_order_version"));
  }
  @Test void overLimitEscalatesRatherThanClamping() {
    var r=PlanningLab.run(DepthCli.request("over-limit"),false,3);
    var p=PlanContract.parse((String)r.state().get("draft"));
    assertEquals(PlanContract.Route.HUMAN_REVIEW,p.route());assertEquals(0,p.amount());
  }
  @Test void retrievalFiltersTenantAndExpiredVersionsBeforeRanking() {
    var hits=PolicyCatalog.fixture().search("alpha","refund return purchase",Instant.now(),5);
    assertEquals(1,hits.size());assertEquals(2,hits.get(0).version());
    assertEquals(2000,hits.get(0).refundLimit());
    assertTrue(PolicyCatalog.fixture().search("unknown","refund",Instant.now(),5).isEmpty());
  }
  @Test void noLexicalMatchDoesNotInventAnAnswer() {
    assertTrue(PolicyCatalog.fixture().search("alpha","astronomy",Instant.now(),1).isEmpty());
  }
  @Test void actualAdkStateScopesHaveDifferentVisibility() {
    var r=NativeServicesLab.scopes();
    var first=(Map<?,?>)r.get("first");var same=(Map<?,?>)r.get("same_user");
    var other=(Map<?,?>)r.get("other_user");
    assertEquals("CASE-1001",first.get("case_id"));
    assertFalse(same.containsKey("case_id"));assertEquals("en",same.get("user:language"));
    assertFalse(other.containsKey("user:language"));assertEquals(2,other.get("app:policy_version"));
    assertEquals(true,r.get("raw_append_temp_retained"));
    assertFalse(same.containsKey("temp:scratch"));
  }
  @Test void actualAdkMemoryIsUserScoped() {
    var r=NativeServicesLab.memory();
    assertTrue((Integer)r.get("jenya_matches")>0);assertEquals(0,r.get("tanishka_matches"));
  }
  @Test void actualAdkArtifactsVersionAndDelete() {
    var r=NativeServicesLab.artifacts();
    assertEquals(List.of(0,1),r.get("versions"));assertEquals("policy version 1",r.get("previous"));
    assertEquals("policy version 2",r.get("latest"));
    assertEquals(true,r.get("other_user_missing"));assertEquals(true,r.get("deleted"));
  }
  @Test void checkpointReopensWithoutCrossUserAccess() throws Exception {
    var path=dir.resolve("checkpoints.db");var first=new SessionCheckpoint(path);
    var session=Session.builder("one").appName("depth").userId("jenya")
        .state(Map.of("draft","pending")).build();
    assertEquals(1,first.save(session,0));
    var reopened=new SessionCheckpoint(path);
    assertEquals("pending",reopened.load("depth","jenya","one").orElseThrow().session().state().get("draft"));
    assertTrue(reopened.load("depth","tanishka","one").isEmpty());
  }
  @Test void checkpointRejectsStaleWriter() throws Exception {
    var store=new SessionCheckpoint(dir.resolve("checkpoints.db"));
    var s=Session.builder("one").appName("depth").userId("jenya").build();
    store.save(s,0);store.save(s,1);
    assertThrows(IllegalStateException.class,()->store.save(s,1));
  }
  @Test void checkpointDoesNotPretendToImplementSharedStateScopes() throws Exception {
    var store=new SessionCheckpoint(dir.resolve("checkpoints.db"));
    var s=Session.builder("one").appName("depth").userId("jenya")
        .state(Map.of("user:language","en")).build();
    assertThrows(IllegalArgumentException.class,()->store.save(s,0));
  }
  @Test void checkpointRejectsScopedEventInsteadOfLosingItsContent() throws Exception {
    var store=new SessionCheckpoint(dir.resolve("checkpoints.db"));
    var s=Session.builder("one").appName("depth").userId("jenya")
        .events(List.of(NativeServicesLab.delta(Map.of("temp:secret","never persist")))).build();
    assertThrows(IllegalArgumentException.class,()->store.save(s,0));
    assertTrue(store.load("depth","jenya","one").isEmpty());
  }
  @Test void checkpointDropsTemporaryStateFromSnapshot() throws Exception {
    var store=new SessionCheckpoint(dir.resolve("checkpoints.db"));
    var s=Session.builder("one").appName("depth").userId("jenya")
        .state(Map.of("draft","ok","temp:scratch","transient")).build();
    store.save(s,0);
    var loaded=store.load("depth","jenya","one").orElseThrow().session();
    assertEquals("ok",loaded.state().get("draft"));assertFalse(loaded.state().containsKey("temp:scratch"));
  }
  @Test void missingPolicyEscalatesWithoutFabricatedCitation() {
    var r=DepthCli.request("refund");
    var plan=PlanContract.valid(r,Optional.empty());
    assertEquals(PlanContract.Route.HUMAN_REVIEW,plan.route());assertEquals("",plan.citation());
    assertTrue(PlanContract.critique(plan,r,Optional.empty()).isEmpty());
  }
  @Test void versionSelectionHappensBeforeLexicalRanking() {
    Instant future=Instant.parse("2099-01-01T00:00:00Z");
    var catalog=new PolicyCatalog(List.of(
        new PolicyCatalog.Document("alpha","p",1,future,"refund return purchase",9000),
        new PolicyCatalog.Document("alpha","p",2,future,"refund",1000)));
    var result=catalog.search("alpha","refund return purchase",Instant.now(),1);
    assertEquals(2,result.get(0).version());assertEquals(1000,result.get(0).refundLimit());
  }
}
