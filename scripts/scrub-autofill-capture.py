#!/usr/bin/env python3
"""Turns a raw autofill capture into an autofill catalog fixture.

Captures come from the debug menu's "Capture autofill requests" switch. They name the app or
website they were taken from, so before one is added to the catalog this script:
- replaces every identifying value given with --replace, in every string in the file
  (package names, activity names, web domains, view ids that name the company)
- drops the app version for app captures (web captures keep the browser version)
- adds "expectedResult" as a copy of "recordedResult", for review
- writes app/src/test/resources/autofill/catalog/<kind>/<catalog-id>.json

Keep the mapping (what each replacement stands for) outside the repo. Browser packages are not
replaced: the parser treats browser packages specially, so changing them changes the result.

After running it, read the printed review list for anything still identifying, check
"expectedResult", and correct it by hand if the parser got it wrong.

Usage:
    $ python3 scripts/scrub-autofill-capture.py <capture.json> <catalog-id> --kind app|web \\
        --replace <old>=<new> [--replace <old>=<new> ...]

Example:
    $ python3 scripts/scrub-autofill-capture.py ~/captures/com.acme.bank_fill_1765300000000.json \\
        AC-0004-fill --kind app \\
        --replace com.acme.bank.ui.LoginActivity=com.example.ac0004.LoginActivity \\
        --replace com.acme.bank=com.example.ac0004
"""

import argparse
import json
import os
import sys

CATALOG_DIR = "app/src/test/resources/autofill/catalog"


def parse_replacements(values: list[str]) -> list[tuple[str, str]]:
    replacements = []
    for value in values:
        old, separator, new = value.partition("=")
        if not separator or not old or not new:
            sys.exit(f"--replace must look like <old>=<new>, got: {value}")
        replacements.append((old, new))
    # Longest first, so a full activity name is replaced before the package it starts with.
    return sorted(replacements, key=lambda pair: len(pair[0]), reverse=True)


def scrub(value, replacements: list[tuple[str, str]]):
    if isinstance(value, dict):
        return {key: scrub(item, replacements) for key, item in value.items()}
    if isinstance(value, list):
        return [scrub(item, replacements) for item in value]
    if isinstance(value, str):
        for old, new in replacements:
            value = value.replace(old, new)
    return value


def strings_to_review(capture: dict) -> list[str]:
    """Values most likely to identify the app or site, for a final check by eye."""
    found = set()
    metadata = capture.get("metadata", {})
    for key in ("packageName", "website"):
        if metadata.get(key):
            found.add(f"metadata.{key}: {metadata[key]}")

    def walk(node: dict) -> None:
        for key in ("idPackage", "webDomain", "idEntry", "contentDescription"):
            if node.get(key):
                found.add(f"{key}: {node[key]}")
        class_name = node.get("className") or ""
        if class_name and not class_name.startswith(("android.", "androidx.")):
            found.add(f"className: {class_name}")
        for child in node.get("children", []):
            walk(child)

    for window in capture.get("windows", []):
        if window.get("title"):
            found.add(f"window title: {window['title']}")
        if window.get("root"):
            walk(window["root"])
    return sorted(found)


def main() -> int:
    parser = argparse.ArgumentParser(description="Turn a raw autofill capture into a fixture.")
    parser.add_argument("capture", help="path to the raw capture JSON pulled from the device")
    parser.add_argument("catalog_id", help="fixture ID and file name, e.g. AC-0004-fill")
    parser.add_argument("--kind", required=True, choices=("app", "web"), help="catalog folder")
    parser.add_argument(
        "--replace",
        action="append",
        default=[],
        metavar="OLD=NEW",
        help="replace OLD with NEW in every string; repeat for each value",
    )
    parser.add_argument("--force", action="store_true", help="overwrite an existing fixture")
    args = parser.parse_args()

    output = os.path.join(CATALOG_DIR, args.kind, f"{args.catalog_id}.json")
    if os.path.exists(output) and not args.force:
        sys.exit(f"{output} already exists. Use --force to overwrite it.")

    with open(args.capture) as file:
        capture = json.load(file)
    if "recordedResult" not in capture:
        sys.exit(f"{args.capture} has no \"recordedResult\". Is it a capture file?")

    replacements = parse_replacements(args.replace)
    capture = scrub(capture, replacements)
    if args.kind == "app":
        capture.get("metadata", {}).pop("packageVersion", None)

    fixture = {"schemaVersion": capture.get("schemaVersion")}
    if "knownIssue" in capture:
        fixture["knownIssue"] = capture["knownIssue"]
    fixture["expectedResult"] = capture.get("expectedResult", capture["recordedResult"])
    fixture["metadata"] = capture.get("metadata")
    fixture["windows"] = capture.get("windows")
    fixture["recordedResult"] = capture["recordedResult"]

    text = json.dumps(fixture, indent=4, ensure_ascii=False)
    leftovers = [old for old, _ in replacements if old in text]
    if leftovers:
        sys.exit(f"Replaced values still appear in the output: {leftovers}")

    os.makedirs(os.path.dirname(output), exist_ok=True)
    with open(output, "w") as file:
        file.write(text + "\n")

    print(f"Wrote {output}")
    print("Check these for anything that still identifies the app or site:")
    for line in strings_to_review(fixture):
        print(f"    {line}")
    print("Then review \"expectedResult\" and correct it if the parser got it wrong.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
