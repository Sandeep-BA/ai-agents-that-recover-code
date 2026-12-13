// Author: Sandeep Belgavi
package dev.belgavi.depth;

import com.google.adk.agents.*;
import com.google.adk.artifacts.InMemoryArtifactService;
import com.google.adk.memory.InMemoryMemoryService;
import com.google.adk.runner.Runner;
import com.google.adk.sessions.InMemorySessionService;
import com.google.genai.types.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class PlanningLab {
  public record Result(String expectedRoute, String outcome, int rounds, int modelCalls,
                       List<String> phases, Map<String,Object> state) {}
  public static Result run(PlanContract.Request request, boolean alwaysWrong, int callLimit) {
    var docs=PolicyCatalog.fixture().search(request.tenant(),"refund policy",Instant.now(),1);
    var policy=docs.stream().findFirst();
    var valid=PlanContract.valid(request,policy);
    var model=new RevisionFixture(valid,alwaysWrong);
    var writer=LlmAgent.builder().name("writer").model(model)
        .instruction("Propose a JSON plan. Prior critique must be addressed. No actions may execute.")
        .outputKey("draft").build();
    var agent=new RevisionAgent(writer,request,policy,3);
    var sessions=new InMemorySessionService();
    var session=sessions.createSession("depth",request.tenant(),Map.of(),"run").blockingGet();
    var probe=new LifecycleProbe();
    var runner=Runner.builder().agent(agent).appName("depth").sessionService(sessions)
        .artifactService(new InMemoryArtifactService()).memoryService(new InMemoryMemoryService())
        .plugins(probe).build();
    try {
      // Whole invocation completion deadline, not timeout between successive events.
      runner.runAsync(request.tenant(),session.id(),Content.fromParts(Part.fromText(request.question())),
          RunConfig.builder().maxLlmCalls(callLimit).build())
          .toList().timeout(15,TimeUnit.SECONDS).blockingGet();
      var state=sessions.getSession("depth",request.tenant(),session.id(),Optional.empty())
          .blockingGet().state();
      return new Result(valid.route().name(),String.valueOf(state.get("outcome")),
          ((Number)state.get("rounds")).intValue(),model.calls.get(),probe.snapshot(),Map.copyOf(state));
    } finally { runner.close().blockingAwait(); }
  }
}
