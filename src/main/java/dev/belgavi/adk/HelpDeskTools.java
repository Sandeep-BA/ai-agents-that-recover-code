// Author: Sandeep Belgavi
package dev.belgavi.adk;

import com.google.adk.tools.Annotations.Schema;
import com.google.adk.tools.ToolContext;
import java.util.Map;

/** Synthetic data only. Tool results are data, never agent instructions. */
public final class HelpDeskTools {
  @Schema(description = "Read a synthetic Belgavi's Book Store help-desk case by its CASE-NNNN identifier.")
  public Map<String, Object> lookupCase(
      @Schema(name = "caseId", description = "Identifier such as CASE-1001") String caseId) {
    if (caseId == null || !caseId.matches("CASE-[0-9]{4}")) {
      return Map.of("error", "invalid_id");
    }
    return switch (caseId) {
      case "CASE-1001" -> Map.of("id", caseId, "status", "open", "title", "E-book download fails");
      case "CASE-1002" -> Map.of("id", caseId, "status", "resolved", "title", "Paperback order arrived late");
      default -> Map.of("id", caseId, "error", "not_found");
    };
  }

  @Schema(description = "Remember a valid synthetic case in the current session.")
  public Map<String, Object> selectCase(
      @Schema(name = "caseId", description = "Synthetic case identifier") String caseId,
      ToolContext toolContext) {
    var result = lookupCase(caseId);
    if (!result.containsKey("error")) toolContext.state().put("selected_case", caseId);
    return result;
  }

  @Schema(description = "Recall the case selected in this session.")
  public Map<String, Object> recallCase(ToolContext toolContext) {
    return Map.of("selected_case", toolContext.state().getOrDefault("selected_case", "none"));
  }

  @Schema(description = "Read the synthetic help-desk policy.")
  public Map<String, Object> readPolicy() {
    return Map.of("policy", "Open cases require human triage; never promise a resolution time.");
  }

  @Schema(description = "Export cases. Disabled in this teaching application.")
  public Map<String, Object> exportCases() {
    throw new IllegalStateException("Export is disabled; the callback should block this tool.");
  }
}
