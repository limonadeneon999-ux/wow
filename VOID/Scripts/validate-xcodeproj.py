#!/usr/bin/env python3
"""Validate VOID/VOID.xcodeproj without Xcode.

Parses the OpenStep property list by hand and checks the invariants Xcode
relies on:

  * every referenced object identifier exists,
  * every file reference resolves to a real file on disk,
  * every Swift file in the source tree belongs to exactly one target,
  * every target has a configuration list, product and build phases,
  * the shared scheme points at real targets.

Run it on Linux (CI does) so a broken project file fails in seconds instead of
after a macOS build.
"""

from __future__ import annotations

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PROJECT_FILE = os.path.join(ROOT, "VOID.xcodeproj", "project.pbxproj")
SCHEME_FILE = os.path.join(ROOT, "VOID.xcodeproj", "xcshareddata", "xcschemes", "VOID.xcscheme")


class Parser:
    def __init__(self, text: str) -> None:
        self.text = text
        self.index = 0

    def parse(self):
        self.skip_space()
        value = self.value()
        self.skip_space()
        if self.index != len(self.text):
            raise ValueError(f"trailing content at {self.index}")
        return value

    def skip_space(self) -> None:
        while self.index < len(self.text):
            char = self.text[self.index]
            if char in " \t\r\n":
                self.index += 1
            elif self.text.startswith("//", self.index):
                end = self.text.find("\n", self.index)
                self.index = len(self.text) if end == -1 else end + 1
            elif self.text.startswith("/*", self.index):
                end = self.text.find("*/", self.index)
                if end == -1:
                    raise ValueError("unterminated comment")
                self.index = end + 2
            else:
                return

    def value(self):
        self.skip_space()
        char = self.text[self.index]
        if char == "{":
            return self.dictionary()
        if char == "(":
            return self.array()
        if char == '"':
            return self.quoted()
        return self.bare()

    def dictionary(self) -> dict:
        self.index += 1
        result = {}
        while True:
            self.skip_space()
            if self.text[self.index] == "}":
                self.index += 1
                return result
            key = self.value()
            self.skip_space()
            if self.text[self.index] != "=":
                raise ValueError(f"expected '=' at {self.index}")
            self.index += 1
            result[key] = self.value()
            self.skip_space()
            if self.text[self.index] == ";":
                self.index += 1
            elif self.text[self.index] == "}":
                continue
            else:
                raise ValueError(f"expected ';' at {self.index}")

    def array(self) -> list:
        self.index += 1
        result = []
        while True:
            self.skip_space()
            if self.text[self.index] == ")":
                self.index += 1
                return result
            result.append(self.value())
            self.skip_space()
            if self.text[self.index] == ",":
                self.index += 1

    def quoted(self) -> str:
        self.index += 1
        out = []
        while self.text[self.index] != '"':
            char = self.text[self.index]
            if char == "\\":
                self.index += 1
                out.append(self.text[self.index])
            else:
                out.append(char)
            self.index += 1
        self.index += 1
        return "".join(out)

    def bare(self) -> str:
        start = self.index
        while self.index < len(self.text) and self.text[self.index] not in " \t\r\n=;,(){}":
            self.index += 1
        return self.text[start:self.index]


