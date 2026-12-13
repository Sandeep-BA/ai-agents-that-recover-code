"""Run deterministic labs and a separate-JVM checkpoint rehearsal. Author: Sandeep Belgavi."""
from pathlib import Path
from datetime import datetime, timezone
import hashlib
import json
import os
import platform
import re
import subprocess
import tempfile
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/"output"
MAVEN="mvn.cmd" if os.name=="nt" else "mvn"

def run(args):
    p=subprocess.run(args,cwd=ROOT,text=True,capture_output=True,timeout=240)
    if p.returncode:
        raise RuntimeError(p.stdout+"\n"+p.stderr)
    return re.sub(r"\x1b\[[0-9;]*m","",p.stdout).strip()

def cli(args):
    return json.loads(run([MAVEN,"-q","-f","pom.xml","compile","exec:java",
                           "-Dexec.mainClass=dev.belgavi.depth.DepthCli", "-Dexec.args="+args]))

def test_summary(suites):
    """Keep optional integration skips distinct from successful core tests."""
    if not suites:
        raise AssertionError("No Java test reports found")
    if any(int(s.get("failures", "0")) or int(s.get("errors", "0")) for s in suites):
        raise AssertionError("Java test failures or errors; inspect target/surefire-reports")
    optional = {
        ("dev.belgavi.adk.product.ProviderTest", "pinnedReferenceAdaptersConstructWithoutInvokingModels"):
            "Requires the optional public-reference profile",
    }
    if os.getenv("BOOK_PG_TEST") != "true":
        for name in ("recoveryReplayAndConcurrentExecutionPreserveOneEffect",
                     "sessionsPersistAndAllOperationsRemainOwnerScoped",
                     "actualAdkPipelinePersistsHistoryAndLeavesProposalUnapproved"):
            optional[("dev.belgavi.adk.product.PostgresIntegrationTest", name)] = (
                "Requires BOOK_PG_TEST=true and a configured PostgreSQL server")
    passed, skipped = [], []
    for suite in suites:
        cases = suite.findall("testcase")
        if len(cases) != int(suite.get("tests", "0")):
            raise AssertionError("Incomplete Java test report")
        for case in cases:
            key = (case.get("classname"), case.get("name"))
            if case.find("failure") is not None or case.find("error") is not None:
                raise AssertionError(f"Java test failed: {key}")
            if case.find("skipped") is not None:
                if key not in optional:
                    raise AssertionError(f"Unexpected skipped Java test: {key}")
                skipped.append({"class": key[0], "test": key[1], "reason": optional[key]})
            else:
                passed.append({"class": key[0], "test": key[1]})
        if sum(c.find("skipped") is not None for c in cases) != int(suite.get("skipped", "0")):
            raise AssertionError("Inconsistent Java skipped-test count")
    if not any(p["class"] == "dev.belgavi.depth.DepthTest" for p in passed):
        raise AssertionError("No passing depth tests found")
    return passed, skipped


def main():
    OUT.mkdir(exist_ok=True)
    run([MAVEN,"-q","-f","pom.xml","clean","test"])
    suites=[ET.parse(p).getroot() for p in (ROOT/"target/surefire-reports").glob("TEST-*.xml")]
    passed, skipped = test_summary(suites)
    results=cli("all")
    expected={"lookup":"LOOKUP","refund":"REFUND_PROPOSAL","missing":"HUMAN_REVIEW",
              "over-limit":"HUMAN_REVIEW"}
    for name,route in expected.items():
        row=results[name]
        assert row["outcome"]=="ACCEPTED" and row["rounds"]==2
        assert json.loads(row["state"]["draft"])["route"]==route
    assert results["exhaustion"]["outcome"]=="EXHAUSTED"
    assert results["exhaustion"]["modelCalls"]==3
    with tempfile.TemporaryDirectory(prefix="depth-check-",dir=ROOT) as tmp:
        relative=(Path(tmp)/"session.db").relative_to(ROOT).as_posix()
        written=cli("checkpoint-write "+relative)
        read=cli("checkpoint-read "+relative)
        assert written["revision"]==read["revision"]==1
        assert read["state"]=={"draft":"awaiting review"}
    (OUT/"depth-offline-run.json").write_text(json.dumps(results,indent=2)+"\n",encoding="utf-8")
    report={"verified_at_utc":datetime.now(timezone.utc).isoformat(),"platform":platform.system(),
        "java":run(["java","-version"]) or "See Maven runtime below",
        "maven":run([MAVEN,"-version"]),"adk":"1.12.0",
        "tests_passed":len(passed),
        "tests_skipped":len(skipped), "optional_checks_skipped":skipped,
        "tests":[case["test"] for case in passed],
        "offline_scenarios":list(results),"separate_jvm_checkpoint":"passed",
        
        "live_model":"not run","macos":"not run" if platform.system()!="Darwin" else "executed",
        "deployment":"not performed","independent_review":"pending"}
    (OUT/"depth-report.json").write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")
    print(json.dumps({k:report[k] for k in ["tests_passed","tests_skipped","separate_jvm_checkpoint","offline_scenarios"]}))

if __name__=="__main__":
    main()
