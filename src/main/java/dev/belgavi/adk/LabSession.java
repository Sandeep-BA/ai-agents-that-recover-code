// Author: Sandeep Belgavi
package dev.belgavi.adk;

import com.google.adk.agents.BaseAgent;
import com.google.adk.agents.RunConfig;
import com.google.adk.runner.InMemoryRunner;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/** One runner and one user session; do not share this as a production identity boundary. */
public final class LabSession implements AutoCloseable {
  private final com.google.adk.runner.Runner runner;
  private final String id;

  public LabSession(BaseAgent agent) {
    runner = new InMemoryRunner(agent, "belgavi_lab");
    id = runner.sessionService().createSession(runner.appName(), "demo_user").blockingGet().id();
  }

  public LabSession(BaseAgent agent, com.google.adk.sessions.BaseSessionService service, String sessionId) {
    runner = com.google.adk.runner.Runner.builder().agent(agent).appName("belgavi_lab")
        .sessionService(service).build();
    id = sessionId;
    if (service.getSession(runner.appName(), "demo_user", id, Optional.empty()).blockingGet() == null)
      service.createSession(runner.appName(), "demo_user", new java.util.concurrent.ConcurrentHashMap<String,Object>(), id).blockingGet();
  }

  public String turn(String prompt) {
    return turn(prompt, 12, 90);
  }

  public String turn(String prompt, int maxCalls, int timeoutSeconds) {
    if (maxCalls < 1 || timeoutSeconds < 1)
      throw new IllegalArgumentException("positive_limits_required");
    return runner
        .runAsync(
            "demo_user",
            id,
            Content.fromParts(Part.fromText(prompt)),
            RunConfig.builder().maxLlmCalls(maxCalls).build())
        .timeout(timeoutSeconds, TimeUnit.SECONDS)
        .filter(e -> e.finalResponse())
        .map(e -> e.stringifyContent())
        .toList()
        .blockingGet()
        .toString();
  }

  public Map<String, Object> state() {
    return runner
        .sessionService()
        .getSession(runner.appName(), "demo_user", id, Optional.empty())
        .blockingGet()
        .state();
  }

  @Override
  public void close() {
    runner.close().blockingAwait();
  }
}
