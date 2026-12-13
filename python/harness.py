"""Synthetic durable help desk for the fictional Belgavi's Book Store. Author: Sandeep Belgavi.

Single-host teaching reference. No network, actual customer data, or LLM.
The action and checkpoint share one SQLite transaction; external effects do not.
"""
import argparse
import hashlib
import json
import re
import sqlite3
from dataclasses import dataclass
from pathlib import Path


class Conflict(ValueError):
    """The same operation key was reused for a different intent."""


@dataclass(frozen=True)
class Request:
    tenant: str
    key: str
    case_id: str
    action: str = "draft"


class Desk:
    def __init__(self, path: str | Path):
        self.db = sqlite3.connect(path, timeout=5, isolation_level=None)
        self.db.row_factory = sqlite3.Row
        self.db.executescript("""
          PRAGMA foreign_keys=ON;
          CREATE TABLE IF NOT EXISTS cases(
            tenant TEXT, id TEXT, status TEXT, PRIMARY KEY(tenant,id));
          CREATE TABLE IF NOT EXISTS jobs(
            tenant TEXT, key TEXT, digest TEXT, case_id TEXT, action TEXT,
            state TEXT, attempts INTEGER NOT NULL DEFAULT 0,
            result TEXT, PRIMARY KEY(tenant,key));
          CREATE TABLE IF NOT EXISTS drafts(
            tenant TEXT, key TEXT, text TEXT, PRIMARY KEY(tenant,key),
            FOREIGN KEY(tenant,key) REFERENCES jobs(tenant,key));
          CREATE TABLE IF NOT EXISTS events(
            seq INTEGER PRIMARY KEY, tenant TEXT, key TEXT,
            event TEXT, FOREIGN KEY(tenant,key) REFERENCES jobs(tenant,key));
        """)

    def close(self):
        self.db.close()

    def seed(self):
        self.db.execute("INSERT OR IGNORE INTO cases VALUES(?,?,?)",
                        ("demo", "CASE-1001", "open"))

    @staticmethod
    def validate(r):
        if not re.fullmatch(r"[a-z0-9-]{1,32}", r.tenant):
            raise ValueError("invalid tenant")
        if not re.fullmatch(r"[A-Za-z0-9-]{1,64}", r.key):
            raise ValueError("invalid operation key")
        if not re.fullmatch(r"CASE-[0-9]{4}", r.case_id):
            raise ValueError("invalid case")
        if r.action not in {"draft", "export"}:
            raise ValueError("unknown action")

    def submit(self, r: Request, principal: str):
        # principal is a trusted caller argument in this local fixture only.
        self.validate(r)
        if principal != r.tenant:
            raise PermissionError("tenant mismatch")
        digest = hashlib.sha256(json.dumps(
            [r.case_id, r.action], separators=(",", ":")).encode()).hexdigest()
        self.db.execute("BEGIN IMMEDIATE")
        try:
            old = self.db.execute("SELECT * FROM jobs WHERE tenant=? AND key=?",
                                  (r.tenant, r.key)).fetchone()
            if old and old["digest"] != digest:
                raise Conflict("key reused with different intent")
            if not old:
                self.db.execute("INSERT INTO jobs(tenant,key,digest,case_id,action,state) VALUES(?,?,?,?,?,?)",
                                (r.tenant,r.key,digest,r.case_id,r.action,"pending"))
                self.event(r.tenant, r.key, "accepted")
            self.db.execute("COMMIT")
        except BaseException:
            self.db.execute("ROLLBACK")
            raise
        return self.get(r.tenant, r.key)

    def event(self, tenant, key, name):
        self.db.execute("INSERT INTO events(tenant,key,event) VALUES(?,?,?)", (tenant,key,name))

    def get(self, tenant, key):
        row = self.db.execute("SELECT * FROM jobs WHERE tenant=? AND key=?", (tenant,key)).fetchone()
        if row is None:
            raise KeyError("unknown job")
        return dict(row)

    def run(self, tenant, key, *, budget=3, fail=False, crash=False):
        if budget < 1:
            raise ValueError("budget must be positive")
        self.db.execute("BEGIN IMMEDIATE")
        try:
            job = self.get(tenant, key)
            if job["state"] != "pending":
                self.db.execute("COMMIT")
                return job
            if job["attempts"] >= budget:
                state, result = "exhausted", "retry budget exhausted"
            elif job["action"] == "export":
                state, result = "denied", "export is disabled"
            else:
                self.db.execute("UPDATE jobs SET attempts=attempts+1 WHERE tenant=? AND key=?", (tenant,key))
                record = self.db.execute("SELECT status FROM cases WHERE tenant=? AND id=?",
                                        (tenant,job["case_id"])).fetchone()
                if record is None:
                    state, result = "abstained", "case unavailable"
                elif fail:
                    state, result = "pending", "transient fixture failure"
                else:
                    state, result = "done", f"Case {job['case_id']} is {record['status']}; human review required."
                    self.db.execute("INSERT INTO drafts VALUES(?,?,?)", (tenant,key,result))
                    if crash:
                        raise RuntimeError("injected crash before checkpoint")
            self.db.execute("UPDATE jobs SET state=?,result=? WHERE tenant=? AND key=?", (state,result,tenant,key))
            self.event(tenant,key,state)
            self.db.execute("COMMIT")
        except BaseException:
            self.db.execute("ROLLBACK")
            raise
        return self.get(tenant,key)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--db", default="desk.db")
    parser.add_argument("--key", default="lesson-1")
    parser.add_argument("--case", default="CASE-1001")
    parser.add_argument("--action", choices=["draft","export"], default="draft")
    parser.add_argument("--fail", action="store_true")
    parser.add_argument("--crash", action="store_true")
    args = parser.parse_args()
    desk = Desk(args.db)
    try:
        desk.seed()
        desk.submit(Request("demo",args.key,args.case,args.action), "demo")
        print(json.dumps(desk.run("demo",args.key,fail=args.fail,crash=args.crash), indent=2))
    finally:
        desk.close()


if __name__ == "__main__":
    main()
