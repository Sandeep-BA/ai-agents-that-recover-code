// Author: Sandeep Belgavi
package dev.belgavi.adk;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DeskTest {
  @TempDir Path dir;
  DeskStore store() throws Exception { return new DeskStore(dir.resolve("desk.db")); }
  DeskStore.Request request(String key) { return new DeskStore.Request("demo",key,"CASE-1001",true); }

  @Test void adkDispatchPersistsAndReplaysAcrossSessions() throws Exception {
    var s = store();
    for (int i=0; i<2; i++) {
      try (var session = new LabSession(DeskCli.agent(s,request("sdk"),DeskStore.Fault.NONE))) {
        assertTrue(session.turn("Prepare CASE-1001").contains("Human review required"));
      }
    }
    assertEquals(1,store().draftCount("demo"));
  }
  @Test void changedIntentConflictsWithoutAnotherDraft() throws Exception {
    var s=store(); s.prepare(request("same"),DeskStore.Fault.NONE);
    assertThrows(IllegalArgumentException.class,()->s.prepare(
        new DeskStore.Request("demo","same","CASE-1002",true),DeskStore.Fault.NONE));
    assertEquals(1,s.draftCount("demo"));
  }
  @Test void preCommitFailureRollsBackAndReopens() throws Exception {
    var s=store();
    assertThrows(IllegalStateException.class,()->s.prepare(request("crash"),DeskStore.Fault.BEFORE_COMMIT));
    assertEquals(0,store().draftCount("demo"));
    assertEquals("done",store().prepare(request("crash"),DeskStore.Fault.NONE).state());
    assertEquals(1,s.draftCount("demo"));
  }
  @Test void lostResponseReconcilesWithoutDuplicate() throws Exception {
    var s=store();
    assertThrows(IllegalStateException.class,()->s.prepare(request("lost"),DeskStore.Fault.AFTER_COMMIT));
    assertEquals(1,store().draftCount("demo"));
    assertEquals("done",store().prepare(request("lost"),DeskStore.Fault.NONE).state());
    assertEquals(1,s.draftCount("demo"));
  }
  @Test void revokedPermissionCannotReadOldReceipt() throws Exception {
    var s=store(); s.prepare(request("revoke"),DeskStore.Fault.NONE);
    var denied=s.prepare(new DeskStore.Request("demo","revoke","CASE-1001",false),DeskStore.Fault.NONE);
    assertEquals("denied",denied.state()); assertEquals("",denied.draft());
  }
  @Test void otherTenantDoesNotReadOrCreateDemoDraft() throws Exception {
    var s=store(); s.prepare(request("shared"),DeskStore.Fault.NONE);
    var other=s.prepare(new DeskStore.Request("other","shared","CASE-1001",true),DeskStore.Fault.NONE);
    assertEquals("abstained",other.state()); assertEquals("",other.draft());
    assertEquals(0,s.draftCount("other"));
  }
  @Test void proposedDifferentCaseHasNoEffectThroughAdk() throws Exception {
    var s=store();
    try (var session=new LabSession(DeskCli.agent(s,request("wrong"),DeskStore.Fault.NONE))) {
      assertTrue(session.turn("Prepare CASE-1002").contains("scope_denied"));
    }
    assertEquals(0,s.draftCount("demo"));
  }
  @Test void absentCaseAbstains() throws Exception {
    var s=store(); var r=new DeskStore.Request("demo","absent","CASE-9999",true);
    assertEquals("abstained",s.prepare(r,DeskStore.Fault.NONE).state());
    assertEquals(0,s.draftCount("demo"));
  }
  @Test void malformedRequestIsRejected() {
    assertThrows(IllegalArgumentException.class,()->new DeskStore.Request("demo","../bad","CASE-1001",true));
    assertThrows(IllegalArgumentException.class,()->new DeskStore.Request("demo","ok","../../secret",true));
  }
  @Test void competingConnectionsProduceOneDraft() throws Exception {
    var a=store(); var b=store(); var gate=new CountDownLatch(1);
    var pool=Executors.newFixedThreadPool(2);
    try {
      var f1=pool.submit(()->{gate.await(); return a.prepare(request("race"),DeskStore.Fault.NONE);});
      var f2=pool.submit(()->{gate.await(); return b.prepare(request("race"),DeskStore.Fault.NONE);});
      gate.countDown(); assertEquals(f1.get(10,TimeUnit.SECONDS),f2.get(10,TimeUnit.SECONDS));
      assertEquals(1,a.draftCount("demo"));
    } finally { pool.shutdownNow(); }
  }
}
