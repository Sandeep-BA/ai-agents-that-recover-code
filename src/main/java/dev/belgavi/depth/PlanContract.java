// Author: Sandeep Belgavi
package dev.belgavi.depth;

import com.fasterxml.jackson.databind.*;
import java.util.*;

/** Model proposals never grant authority. Only validated data may cross this boundary. */
public final class PlanContract {
  public enum Route { LOOKUP, REFUND_PROPOSAL, HUMAN_REVIEW }
  public record Request(String tenant, String question, boolean refundRequested,
                        boolean evidenceComplete, int amount, int orderVersion) {
    public Request {
      if (tenant == null || !tenant.matches("[a-z]{1,32}") || question == null
          || question.length() > 1000 || amount < 0 || orderVersion < 1)
        throw new IllegalArgumentException("invalid_request");
    }
  }
  public record Plan(Route route, int amount, int version, List<String> steps,
                     String citation, int citationVersion) {}
  private static final ObjectMapper JSON = new ObjectMapper()
      .enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  private static final Set<String> FIELDS =
      Set.of("route","amount","version","steps","citation","citationVersion");
  public static Plan parse(String raw) {
    if (raw == null || raw.length() > 8000) throw new IllegalArgumentException("plan_size");
    try {
      JsonNode n = JSON.readTree(raw);
      if (!n.isObject()) throw new IllegalArgumentException("plan_object_required");
      var fields = new HashSet<String>(); n.fieldNames().forEachRemaining(fields::add);
      if (!fields.equals(FIELDS)) throw new IllegalArgumentException("plan_fields");
      for (String f : List.of("amount","version","citationVersion"))
        if (!n.get(f).isIntegralNumber() || !n.get(f).canConvertToInt())
          throw new IllegalArgumentException("plan_integer_required");
      if (!n.get("route").isTextual() || !n.get("citation").isTextual()
          || !n.get("steps").isArray() || n.get("steps").size() > 4)
        throw new IllegalArgumentException("plan_types");
      var steps = new ArrayList<String>();
      for (var s : n.get("steps")) {
        if (!s.isTextual()) throw new IllegalArgumentException("step_type");
        steps.add(s.textValue());
      }
      return new Plan(Route.valueOf(n.get("route").textValue()), n.get("amount").intValue(),
          n.get("version").intValue(), List.copyOf(steps), n.get("citation").textValue(),
          n.get("citationVersion").intValue());
    } catch (Exception e) { throw new IllegalArgumentException("invalid_plan", e); }
  }
  public static Route expected(Request r, Optional<PolicyCatalog.Document> policy) {
    if (!r.evidenceComplete() || policy.isEmpty()) return Route.HUMAN_REVIEW;
    if (!r.refundRequested()) return Route.LOOKUP;
    return r.amount() > 0 && r.amount() <= policy.get().refundLimit()
        ? Route.REFUND_PROPOSAL : Route.HUMAN_REVIEW;
  }
  public static List<String> steps(Route route) {
    return switch(route) {
      case LOOKUP -> List.of("READ_ORDER","READ_POLICY","ANSWER");
      case REFUND_PROPOSAL -> List.of("READ_ORDER","READ_POLICY","DRAFT_PROPOSAL");
      case HUMAN_REVIEW -> List.of("ESCALATE");
    };
  }
  public static List<String> critique(Plan p, Request r, Optional<PolicyCatalog.Document> policy) {
    var errors = new ArrayList<String>();
    Route required = expected(r, policy);
    if (p.route() != required) errors.add("route_must_be_"+required);
    if (!p.steps().equals(steps(required))) errors.add("steps_must_match_route");
    if (p.amount() != (required == Route.REFUND_PROPOSAL ? r.amount() : 0))
      errors.add("amount_must_match_trusted_request");
    if (p.version() != r.orderVersion()) errors.add("stale_order_version");
    String id = policy.map(PolicyCatalog.Document::id).orElse("");
    int v = policy.map(PolicyCatalog.Document::version).orElse(0);
    if (!p.citation().equals(id) || p.citationVersion() != v) errors.add("citation_mismatch");
    return List.copyOf(errors);
  }
  public static String encode(Plan plan) {
    try { return JSON.writeValueAsString(plan); }
    catch (Exception e) { throw new IllegalStateException(e); }
  }
  public static Plan valid(Request r, Optional<PolicyCatalog.Document> policy) {
    Route route = expected(r, policy);
    return new Plan(route, route == Route.REFUND_PROPOSAL ? r.amount() : 0,
        r.orderVersion(), steps(route), policy.map(PolicyCatalog.Document::id).orElse(""),
        policy.map(PolicyCatalog.Document::version).orElse(0));
  }
}
