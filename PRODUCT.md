# Support Resolution Lab

Author: **Sandeep Belgavi**. Original teaching code under `LICENSE`.

Java ADK 1.12.0, Java 17+, Maven 3.9+. The default model is a deterministic
fixture that invokes the real ADK runner and tools. No model credentials,
cloud account, or payment account are required for the offline path.

This is a local reference product, not a production service. The CLI operator
is a trusted fixture. There is no login server, real payment integration,
distributed worker lease or automatic compensation. The starter persists business
operations and simulated provider effects in separate SQLite databases. The optional
PostgreSQL extension adds scoped durable ADK conversations and separate ledger
schemas; see POSTGRES.md for its limits.

## Windows PowerShell

Run from the root of your clone of this repository. The book names the revision its text was checked against.

```powershell
java -version
mvn -version
mvn test
$productMain = '-Dexec.mainClass=dev.belgavi.adk.product.ProductCli'
mvn -q compile exec:java $productMain '-Dexec.args=lab-data init'
mvn -q compile exec:java $productMain '-Dexec.args=lab-data propose refund-1'
mvn -q compile exec:java $productMain '-Dexec.args=lab-data approve refund-1'
mvn -q compile exec:java $productMain '-Dexec.args=lab-data execute refund-1 AFTER_EFFECT'
mvn -q compile exec:java $productMain '-Dexec.args=lab-data status refund-1'
mvn -q compile exec:java $productMain '-Dexec.args=lab-data execute refund-1 NONE'
mvn -q compile exec:java $productMain '-Dexec.args=lab-data status refund-1'
```

The injected failure exits nonzero on purpose. Before recovery expect
`state=UNKNOWN`, one provider effect, and balance 9500. After recovery expect
`state=DONE`, the same receipt, one provider effect, and balance 9500.
No real refund occurs. Use a new directory for an independent experiment:
the offline proposal fixture deliberately always proposes version 1.

## macOS Terminal (zsh)

Commands are supplied for macOS but were not executed on a Mac in this edition.
Install an appropriate Java 17+ JDK and Maven 3.9+ using your preferred trusted
distribution, then check both version commands.

```sh
java -version
mvn -version
mvn test
product_main='-Dexec.mainClass=dev.belgavi.adk.product.ProductCli'
mvn -q compile exec:java "$product_main" '-Dexec.args=lab-data init'
mvn -q compile exec:java "$product_main" '-Dexec.args=lab-data propose refund-1'
mvn -q compile exec:java "$product_main" '-Dexec.args=lab-data approve refund-1'
mvn -q compile exec:java "$product_main" '-Dexec.args=lab-data execute refund-1 AFTER_EFFECT'
mvn -q compile exec:java "$product_main" '-Dexec.args=lab-data status refund-1'
mvn -q compile exec:java "$product_main" '-Dexec.args=lab-data execute refund-1 NONE'
mvn -q compile exec:java "$product_main" '-Dexec.args=lab-data status refund-1'
```

## Optional live reasoning

Use only synthetic data. Supply `GOOGLE_API_KEY` through your local secret
mechanism and `MODEL_ID` (or `GOOGLE_MODEL`) with a model available to that credential. Replace
`propose` with `live`. This may incur provider charges. The run has a 12-call
ADK ceiling and a 90-second event-inactivity timeout inherited from `LabSession`,
not a total elapsed-time deadline.
Neither is a currency budget, and cancellation does not undo external effects.
The live path is compiled but has not been exercised with a paid provider here.

## Planning, custom agents, and thinking profiles

Use a fresh directory to run the offline planner and custom gate:

```powershell
mvn -q compile exec:java $productMain '-Dexec.args=plan-data init'
mvn -q compile exec:java $productMain '-Dexec.args=plan-data plan planned-1'
```

In macOS zsh, replace `$productMain` with `"$product_main"`. The plan must
equal `READ_ORDER,READ_POLICY,PROPOSE_REFUND`. `PlanGate` is a real custom ADK
`BaseAgent`; it delegates only an accepted plan and otherwise emits a rejection.
The operation remains `WAITING` until the separate operator approval.

For a compatible live model, choose **one** provider setting:

```powershell
$env:THINKING_BUDGET = '512'
# Or, for a model supporting thinking levels:
Remove-Item Env:THINKING_BUDGET -ErrorAction SilentlyContinue
$env:THINKING_LEVEL = 'LOW'
```

```sh
export THINKING_BUDGET=512
# Or, for a model supporting thinking levels:
unset THINKING_BUDGET
export THINKING_LEVEL=LOW
```

Then use `plan-live` rather than `plan`. Model selection and credentials must
already be configured. Token budgets and levels are model-specific; consult
the provider documentation. Both variables set together are rejected.
These settings apply to the planner, not every specialist in the graph.
They are not currency caps. No paid live run was performed here.

`ProductTest` includes custom-gate rejection, plan injection, and a one-model-call
limit that stops a tool-calling lookup before a second inference. Run only
the product tests with:

```text
mvn test '-Dtest=ProductTest'
```

## Read the implementation

- `SupportAgents`: parallel evidence -> proposal -> bounded reviewer loop.
- `CaseTools`: identity-bound reads and proposal; no approval or refund tool.
- `SupportStore`: durable intent, approval, reservation, retries, audit, memory.
- `PaymentSandbox`: separate provider ledger and idempotency.
- `ResolutionService`: reconcile before replay; budget new attempts.
- `ArtifactStore`: local content-addressed evidence files.
- `ProductTest`: positive, negative, restart, and concurrency tests.

An exhausted operation keeps its reservation. It requires reconciliation and a
human decision; silently releasing funds after an uncertain outcome is unsafe.
The filesystem must be trusted: artifact naming validation does not protect
against a local attacker who can replace directories with symbolic links.

## PostgreSQL and provider extension

Continue with [POSTGRES.md](POSTGRES.md) after the SQLite lab. Explicit live mode defaults to Gemini and supports the pinned public reference adapters via [PROVIDERS.md](PROVIDERS.md). The default propose/plan commands remain offline. See [REFERENCE.md](REFERENCE.md) for source attribution and limitations.
