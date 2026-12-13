// Author: Sandeep Belgavi
package dev.belgavi.adk;

import com.google.adk.tools.Annotations.Schema;
import java.sql.SQLException;
import java.util.Map;

/** A per-operation capability; no tenant, permission or key comes from model arguments. */
public final class DurableDeskTool {
  private final DeskStore store;
  private final DeskStore.Request request;
  private final DeskStore.Fault fault;
  public DurableDeskTool(DeskStore store, DeskStore.Request request, DeskStore.Fault fault) {
    this.store = store; this.request = request; this.fault = fault;
  }

  @Schema(description="Prepare a local review draft for the one authorized synthetic case. Never sends a message.")
  public Map<String,Object> prepareDraft(
      @Schema(name="caseId", description="The authorized CASE-NNNN case") String caseId) {
    if (!request.caseId().equals(caseId)) return Map.of("state","scope_denied");
    try {
      var r = store.prepare(request, fault);
      return Map.of("state",r.state(),"case",r.caseId(),"draft",r.draft());
    } catch (IllegalArgumentException e) {
      return Map.of("state","conflict");
    } catch (SQLException | IllegalStateException e) {
      // The caller must reconcile with the same key; the effect might have committed.
      return Map.of("state","unavailable","next","retry_same_operation");
    }
  }
}
