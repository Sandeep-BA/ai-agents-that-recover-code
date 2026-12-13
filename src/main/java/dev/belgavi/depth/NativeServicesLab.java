// Author: Sandeep Belgavi
package dev.belgavi.depth;

import com.google.adk.artifacts.InMemoryArtifactService;
import com.google.adk.events.*;
import com.google.adk.memory.InMemoryMemoryService;
import com.google.adk.sessions.*;
import com.google.genai.types.*;
import java.util.*;

/** Uses actual ADK service implementations; all three are deliberately in-memory. */
public final class NativeServicesLab {
  public static Event delta(Map<String,Object> values) {
    return Event.builder().author("scope_lab").invocationId("scope_run")
        .actions(EventActions.builder().stateDelta(values).build())
        .content(Content.fromParts(Part.fromText("prefers paperback editions"))).build();
  }
  public static Map<String,Object> scopes() {
    var service=new InMemorySessionService();
    var first=service.createSession("scope_app","jenya",Map.of(),"one").blockingGet();
    service.appendEvent(first,delta(Map.of("case_id","CASE-1001","user:language","en",
        "app:policy_version",2,"temp:scratch","discard"))).blockingGet();
    var same=service.createSession("scope_app","jenya",Map.of(),"two").blockingGet();
    var other=service.createSession("scope_app","tanishka",Map.of(),"three").blockingGet();
    // Version-specific low-level seam: 1.12.0 appendEvent retains a raw temp delta.
    // Do not equate this direct-service call with normal ToolContext invocation semantics.
    return Map.of("raw_append_temp_retained",first.state().containsKey("temp:scratch"),
        "first",Map.copyOf(service.getSession("scope_app","jenya","one",Optional.empty())
            .blockingGet().state()),"same_user",Map.copyOf(same.state()),
        "other_user",Map.copyOf(other.state()));
  }
  public static Map<String,Object> memory() {
    var memory=new InMemoryMemoryService();
    var session=Session.builder("reading").appName("memory_app").userId("jenya")
        .events(List.of(delta(Map.of()))).build();
    memory.addSessionToMemory(session).blockingAwait();
    return Map.of("jenya_matches",memory.searchMemory("memory_app","jenya","paperback")
        .blockingGet().memories().size(),"tanishka_matches",
        memory.searchMemory("memory_app","tanishka","paperback").blockingGet().memories().size());
  }
  public static Map<String,Object> artifacts() {
    var service=new InMemoryArtifactService();
    int v0=service.saveArtifact("artifact_app","jenya","one","evidence.txt",
        Part.fromText("policy version 1")).blockingGet();
    int v1=service.saveArtifact("artifact_app","jenya","one","evidence.txt",
        Part.fromText("policy version 2")).blockingGet();
    String previous=service.loadArtifact("artifact_app","jenya","one","evidence.txt",v0)
        .blockingGet().text().orElseThrow();
    String latest=service.loadArtifact("artifact_app","jenya","one","evidence.txt")
        .blockingGet().text().orElseThrow();
    boolean other=service.loadArtifact("artifact_app","tanishka","one","evidence.txt").isEmpty().blockingGet();
    service.deleteArtifact("artifact_app","jenya","one","evidence.txt").blockingAwait();
    return Map.of("versions",List.of(v0,v1),"previous",previous,"latest",latest,
        "other_user_missing",other,"deleted",
        service.loadArtifact("artifact_app","jenya","one","evidence.txt").isEmpty().blockingGet());
  }
}
