# Public Java ADK reference
Author: Sandeep Belgavi

This edition studies [redbus-labs/adk-java](https://github.com/redbus-labs/adk-java),
a public fork of Google ADK, at commit
`6352c400e995d77c5ab3e3ba1e155395377f9a21`. This is a source pin, not a claim
about the repository's current head or an official Google release.

Relevant source at that commit:

- [PostgresSessionService](https://github.com/redbus-labs/adk-java/blob/6352c400e995d77c5ab3e3ba1e155395377f9a21/core/src/main/java/com/google/adk/sessions/PostgresSessionService.java)
- [PostgresDBHelper](https://github.com/redbus-labs/adk-java/blob/6352c400e995d77c5ab3e3ba1e155395377f9a21/core/src/main/java/com/google/adk/utils/PostgresDBHelper.java)
- [PostgresRunner](https://github.com/redbus-labs/adk-java/blob/6352c400e995d77c5ab3e3ba1e155395377f9a21/core/src/main/java/com/google/adk/runner/PostgresRunner.java)
- [OllamaBaseLM](https://github.com/redbus-labs/adk-java/blob/6352c400e995d77c5ab3e3ba1e155395377f9a21/core/src/main/java/com/google/adk/models/OllamaBaseLM.java)
- [BedrockBaseLM](https://github.com/redbus-labs/adk-java/blob/6352c400e995d77c5ab3e3ba1e155395377f9a21/core/src/main/java/com/google/adk/models/BedrockBaseLM.java)

The fork is Apache-2.0 licensed; Google and its contributors retain their
copyrights. Source credits include Arun Parmar for the PostgreSQL helper and
Manoj Kumar and Sandeep Belgavi among the model-adapter contributors. Preserve
all upstream notices when building or redistributing upstream files. This book
does not imply endorsement or disclose non-public systems.

## What the companion actually uses

The default Maven dependency remains published Google ADK 1.12.0. The optional
`public-reference` profile selects the fork's locally built 1.12.1-SNAPSHOT.
`ProviderModels` loads its actual OllamaBaseLM / BedrockBaseLM classes; they are
not present in the default dependency. The install script verifies the source
commit. Maven SNAPSHOT coordinates alone do not identify those bytes: rebuild
the pin if another local build replaces them.

The PostgreSQL teaching extension is original JDBC code inspired by the
reference's separation of session/event persistence from the runner. It is
not a copied or drop-in fork PostgresRunner. `PostgresSessions` uses scoped
JSONB rows and row locks; `JdbcBackend` also supports the product's business
and provider ledgers. The existing SQLite path remains the first lab.

## Source-review findings and deliberate differences

At the pin, session listing is a TODO; delete is a stub; listEvents looks up
by session ID without the same app/user check used in getSession. The append
path reads then saves a whole session without a visible transaction spanning
both calls. Its constructor also constructs RedisConnection independently of
the helper's optional-cache switch. These are source observations, not an
exploit assessment or a claim about every deployment of the fork.

Our small session adapter filters app/owner/id for reads, lists, deletes and
appends; rejects duplicate event IDs; and locks the row during append. It
explicitly rejects shared/temporary scope deltas and event filtering rather
than silently pretending to implement them. It is a bounded teaching adapter:
no Redis, generalized shared state, persistent artifacts, compaction, streaming
certification or distributed invocation lease. Concurrent appends serialize,
but concurrent full turns on one session still require an application owner.

In PostgreSQL the business store uses explicit short table locks to retain the
starter's serialized-write reasoning. This limits throughput; it is not a
recommended high-scale lock strategy. Provider receipts use a separate schema
and independent commits, not a separate physical server or real payment API.

The book's technical story uses fictional/synthetic data. The repository name
is a technical citation, not evidence of company adoption or production results.
