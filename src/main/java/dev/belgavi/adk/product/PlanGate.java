// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import com.google.adk.agents.*;
import com.google.adk.events.*;
import com.google.genai.types.*;
import io.reactivex.rxjava3.core.Flowable;
import java.util.*;

/** A custom ADK agent that routes only a strictly accepted plan. */
public final class PlanGate extends BaseAgent {
  public static final String SAFE_PLAN =
      "READ_ORDER,READ_POLICY,PROPOSE_REFUND";
  private final BaseAgent workflow;
  public PlanGate(BaseAgent workflow) {
    super("plan_gate", "Validate before delegation",
        List.of(workflow), List.of(), List.of());
    this.workflow = workflow;
  }
  public static boolean accepts(Object plan) {
    return plan instanceof String text && SAFE_PLAN.equals(text.trim());
  }
  @Override
  protected Flowable<Event> runAsyncImpl(InvocationContext context) {
    return Flowable.defer(() -> {
      if (accepts(context.session().state().get("plan")))
        return workflow.runAsync(context);
      return Flowable.just(Event.builder().author(name())
          .invocationId(context.invocationId())
          .content(Content.fromParts(Part.fromText(
              "Plan rejected. No workflow was executed.")))
          .actions(EventActions.builder()
              .stateDelta(Map.of("plan_rejected", true)).build())
          .build());
    });
  }
  @Override
  protected Flowable<Event> runLiveImpl(InvocationContext context) {
    return Flowable.error(
        new UnsupportedOperationException("No realtime audio route"));
  }
}
