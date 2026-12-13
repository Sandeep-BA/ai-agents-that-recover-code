# AI Agents That Recover: companion code

**Author: Sandeep Belgavi.** Runnable code, tests and setup notes for the book
**AI Agents That Recover: Build, Test, and Debug Agent Systems with Java and Google ADK**
by Sandeep Belgavi (first edition, 2026). The book's text is not included here.

The book follows the help desk of Belgavi's Book Store, a fictional online bookstore, from a first ADK agent to a durable application
that survives replays, conflicting requests and failures on either side of a commit.
This repository holds the code; the book explains it.

| Path | What it is | Needs |
|---|---|---|
| `src/` | Java ADK application, offline model fixture, SQLite draft and receipt store, baseline and opt-in tests | Java 17+, Maven 3.9+ |
| `python/` | Reliability reference: request contracts, permissions, retry states, deterministic evaluation | Python 3.11+, standard library only |
| `scripts/run_capstone.py` | Eight capstone failure scenarios, each in a separate JVM | Python 3.11+, Maven |

The default offline labs need no API key, paid model call or cloud account. The Java examples use an offline
model fixture so every run is deterministic.

## Repository layout

```text
src/main/java/    Java application
src/test/java/    Java tests
python/          Python reliability reference and tests
scripts/         Failure and recovery rehearsals
pom.xml          Maven build
PRODUCT.md       Application walkthrough
DEPTH.md         Advanced labs
```

The book uses this same layout. Run Maven from the repository root and use `python/` for the Python reference.
The book names the exact Git revision its text was checked against; check out that revision to match the printed pages.

## Run it

From the repository root:

```
mvn test
python -m unittest discover -s python -v
python python/evaluate.py
python scripts/run_capstone.py
```

Run one capstone case by hand (one line; PowerShell quoting shown):

```
mvn compile exec:java -Dexec.mainClass=dev.belgavi.adk.DeskCli '-Dexec.args=desk.db op-1 CASE-1001 NONE'
```

Repeat with the same key to see a replay. Use `BEFORE_COMMIT` or `AFTER_COMMIT` as the last
argument on a new key to watch each failure window.

## Integrated product and depth labs

See [PRODUCT.md](PRODUCT.md) and [DEPTH.md](DEPTH.md) for Windows and macOS commands, expected results and limitations. Run `python scripts/run_product.py` and `python scripts/run_depth.py` from the repository root (use `python3` on macOS). The depth script runs all 59 baseline Java tests plus opt-in database/reference checks and a separate-process checkpoint rehearsal.

## PostgreSQL and provider continuation

Use POSTGRES.md for the optional persistent-session/business-store lab and PROVIDERS.md for explicit Gemini/Ollama/Bedrock selection. REFERENCE.md records the public fork source pin and attribution. The normal labs remain offline.

## Where it has been run

Every push runs the Java and Python suites with GitHub Actions on Ubuntu, Java 17 and Python 3.11 (see `.github/workflows/test.yml`).
The author's local checks passed on Windows with Java 23 and Maven 3.9.12. Java 17 is the source target.
macOS execution and live-provider or cloud deployment have not been verified. Optional live examples require separate credentials and may incur provider charges.

## What this is not

These are teaching programs. They are not a production service, a security boundary for
real data, or a benchmark of any live model.

## Errata and questions

Found a mistake in the code or the book? Please open an issue on this repository.

## License

Code: MIT, see [`LICENSE`](LICENSE) and [`PROVENANCE.md`](PROVENANCE.md).
The book's text is not included here and is not covered by this license.

Java is a registered trademark of Oracle and/or its affiliates. Google and Agent Development
Kit are trademarks of Google LLC. This project is independent and is not affiliated with or
endorsed by Google or Oracle.

## Visibility

This repository is public. Its first commit is the revision that the first edition of the book names on page 119. Later corrections arrive as new commits, so check out that revision to run the code exactly as the book prints it.