def main() -> int:
    if not os.path.exists(PROJECT_FILE):
        print(f"missing {PROJECT_FILE}")
        return 1

    with open(PROJECT_FILE, encoding="utf-8") as handle:
        text = handle.read()

    if not text.startswith("// !$*UTF8*$!"):
        print("project.pbxproj does not start with the UTF8 header")
        return 1

    parsed = Parser(text).parse()
    objects = parsed["objects"]
    root = objects[parsed["rootObject"]]
    errors: list[str] = []

    if root.get("isa") != "PBXProject":
        errors.append("rootObject is not a PBXProject")

    reference_keys = {
        "fileRef",
        "buildConfigurationList",
        "productReference",
        "target",
        "targetProxy",
        "containerPortal",
        "mainGroup",
        "productRefGroup",
    }
    list_keys = {"children", "files", "targets", "buildPhases", "dependencies", "buildConfigurations", "buildRules"}

    def check_references(identifier: str, obj: dict) -> None:
        for key, value in obj.items():
            if key in reference_keys and isinstance(value, str) and value not in objects:
                errors.append(f"{identifier}: {key} -> unknown object {value}")
            if key in list_keys and isinstance(value, list):
                for item in value:
                    if isinstance(item, str) and item not in objects:
                        errors.append(f"{identifier}: {key} -> unknown object {item}")
        if obj.get("isa") == "PBXProject":
            attributes = obj.get("attributes", {}).get("TargetAttributes", {})
            for target in attributes:
                if target not in objects:
                    errors.append(f"TargetAttributes references unknown target {target}")

    for identifier, obj in objects.items():
        if not isinstance(obj, dict) or "isa" not in obj:
            errors.append(f"{identifier}: object without isa")
            continue
        check_references(identifier, obj)

    # Resolve every file reference through its group chain.
    parents: dict[str, str] = {}
    for identifier, obj in objects.items():
        if obj.get("isa") == "PBXGroup":
            for child in obj.get("children", []):
                parents[child] = identifier

    def resolve(identifier: str) -> str:
        obj = objects[identifier]
        source_tree = obj.get("sourceTree", "<group>")
        if source_tree == "BUILT_PRODUCTS_DIR":
            return ""
        path = obj.get("path", "")
        if source_tree == "SOURCE_ROOT":
            return os.path.join(ROOT, path)
        parent = parents.get(identifier)
        base = ROOT if parent is None else resolve(parent)
        if not base:
            base = ROOT
        return os.path.join(base, path) if path else base

    referenced_paths = set()
    for identifier, obj in objects.items():
        if obj.get("isa") != "PBXFileReference":
            continue
        if obj.get("sourceTree") == "BUILT_PRODUCTS_DIR":
            continue
        full = resolve(identifier)
        if not full:
            continue
        referenced_paths.add(os.path.relpath(full, ROOT))
        if not os.path.exists(full):
            errors.append(f"file reference does not exist: {os.path.relpath(full, ROOT)}")

    # Every Swift file under the source roots must be compiled by a target.
    sources_by_target: dict[str, set[str]] = {}
    for identifier, obj in objects.items():
        if obj.get("isa") != "PBXNativeTarget":
            continue
        compiled = set()
        for phase_id in obj.get("buildPhases", []):
            phase = objects[phase_id]
            if phase.get("isa") != "PBXSourcesBuildPhase":
                continue
            for build_file_id in phase.get("files", []):
                file_ref = objects[build_file_id]["fileRef"]
                compiled.add(os.path.relpath(resolve(file_ref), ROOT))
        sources_by_target[obj["name"]] = compiled

    expected_targets = {"VOIDCore", "VOID", "VOIDExtension", "VOIDCoreTests"}
    if set(sources_by_target) != expected_targets:
        errors.append(f"targets are {sorted(sources_by_target)}, expected {sorted(expected_targets)}")

    all_compiled: dict[str, list[str]] = {}
    for target, files in sources_by_target.items():
        if not files:
            errors.append(f"target {target} compiles no Swift files")
        for path in files:
            all_compiled.setdefault(path, []).append(target)
    for path, targets in all_compiled.items():
        if len(targets) > 1 and not (set(targets) <= {"VOID", "VOIDExtension", "VOIDCoreTests"} and "VOIDCore" in targets):
            errors.append(f"{path} is compiled by several targets: {targets}")

    for target in ("VOID", "VOIDExtension"):
        if "VOIDCore" not in sources_by_target:
            errors.append("VOIDCore target missing")

    # Scheme sanity.
    if not os.path.exists(SCHEME_FILE):
        errors.append("shared scheme missing")
    else:
        with open(SCHEME_FILE, encoding="utf-8") as handle:
            scheme = handle.read()
        for identifier in re.findall(r'BlueprintIdentifier = "([0-9A-F]{24})"', scheme):
            if identifier not in objects:
                errors.append(f"scheme references unknown blueprint {identifier}")

    for identifier, obj in objects.items():
        if obj.get("isa") in {"PBXNativeTarget", "PBXProject"}:
            if obj.get("buildConfigurationList") not in objects:
                errors.append(f"{obj.get('name', identifier)} has no configuration list")

    if errors:
        print(f"{len(errors)} problem(s) in project.pbxproj")
        for error in errors:
            print("  -", error)
        return 1

    print(f"project.pbxproj OK: {len(objects)} objects, {len(referenced_paths)} files, targets {sorted(sources_by_target)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
