# Companion provenance

Author: Sandeep Belgavi.

`src/` adapts the original MIT-licensed Java teaching examples from https://github.com/Sandeep-BA/belgavis-lab at commit 34a6b47. The adaptation renames the synthetic fixtures to the fictional Belgavi's Book Store help desk (for example, `TicketTools` became `HelpDeskTools` and DEMO-NNN tickets became CASE-NNNN cases); behavior is unchanged apart from fixture strings and the four-digit CASE-NNNN identifier format. No Google framework source is copied. Maven downloads ADK 1.12.0 and its dependencies under their respective licenses. `LICENSE` preserves the teaching code's MIT license.

`python/` is original code for this book, also offered under `LICENSE`. Its worker remains independent. The expanded edition adds original `DeskStore`, `DurableDeskTool`, `DeskCli`, and `DeskTest` Java sources and extends the offline fixture. They integrate ADK dispatch with a local SQLite draft store using sqlite-jdbc 3.49.1.0. Dependency licenses remain with their owners; no dependency implementation source is copied.

The companion repository https://github.com/Sandeep-BA/ai-agents-that-recover-code carries this code under the same license.

An authenticated network boundary remains an architectural exercise. Java business receipts are durable. Starter conversation sessions are in memory; the optional PostgresSessions adapter persists scoped conversation state and events. The Python worker supplies the separate persistent retry-budget comparison.

The upstream google/adk-java repository (https://github.com/google/adk-java/tree/v1.12.0) is a framework-reading reference; the examples depend on Google's published Maven artifact at that version, not on a source checkout. AICassindra article links provide optional background; the book is not a copy of those articles or of private video scripts.


The integrated expansion adds original `dev.belgavi.adk.product` code, `ProductTest`, planning/budget support, product instructions, and `scripts/run_product.py`, authored for Sandeep Belgavi under the same MIT code license. The PostgreSQL and provider additions are part of the same project. The book records the revision of this repository that its text was checked against, with a hash for every file. The diagrams are original book artwork. No third-party framework implementation was copied.

The `dev.belgavi.depth` examples and DepthTest are original additions credited to Sandeep Belgavi under LICENSE. They are part of the main companion Maven project; no separate revision edition is required. Live provider behavior and production deployment are not claimed.

## Public reference extension

See REFERENCE.md for redbus-labs/adk-java at commit 6352c400e995d77c5ab3e3ba1e155395377f9a21, an Apache-2.0 public fork with upstream and contributor attribution retained. Optional model adapters are dependencies built from that source; no framework implementation is relicensed as book code. JdbcBackend, PostgresSessions and ProviderModels are original book integration code. The story uses only fictional/synthetic examples and makes no employer endorsement or deployment claim.
