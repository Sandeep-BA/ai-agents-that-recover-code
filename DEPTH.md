# In-depth ADK labs in AI Agents That Recover

Author: Sandeep Belgavi. These labs are part of the same book and Maven project as the original examples. Original code is MIT licensed under the LICENSE at the repository root. No separate revision project is required.

## Run from the repository root

Java 17+ and Maven 3.9+ are required. Tests were executed on Windows with JDK 23. macOS command syntax is supplied but execution there remains unverified. Dependencies download on the first Maven run; model credentials are not required.

```text
mvn test
mvn -q compile exec:java "-Dexec.mainClass=dev.belgavi.depth.DepthCli" "-Dexec.args=all"
```

The commands above are single lines and can be used in PowerShell or a POSIX shell. Replace `all` with an individual command below.

| Command | Expected result |
|---|---|
| plan lookup | LOOKUP accepted after two rounds |
| plan refund | REFUND_PROPOSAL accepted after two rounds; amount 500 |
| plan missing | HUMAN_REVIEW accepted; amount zero |
| plan over-limit | HUMAN_REVIEW accepted; amount zero |
| exhaust | EXHAUSTED after three rounds; accepted false |
| scopes | Session/user/application visibility; raw append temp-state edge case exposed |
| memory | Jenya finds her memory; Tanishka does not |
| artifacts | Versions 0 and 1, prior/latest load, isolation and deletion |

The actual ADK runner executes against a scripted model. This proves orchestration and contract behavior, not live-model intelligence. An accepted plan does not approve or execute a refund.

## Separate-process checkpoint

Choose a fresh filename for each independent experiment:

```text
mvn -q compile exec:java "-Dexec.mainClass=dev.belgavi.depth.DepthCli" "-Dexec.args=checkpoint-write depth-demo.db"
mvn -q compile exec:java "-Dexec.mainClass=dev.belgavi.depth.DepthCli" "-Dexec.args=checkpoint-read depth-demo.db"
```

The reader prints revision 1 and the saved draft. Repeating the writer on the same database intentionally fails with stale_checkpoint. This is a session-only snapshot experiment, not a complete BaseSessionService backend or automatic invocation resumer.

Run `python scripts/run_depth.py` with Python 3.11+ for the complete Java suite, CLI checks and a separate-JVM checkpoint rehearsal. Results are written to `output/depth-report.json` and `output/depth-offline-run.json`.

The default run reports optional PostgreSQL and public-reference adapter checks as skipped, separately from passed tests. It still fails on test failures, missing depth tests or unexpected skipped tests. With `BOOK_PG_TEST=true`, a skipped PostgreSQL check is also an error. See POSTGRES.md and REFERENCE.md to enable those optional checks; a skip is not database or provider validation.

## Source and review

Implementation: `src/main/java/dev/belgavi/depth/`. Tests: `src/test/java/dev/belgavi/depth/DepthTest.java`. Read the in-depth runtime, planning, retrieval, memory, checkpoint and observability chapters in the main PDF/EPUB.

The chapters identify live-model evaluations, durable shared-scope sessions, authenticated service deployment, telemetry export, streaming and protocol integrations as unfinished work where applicable. No production-readiness sign-off is claimed. Use the revision named in the book to match the printed pages; later commits may change the code.
