"""Separate-JVM product failure rehearsal. Author: Sandeep Belgavi."""
from contextlib import closing
import json
import os
import sqlite3
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAVEN = "mvn.cmd" if os.name == "nt" else "mvn"
MAIN = "-Dexec.mainClass=dev.belgavi.adk.product.ProductCli"


def main():
    observations = []
    (ROOT/"tmp").mkdir(exist_ok=True)
    (ROOT/"output").mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="product-", dir=ROOT/"tmp") as temp:
        folder = Path(temp)
        def run(command, expect=0):
            # Relative path has no spaces; every CLI invocation is a fresh JVM.
            relative = folder.relative_to(ROOT).as_posix()
            args = [MAVEN, "-q", "-f", "pom.xml",
                    "compile", "exec:java", MAIN,
                    f"-Dexec.args={relative} {command}"]
            result = subprocess.run(args, cwd=ROOT, text=True,
                                    capture_output=True, timeout=180)
            assert (result.returncode == 0) == (expect == 0), result.stderr + result.stdout
            return result.stdout
        run("init")
        run("propose refund-1")
        with closing(sqlite3.connect(folder/"support.db")) as c:
            assert c.execute("SELECT state FROM operations").fetchone()[0] == "WAITING"
        observations.append("ADK proposal persists without approval")
        run("approve refund-1")
        run("execute refund-1 AFTER_EFFECT", expect=1)
        with closing(sqlite3.connect(folder/"support.db")) as c:
            assert c.execute("SELECT state FROM operations").fetchone()[0] == "UNKNOWN"
        with closing(sqlite3.connect(folder/"provider.db")) as c:
            assert c.execute("SELECT count(*) FROM payments").fetchone()[0] == 1
        observations.append("lost response leaves one provider effect and UNKNOWN")
        result = run("execute refund-1 NONE")
        assert "state=DONE" in result
        run("execute refund-1 NONE")
        with closing(sqlite3.connect(folder/"provider.db")) as c:
            assert c.execute("SELECT count(*) FROM payments").fetchone()[0] == 1
        with closing(sqlite3.connect(folder/"support.db")) as c:
            assert c.execute("SELECT balance FROM orders").fetchone()[0] == 9500
            assert c.execute("SELECT attempts FROM operations").fetchone()[0] == 1
        observations.append("fresh JVM reconciles; replay adds no effect or debit")
        assert list((folder/"artifacts/demo").glob("*.txt"))
        observations.append("ADK evidence artifact exists")
    report = {"environment": os.name, "live_model": "not run",
              "macos_execution": "not run", "checks": observations}
    (ROOT/"output/product-report.json").write_text(json.dumps(report, indent=2)+"\n")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()

