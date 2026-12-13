// Author: Sandeep Belgavi
package dev.belgavi.adk;

import com.google.adk.agents.LlmAgent;
import com.google.adk.tools.FunctionTool;
import java.nio.file.Path;

/** Local offline capstone. CLI arguments are developer-controlled, not authenticated users. */
public final class DeskCli {
  public static LlmAgent agent(DeskStore store, DeskStore.Request request, DeskStore.Fault fault) {
    return LlmAgent.builder().name("durable_desk")
        .model(new OfflineModel("draft"))
        .instruction("Prepare the authorized case draft. Report the returned state. Never claim delivery.")
        .tools(FunctionTool.create(new DurableDeskTool(store,request,fault),"prepareDraft"))
        .outputKey("answer").build();
  }
  public static void main(String[] args) throws Exception {
    if (args.length < 3 || args.length > 4)
      throw new IllegalArgumentException("Usage: database key CASE-NNNN [NONE|BEFORE_COMMIT|AFTER_COMMIT]");
    var store = new DeskStore(Path.of(args[0]));
    var request = new DeskStore.Request("demo",args[1],args[2],true);
    var fault = args.length == 4 ? DeskStore.Fault.valueOf(args[3]) : DeskStore.Fault.NONE;
    try (var session = new LabSession(agent(store,request,fault))) {
      System.out.println("OFFLINE ADK CAPSTONE: local drafts only");
      System.out.println(session.turn("Prepare " + request.caseId()));
      System.out.println("durable_drafts=" + store.draftCount("demo"));
    } finally { io.reactivex.rxjava3.schedulers.Schedulers.shutdown(); }
  }
}
