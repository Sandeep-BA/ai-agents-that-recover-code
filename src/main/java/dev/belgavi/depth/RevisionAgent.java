// Author: Sandeep Belgavi
package dev.belgavi.depth;

import com.google.adk.agents.*;
import com.google.adk.events.*;
import com.google.genai.types.*;
import io.reactivex.rxjava3.core.Flowable;
import java.util.*;

/** Bounded draft -> deterministic critique -> revision with an explicit exit. */
public final class RevisionAgent extends BaseAgent {
  private final BaseAgent writer;
  private final PlanContract.Request request;
  private final Optional<PolicyCatalog.Document> policy;
  private final int maxRounds;
  public RevisionAgent(BaseAgent writer, PlanContract.Request request,
      Optional<PolicyCatalog.Document> policy, int maxRounds) {
    super("revision_workflow","Validate typed plans before accepting them",
        List.of(writer),List.of(),List.of());
    if (maxRounds < 1 || maxRounds > 3) throw new IllegalArgumentException("round_limit");
    this.writer=writer; this.request=request; this.policy=policy; this.maxRounds=maxRounds;
  }
  private Event event(InvocationContext c, String message, Map<String,Object> delta) {
    return Event.builder().author(name()).invocationId(c.invocationId())
        .content(Content.fromParts(Part.fromText(message)))
        .actions(EventActions.builder().stateDelta(delta).build()).build();
  }
  @Override protected Flowable<Event> runAsyncImpl(InvocationContext c) {
    return Flowable.defer(() -> round(c, 1));
  }
  private Flowable<Event> round(InvocationContext c, int number) {
    return writer.runAsync(c).concatWith(Flowable.defer(() -> {
      List<String> critique;
      try {
        var plan = PlanContract.parse((String)c.session().state().get("draft"));
        critique = PlanContract.critique(plan, request, policy);
      } catch (RuntimeException e) { critique = List.of("invalid_plan"); }
      if (critique.isEmpty())
        return Flowable.just(event(c,"Plan accepted; no effect executed.",
            Map.of("accepted",true,"rounds",number,"outcome","ACCEPTED","critique","")));
      var rejected = event(c,"critique: "+String.join(", ",critique),
          Map.of("accepted",false,"rounds",number,"critique",String.join(", ",critique),
              "outcome",number == maxRounds ? "EXHAUSTED" : "REVISING"));
      if (number == maxRounds) return Flowable.just(rejected);
      return Flowable.just(rejected).concatWith(Flowable.defer(() -> round(c,number+1)));
    }));
  }
  @Override protected Flowable<Event> runLiveImpl(InvocationContext c) {
    return Flowable.error(new UnsupportedOperationException("no_audio_route"));
  }
}
