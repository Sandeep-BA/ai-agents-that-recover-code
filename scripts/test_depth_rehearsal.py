"""Regression checks for rehearsal evidence. Author: Sandeep Belgavi."""
import os
import unittest
import xml.etree.ElementTree as ET
from unittest.mock import patch
from run_depth import test_summary


def suite(classname, names, skipped=(), failures=0):
    root = ET.Element("testsuite", tests=str(len(names)), failures=str(failures),
                      errors="0", skipped=str(len(skipped)))
    for name in names:
        case = ET.SubElement(root, "testcase", classname=classname, name=name)
        if name in skipped:
            ET.SubElement(case, "skipped")
    return root


class EvidenceTests(unittest.TestCase):
    def core(self):
        return suite("dev.belgavi.depth.DepthTest", ["checkpointRecovery"])

    def postgres(self):
        name = "sessionsPersistAndAllOperationsRemainOwnerScoped"
        return suite("dev.belgavi.adk.product.PostgresIntegrationTest", [name], [name])

    @patch.dict(os.environ, {"BOOK_PG_TEST": "false"})
    def test_optional_checks_are_reported_not_counted_as_passes(self):
        name = "pinnedReferenceAdaptersConstructWithoutInvokingModels"
        provider = suite("dev.belgavi.adk.product.ProviderTest", [name], [name])
        passed, skipped = test_summary([self.core(), self.postgres(), provider])
        self.assertEqual(len(passed), 1)
        self.assertEqual(len(skipped), 2)

    def test_skipped_core_check_is_a_failure(self):
        with self.assertRaisesRegex(AssertionError, "Unexpected skipped"):
            test_summary([suite("dev.belgavi.depth.DepthTest", ["checkpointRecovery"], ["checkpointRecovery"])])

    @patch.dict(os.environ, {"BOOK_PG_TEST": "true"})
    def test_enabled_database_check_cannot_be_silently_skipped(self):
        with self.assertRaisesRegex(AssertionError, "Unexpected skipped"):
            test_summary([self.core(), self.postgres()])

    def test_failed_suite_is_rejected(self):
        with self.assertRaisesRegex(AssertionError, "failures or errors"):
            test_summary([suite("dev.belgavi.depth.DepthTest", ["checkpointRecovery"], failures=1)])

    def test_missing_reports_or_depth_tests_are_rejected(self):
        for suites in [[], [suite("OtherTest", ["passes"])]]:
            with self.assertRaises(AssertionError):
                test_summary(suites)


if __name__ == "__main__":
    unittest.main()
