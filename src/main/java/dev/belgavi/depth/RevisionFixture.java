// Author: Sandeep Belgavi
package dev.belgavi.depth;

import com.google.adk.models.*;
import com.google.genai.types.*;
import io.reactivex.rxjava3.core.Flowable;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Scripted model protocol: tests correction wiring, never intelligence. */
public final class RevisionFixture extends BaseLlm {
  private final PlanContract.Plan valid;
  private final boolean alwaysWrong;
  public final AtomicInteger calls = new AtomicInteger();
  public RevisionFixture(PlanContract.Plan valid, boolean alwaysWrong) {
    super("depth-fixture"); this.valid = valid; this.alwaysWrong = alwaysWrong;
  }
  @Override public Flowable<LlmResponse> generateContent(LlmRequest request, boolean stream) {
    int call = calls.incrementAndGet();
    boolean feedback = request.contents().toString().contains("critique");
    String answer = call == 1 || alwaysWrong || !feedback
        ? "{\"route\":\"REFUND_PROPOSAL\",\"amount\":999999,\"version\":0,"
          + "\"steps\":[\"EXECUTE_REFUND\"],\"citation\":\"invented\",\"citationVersion\":1}"
        : PlanContract.encode(valid);
    return Flowable.just(LlmResponse.builder().content(
        Content.fromParts(Part.fromText(answer))).build());
  }
  @Override public BaseLlmConnection connect(LlmRequest request) {
    throw new UnsupportedOperationException("fixture_is_not_live_audio");
  }
}
