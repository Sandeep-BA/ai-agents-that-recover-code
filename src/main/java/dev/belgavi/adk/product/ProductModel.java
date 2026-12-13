// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import com.google.adk.models.*;
import com.google.genai.types.*;
import io.reactivex.rxjava3.core.Flowable;
import java.util.*;

/** Predictable protocol fixture; NEVER evidence of model intelligence. */
public final class ProductModel extends BaseLlm {
  private final String role;
  public ProductModel(String role) { super("product-fixture"); this.role = role; }
  @Override
  public Flowable<LlmResponse> generateContent(
      LlmRequest request, boolean stream) {
    var last = request.contents().get(request.contents().size() - 1);
    var parts = last.parts().orElse(List.of());
    Part output;
    if (parts.stream().anyMatch(p -> p.functionResponse().isPresent())) {
      output = Part.fromText("Evidence: " + parts);
    } else {
      String tool = switch (role) {
        case "order" -> "readOrder";
        case "policy" -> "readPolicy";
        case "proposal" -> "proposeRefund";
        default -> "";
      };
      output = tool.isEmpty() ? Part.fromText(role.equals("planner")
          ? PlanGate.SAFE_PLAN
          : "Fixture review: human approval is required; no money sent.")
          : Part.builder().functionCall(FunctionCall.builder()
              .name(tool).args(role.equals("proposal")
                  ? Map.of("amount", 500, "version", 1) : Map.of())
              .build()).build();
    }
    return Flowable.just(LlmResponse.builder().content(
        Content.builder().role("model").parts(List.of(output))
            .build()).build());
  }
  @Override
  public BaseLlmConnection connect(LlmRequest request) {
    throw new UnsupportedOperationException("No streaming fixture");
  }
}
