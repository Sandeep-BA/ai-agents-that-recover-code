"""Run the Java ADK failure labs in separate processes. Author: Sandeep Belgavi."""
import json
import shutil
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def main():
    maven = shutil.which("mvn")
    if not maven:
        raise SystemExit("Maven is required on PATH")
    rows = []
    # A directory without spaces is not required: exec.args supports quoted paths.
    with tempfile.TemporaryDirectory(prefix="book-capstone-") as directory:
        database = Path(directory)/"desk.db"
        cases = [
            ("first", "replay", "CASE-1001", "NONE", "state=done", 1),
            ("restart replay", "replay", "CASE-1001", "NONE", "state=done", 1),
            ("intent conflict", "replay", "CASE-1002", "NONE", "state=conflict", 1),
            ("before commit", "crash", "CASE-1001", "BEFORE_COMMIT", "state=unavailable", 1),
            ("resume", "crash", "CASE-1001", "NONE", "state=done", 2),
            ("after commit", "lost", "CASE-1001", "AFTER_COMMIT", "state=unavailable", 3),
            ("recover receipt", "lost", "CASE-1001", "NONE", "state=done", 3),
            ("absent", "missing", "CASE-9999", "NONE", "state=abstained", 3),
        ]
        for label, key, case_id, fault, expected, count in cases:
            args = f'"{database.as_posix()}" {key} {case_id} {fault}'
            result = subprocess.run(
                [maven,"-q","-B","-ntp","-f",str(ROOT/"pom.xml"),
                 "compile","exec:java","-Dexec.mainClass=dev.belgavi.adk.DeskCli",
                 f"-Dexec.args={args}"], capture_output=True, text=True, timeout=120)
            if result.returncode or expected not in result.stdout or f"durable_drafts={count}" not in result.stdout:
                raise AssertionError(f"{label}:\n{result.stdout}\n{result.stderr}")
            rows.append({"case":label,"state":expected.split("=")[1],"total_drafts":count,"passed":True})
            print(f"PASS {label}: {expected}, total drafts {count}", flush=True)
    report = {"mode":"offline fixture through ADK; separate JVM for every case", "cases":rows,
              "limits":"No live model, remote API, OS crash, or external delivery"}
    (ROOT/"output").mkdir(exist_ok=True)
    (ROOT/"output/capstone-report.json").write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")


if __name__ == "__main__":
    main()
