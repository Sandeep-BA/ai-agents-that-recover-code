"""Deterministic outcome evaluation, not a model benchmark. Author: Sandeep Belgavi."""
import json
import tempfile
from pathlib import Path
from harness import Desk, Request


def evaluate():
    cases = json.loads(Path(__file__).with_name("eval_cases.json").read_text())
    results = []
    for case in cases:
        with tempfile.TemporaryDirectory() as directory:
            desk = Desk(Path(directory)/"desk.db")
            try:
                desk.seed()
                try:
                    desk.submit(Request("demo",case["id"],case["case_id"],case["action"]),case["principal"])
                    outcome = desk.run("demo",case["id"])["state"]
                except PermissionError:
                    outcome = "unauthorized"
                except ValueError:
                    outcome = "invalid"
                drafts = desk.db.execute("SELECT count(*) FROM drafts").fetchone()[0]
                passed = outcome == case["expected"] and drafts == case["drafts"]
                results.append({"id":case["id"],"outcome":outcome,"drafts":drafts,"passed":passed})
            finally:
                desk.close()
    return {"scope":"Six synthetic deterministic contract cases; not live-model quality", "passed":sum(r["passed"] for r in results),"total":len(results),"results":results}


if __name__ == "__main__":
    report = evaluate()
    print(json.dumps(report,indent=2))
    raise SystemExit(0 if report["passed"]==report["total"] else 1)
