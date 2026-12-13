"""Behavioral regression tests. Author: Sandeep Belgavi."""
import tempfile
import unittest
from pathlib import Path
from harness import Conflict, Desk, Request


class HarnessTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.path = Path(self.tmp.name) / "desk.db"
        self.desk = Desk(self.path)
        self.desk.seed()
        self.r = Request("demo", "a", "CASE-1001")

    def tearDown(self):
        self.desk.close()
        self.tmp.cleanup()

    def test_replay_creates_one_draft(self):
        self.desk.submit(self.r,"demo")
        a = self.desk.run("demo","a")
        self.desk.submit(self.r,"demo")
        self.assertEqual(a,self.desk.run("demo","a"))
        self.assertEqual(1,self.desk.db.execute("SELECT count(*) FROM drafts").fetchone()[0])

    def test_conflicting_key_rejected(self):
        self.desk.submit(self.r,"demo")
        with self.assertRaises(Conflict):
            self.desk.submit(Request("demo","a","CASE-1002"),"demo")

    def test_wrong_tenant_rejected(self):
        with self.assertRaises(PermissionError):
            self.desk.submit(self.r,"other")

    def test_invalid_case_rejected(self):
        with self.assertRaises(ValueError):
            self.desk.submit(Request("demo","a","../../secret"),"demo")

    def test_denied_action_has_no_effect(self):
        self.desk.submit(Request("demo","a","CASE-1001","export"),"demo")
        self.assertEqual("denied",self.desk.run("demo","a")["state"])
        self.assertEqual(0,self.desk.db.execute("SELECT count(*) FROM drafts").fetchone()[0])

    def test_missing_case_abstains(self):
        self.desk.submit(Request("demo","a","CASE-9999"),"demo")
        self.assertEqual("abstained",self.desk.run("demo","a")["state"])

    def test_crash_rolls_back_effect_and_checkpoint(self):
        self.desk.submit(self.r,"demo")
        with self.assertRaises(RuntimeError):
            self.desk.run("demo","a",crash=True)
        self.assertEqual(0,self.desk.db.execute("SELECT count(*) FROM drafts").fetchone()[0])
        self.assertEqual("pending",self.desk.get("demo","a")["state"])
        self.desk.close()
        self.desk = Desk(self.path)
        self.assertEqual("done",self.desk.run("demo","a")["state"])

    def test_persistent_retry_budget(self):
        self.desk.submit(self.r,"demo")
        for _ in range(3):
            self.assertEqual("pending",self.desk.run("demo","a",fail=True)["state"])
        self.desk.close()
        self.desk = Desk(self.path)
        self.assertEqual("exhausted",self.desk.run("demo","a")["state"])
        self.assertEqual(3,self.desk.get("demo","a")["attempts"])

    def test_tenant_lookup_is_scoped(self):
        self.desk.submit(Request("other","a","CASE-1001"),"other")
        self.assertEqual("abstained",self.desk.run("other","a")["state"])

    def test_audit_excludes_case_body(self):
        self.desk.submit(self.r,"demo")
        self.desk.run("demo","a")
        self.assertEqual(["accepted","done"], [r[0] for r in self.desk.db.execute("SELECT event FROM events ORDER BY seq")])

    def test_second_connection_sees_completed_receipt(self):
        self.desk.submit(self.r,"demo")
        self.desk.run("demo","a")
        other = Desk(self.path)
        try:
            self.assertEqual("done",other.run("demo","a")["state"])
        finally:
            other.close()

    def test_unknown_action_rejected(self):
        with self.assertRaises(ValueError):
            self.desk.submit(Request("demo","a","CASE-1001","delete"),"demo")


if __name__ == "__main__":
    unittest.main()
