// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import java.sql.SQLException;
import dev.belgavi.adk.product.SupportStore.*;

/** The trusted executor. It is intentionally NOT a model-callable tool. */
public final class ResolutionService {
  private final SupportStore store;
  private final PaymentSandbox provider;
  public ResolutionService(SupportStore store, PaymentSandbox provider) {
    this.store = store; this.provider = provider;
  }
  public Operation execute(Actor actor, String key,
      PaymentSandbox.Fault fault) throws SQLException {
    // CLI actors are trusted fixtures, not authenticated users.
    if (!actor.approver()) throw new SecurityException("execution_denied");
    var op = store.reserve(actor, key);
    if (op.state().equals("DONE") || op.state().equals("STALE"))
      return op;
    // Reconcile even when the retry budget has been exhausted.
    var existing = provider.lookup(actor.tenant(), key);
    if (existing.isPresent()) {
      if (existing.get().amount() != op.amount())
        throw new IllegalStateException("receipt_mismatch");
      return store.complete(actor, key, existing.get().id());
    }
    op = store.attempt(actor, key);
    if (op.state().equals("EXHAUSTED")) return op;
    var receipt = provider.refund(actor.tenant(), key,
        op.amount(), fault);
    return store.complete(actor, key, receipt.id());
  }
}
