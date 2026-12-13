// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import java.util.Map;
import java.sql.SQLException;
import dev.belgavi.adk.product.SupportStore.Actor;

/** Identity and operation key are bound by trusted application code. */
public final class CaseTools {
  private final SupportStore store;
  private final Actor actor;
  private final String key;
  public CaseTools(SupportStore store, Actor actor, String key) {
    this.store = store; this.actor = actor; this.key = key;
  }
  public Map<String, Object> readOrder() throws SQLException {
    return store.order(actor);
  }
  public Map<String, Object> readPolicy() {
    return Map.of("policy_version", "2026-10-20",
        "maximum_minor_units", 2000, "approval_required", true);
  }
  public Map<String, Object> proposeRefund(
      int amount, int version) throws SQLException {
    var op = store.propose(actor, key, amount, version);
    return Map.of("state", op.state(), "amount", op.amount(),
        "version", op.version(), "key", op.key());
  }
}
