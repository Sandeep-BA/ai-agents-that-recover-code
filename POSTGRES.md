# Continue the same case in PostgreSQL
Author: Sandeep Belgavi

Run the SQLite lost-response lab first. This extension changes persistence,
not approval or receipt semantics. See REFERENCE.md for the public reference
and why the teaching adapter deliberately differs from its session service.

Use a dedicated local PostgreSQL database and a role allowed to create schemas.
Do not point the teaching CLI at a production database. Database creation and
credential provisioning are outside the Java program; no database is dropped
by normal CLI commands. Supply these values through your local environment:
```
$env:BOOK_DATABASE = 'postgres'
$env:DBURL = 'jdbc:postgresql://127.0.0.1:5432/book_lab'
$env:DBUSER = 'YOUR_LOCAL_LAB_ROLE'
# Set DBPASSWORD securely, not in this file or source control.
$env:BOOK_SCHEMA = 'review_run_01'
```
On POSIX shells use `export NAME=value`. The reference uses DBURL/DBUSER/
DBPASSWORD; these same names configure this extension. A fresh BOOK_SCHEMA
is the PostgreSQL equivalent of a fresh SQLite directory. Changing only the
CLI directory does NOT reset PostgreSQL state. Keep schema names short enough
to add `_provider` (54 characters maximum).

Run PRODUCT.md's init/propose/approve/execute/status commands unchanged.
`propose` remains offline. Business tables and scoped ADK session JSONB live in
BOOK_SCHEMA; the simulated provider ledger is in BOOK_SCHEMA_provider with a
separate connection/commit. Evidence text files remain in the CLI directory.
After AFTER_EFFECT: UNKNOWN, one provider effect, balance9500. Recover with
NONE and replay: DONE, one effect, balance9500. No real payment occurs.

The persisted conversation uses app `belgavi_lab`, fixture user `demo_user`
and session ID KEY_COMMAND. The CLI is not authentication. One caller should
own a session turn at a time. Session history is separate from the durable
operation; restoring a conversation does not execute or approve an operation.

## Verify against a real local server
```
$env:BOOK_PG_TEST = 'true'
mvn -B -ntp '-Dtest=PostgresIntegrationTest' test
```
Tests create randomly named `test_...` schemas and remove only those schemas
afterward. Use the dedicated test database/role. Without BOOK_PG_TEST=true,
these integration tests are reported skipped, not passed.

To return to the starter in PowerShell:
```
Remove-Item Env:BOOK_DATABASE -ErrorAction SilentlyContinue
Remove-Item Env:BOOK_PG_TEST -ErrorAction SilentlyContinue
```
POSIX: `unset BOOK_DATABASE BOOK_PG_TEST`.

Limitations: whole-session JSONB grows with event history; no pruning policy,
general shared app/user scope, Redis caching or persistent artifact service is
implemented. Business writes use coarse table locks for a clear local teaching
contract. A production design needs scoped concurrency, migrations, identity,
retention, backup/restore and provider-specific failure testing.
