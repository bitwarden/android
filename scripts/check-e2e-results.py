#!/usr/bin/env python3
"""Checks the end-to-end UI test results from the CI emulator run (see test-device.yml).

The connected test task can report success after failing to install, with no tests run, so the
result files are checked directly. Prints each failed test with the first lines of its error,
since test outputs aren't uploaded. Exits 1 when no tests ran or any failed.

Usage:
    $ python3 scripts/check-e2e-results.py
"""

import glob
import sys
import xml.etree.ElementTree as ET

RESULTS_GLOB = "app/build/outputs/androidTest-results/connected/**/TEST-*.xml"
ERROR_LINES = 3


def main() -> int:
    files = glob.glob(RESULTS_GLOB, recursive=True)
    tests = failures = 0
    for path in files:
        root = ET.parse(path).getroot()
        for suite in root.iter("testsuite"):
            tests += int(suite.get("tests", 0))
            failures += int(suite.get("failures", 0)) + int(suite.get("errors", 0))
        for case in root.iter("testcase"):
            for problem in case.findall("failure") + case.findall("error"):
                first_lines = "\n    ".join((problem.text or "").strip().splitlines()[:ERROR_LINES])
                print(f"FAILED {case.get('classname')}#{case.get('name')}:\n    {first_lines}")
    print(f"{tests} test(s) ran, {failures} failed or errored ({len(files)} result file(s)).")
    return 1 if tests == 0 or failures else 0


if __name__ == "__main__":
    sys.exit(main())
