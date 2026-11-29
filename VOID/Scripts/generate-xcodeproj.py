#!/usr/bin/env python3
"""Generate VOID/VOID.xcodeproj from the source tree.

The project file is generated rather than hand-edited so it stays consistent
with the directory layout and can be regenerated after adding a file:

    python3 VOID/Scripts/generate-xcodeproj.py

It emits a single project with four targets:

    VOIDCore        framework shared by the app, the extension and the tests
    VOID            macOS SwiftUI app
    VOIDExtension   Safari web extension (.appex)
    VOIDCoreTests   XCTest bundle hosted by the app

Everything is plain OpenStep property list output, so it stays reviewable in a
diff and needs no third-party tooling on CI.
"""

from __future__ import annotations

import hashlib
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PROJECT_NAME = "VOID"
BUNDLE_PREFIX = "com.void.adblock"


def uid(key: str) -> str:
    return hashlib.md5(key.encode("utf-8")).hexdigest()[:24].upper()


def quote(value: str) -> str:
    if value and all(ch.isalnum() or ch in "_./$+-" for ch in value):
        return value
    return '"' + value.replace("\\", "\\\\").replace('"', '\\"') + '"'


def serialize(value, indent: int = 0) -> str:
    pad = "\t" * indent
    if isinstance(value, dict):
        if not value:
            return "{}"
        lines = ["{"]
        for key, item in value.items():
            lines.append(f"{pad}\t{quote(key)} = {serialize(item, indent + 1)};")
        lines.append(pad + "}")
        return "\n".join(lines)
    if isinstance(value, list):
        if not value:
            return "()"
        if all(isinstance(item, str) for item in value):
            return "(" + ", ".join(quote(item) for item in value) + ",)"
        lines = ["("]
        for item in value:
            lines.append(f"{pad}\t{serialize(item, indent + 1)},")
        lines.append(pad + ")")
        return "\n".join(lines)
    if isinstance(value, bool):
        return "1" if value else "0"
    if isinstance(value, int):
        return str(value)
    return quote(str(value))


class Project:
    def __init__(self) -> None:
        self.objects: dict[str, dict] = {}
        self.comments: dict[str, str] = {}

    def add(self, key: str, obj: dict, comment: str) -> str:
        identifier = uid(key)
        if identifier in self.objects:
            raise SystemExit(f"duplicate object for {key}")
        self.objects[identifier] = obj
        self.comments[identifier] = comment
        return identifier

    def render(self, root_object: str) -> str:
        lines = ["// !$*UTF8*$!", "{", "\tarchiveVersion = 1;", "\tclasses = {};", "\tobjectVersion = 56;", "\tobjects = {"]
        for identifier in sorted(self.objects):
            comment = self.comments[identifier]
            body = serialize(self.objects[identifier], 2)
            lines.append(f"\t\t{identifier} /* {comment} */ = {body};")
        lines.append("\t};")
        lines.append(f"\trootObject = {root_object} /* Project object */;")
        lines.append("}")
        return "\n".join(lines) + "\n"


def swift_files(relative_dir: str) -> list[str]:
    directory = os.path.join(ROOT, relative_dir)
    found = []
    for base, _, files in os.walk(directory):
        for name in sorted(files):
            if name.endswith(".swift"):
                found.append(os.path.relpath(os.path.join(base, name), ROOT))
    return sorted(found)


def main() -> int:
    project = Project()

    groups: dict[str, list[str]] = {}
    file_refs: dict[str, str] = {}

    def add_group(key: str, path: str, parent: str | None, comment: str) -> str:
        identifier = project.add(
            f"group:{key}",
            {"isa": "PBXGroup", "children": [], "path": path, "sourceTree": "<group>"},
            comment,
        )
        groups[identifier] = []
        if parent:
            groups[parent].append(identifier)
        return identifier

    def add_file_ref(key: str, path: str, file_type: str, parent: str) -> str:
        identifier = project.add(
            f"file:{key}",
            {"isa": "PBXFileReference", "lastKnownFileType": file_type, "path": path, "sourceTree": "<group>"},
            os.path.basename(path),
        )
        file_refs[key] = identifier
        groups[parent].append(identifier)
        return identifier

    def add_product_ref(key: str, name: str, file_type: str, parent: str) -> str:
        identifier = project.add(
            f"product:{key}",
            {
                "isa": "PBXFileReference",
                "explicitFileType": file_type,
                "includeInIndex": 0,
                "path": name,
                "sourceTree": "BUILT_PRODUCTS_DIR",
            },
            name,
        )
        file_refs[key] = identifier
        groups[parent].append(identifier)
        return identifier

    main_group = project.add("group:main", {"isa": "PBXGroup", "children": [], "sourceTree": "<group>"}, "VOID")
    groups[main_group] = []

    products_group = project.add(
        "group:products", {"isa": "PBXGroup", "name": "Products", "children": [], "sourceTree": "<group>"}, "Products"
    )
    groups[products_group] = []
    groups[main_group].append(products_group)

    macos_group = add_group("macos", "macOS", main_group, "macOS")
    views_group = add_group("views", "Views", macos_group, "Views")
    shared_group = add_group("shared", "Shared", main_group, "Shared")
    core_group = add_group("core", "VOIDCore", shared_group, "VOIDCore")
    core_models = add_group("core-models", "Models", core_group, "Models")
    core_engine = add_group("core-engine", "Engine", core_group, "Engine")
    core_store = add_group("core-store", "Store", core_group, "Store")
    core_support = add_group("core-support", "Support", core_group, "Support")
    extension_group = add_group("extension", "SafariExtension", main_group, "SafariExtension")
    extension_swift = add_group("extension-swift", "Swift", extension_group, "Swift")
    tests_group = add_group("tests", "Tests", main_group, "Tests")
    core_tests_group = add_group("core-tests", "VOIDCoreTests", tests_group, "VOIDCoreTests")
    resources_group = add_group("resources", "Resources", main_group, "Resources")

    # --- Sources -------------------------------------------------------
    core_files: list[str] = []
    for directory, group in (
        ("Shared/VOIDCore/Models", core_models),
        ("Shared/VOIDCore/Engine", core_engine),
        ("Shared/VOIDCore/Store", core_store),
        ("Shared/VOIDCore/Support", core_support),
    ):
        for path in swift_files(directory):
            add_file_ref(path, os.path.basename(path), "sourcecode.swift", group)
            core_files.append(path)

    app_files: list[str] = []
    for path in swift_files("macOS"):
        parent = views_group if "/Views/" in path else macos_group
        add_file_ref(path, os.path.basename(path), "sourcecode.swift", parent)
        app_files.append(path)

    extension_files: list[str] = []
    for path in swift_files("SafariExtension/Swift"):
        add_file_ref(path, os.path.basename(path), "sourcecode.swift", extension_swift)
        extension_files.append(path)

    test_files: list[str] = []
    for path in swift_files("Tests/VOIDCoreTests"):
        add_file_ref(path, os.path.basename(path), "sourcecode.swift", core_tests_group)
        test_files.append(path)

    add_file_ref("app-info", "Info.plist", "text.plist.xml", macos_group)
    add_file_ref("app-entitlements", "Entitlements/VOID.entitlements", "text.plist.entitlements", macos_group)
    add_file_ref("ext-info", "Info.plist", "text.plist.xml", extension_group)
    add_file_ref(
        "ext-entitlements", "Entitlements/VOIDExtension.entitlements", "text.plist.entitlements", extension_group
    )
    add_file_ref("assets", "Assets.xcassets", "folder.assetcatalog", resources_group)

    # --- Products ------------------------------------------------------
    app_product = add_product_ref("app", "VOID.app", "wrapper.application", products_group)
    extension_product = add_product_ref("extension", "VOIDExtension.appex", "wrapper.app-extension", products_group)
    core_product = add_product_ref("core", "VOIDCore.framework", "wrapper.framework", products_group)
    tests_product = add_product_ref("tests", "VOIDCoreTests.xctest", "wrapper.cfbundle", products_group)

    # --- Build phases and targets -------------------------------------
    def build_files(paths: list[str], comment: str) -> list[str]:
        result = []
        for path in paths:
            identifier = project.add(
                f"buildfile:{comment}:{path}",
                {"isa": "PBXBuildFile", "fileRef": file_refs[path]},
                os.path.basename(path),
            )
            result.append(identifier)
        return result

    def framework_build_file(scope: str, key: str, comment: str, attributes: list[str] | None = None) -> str:
        settings = {"ATTRIBUTES": attributes} if attributes else {}
        obj = {"isa": "PBXBuildFile", "fileRef": file_refs[key]}
        if settings:
            obj["settings"] = settings
        return project.add(f"buildfile:{scope}:{key}", obj, comment)

    def phase(key: str, isa: str, files: list[str], extra: dict | None = None, comment: str = "") -> str:
        obj = {"isa": isa, "buildActionMask": 2147483647, "files": files, "runOnlyForDeploymentPostprocessing": 0}
        if extra:
            obj.update(extra)
        return project.add(f"phase:{key}", obj, comment or key)

    def script_phase(key: str, name: str, script: str) -> str:
        return project.add(
            f"phase:{key}",
            {
                "isa": "PBXShellScriptBuildPhase",
                "alwaysOutOfDate": 1,
                "buildActionMask": 2147483647,
                "files": [],
                "inputPaths": [],
                "name": name,
                "outputPaths": [],
                "runOnlyForDeploymentPostprocessing": 0,
                "shellPath": "/bin/sh",
                "shellScript": script,
            },
            name,
        )

    # VOIDCore
    core_sources = phase("core-sources", "PBXSourcesBuildPhase", build_files(core_files, "core"), comment="Sources")
    core_frameworks = phase("core-frameworks", "PBXFrameworksBuildPhase", [], comment="Frameworks")
    core_headers = phase("core-headers", "PBXHeadersBuildPhase", [], comment="Headers")
    core_resources = phase("core-resources", "PBXResourcesBuildPhase", [], comment="Resources")
    core_target = project.add(
        "target:core",
        {
            "isa": "PBXNativeTarget",
            "buildConfigurationList": None,
            "buildPhases": [core_headers, core_sources, core_frameworks, core_resources],
            "buildRules": [],
            "dependencies": [],
            "name": "VOIDCore",
            "productName": "VOIDCore",
            "productReference": core_product,
            "productType": "com.apple.product-type.framework",
        },
        "VOIDCore",
    )

    # VOID app
    app_sources = phase("app-sources", "PBXSourcesBuildPhase", build_files(app_files, "app"), comment="Sources")
    app_frameworks = phase(
        "app-frameworks",
        "PBXFrameworksBuildPhase",
        [framework_build_file("app", "core", "VOIDCore.framework in Frameworks")],
        comment="Frameworks",
    )
    app_resources = phase(
        "app-resources",
        "PBXResourcesBuildPhase",
        [project.add("buildfile:app:assets", {"isa": "PBXBuildFile", "fileRef": file_refs["assets"]}, "Assets.xcassets")],
        comment="Resources",
    )
    app_filters_script = script_phase(
        "app-filters",
        "Bundle filter data",
        'set -euo pipefail\n'
        'DEST="${TARGET_BUILD_DIR}/${UNLOCALIZED_RESOURCES_FOLDER_PATH}"\n'
        'mkdir -p "$DEST"\n'
        'for f in void-content-blocker.json void-dnr.json void-filters-manifest.json; do\n'
        '  if [ ! -f "${SRCROOT}/Filters/compiled/$f" ]; then\n'
        '    echo "error: missing Filters/compiled/$f (run npm run build:lists)" >&2\n'
        '    exit 1\n'
        '  fi\n'
        '  cp "${SRCROOT}/Filters/compiled/$f" "$DEST/$f"\n'
        'done\n'
        'echo "Bundled VOID filter data into $DEST"\n',
    )
    app_embed_frameworks = phase(
        "app-embed-frameworks",
        "PBXCopyFilesBuildPhase",
        [framework_build_file("app-embed", "core", "VOIDCore.framework in Embed Frameworks", ["CodeSignOnCopy", "RemoveHeadersOnCopy"])],
        {"dstPath": "", "dstSubfolderSpec": 10, "name": "Embed Frameworks"},
        comment="Embed Frameworks",
    )
    app_embed_extensions = phase(
        "app-embed-extensions",
        "PBXCopyFilesBuildPhase",
        [framework_build_file("app-ext", "extension", "VOIDExtension.appex in Embed App Extensions", ["RemoveHeadersOnCopy"])],
        {"dstPath": "", "dstSubfolderSpec": 13, "name": "Embed App Extensions"},
        comment="Embed App Extensions",
    )

    core_dependency_for_app = project.add(
        "dependency:app-core",
        {
            "isa": "PBXTargetDependency",
            "target": core_target,
            "targetProxy": project.add(
                "proxy:app-core",
                {
                    "isa": "PBXContainerItemProxy",
                    "containerPortal": None,
                    "proxyType": 1,
                    "remoteGlobalIDString": core_target,
                    "remoteInfo": "VOIDCore",
                },
                "PBXContainerItemProxy",
            ),
        },
        "PBXTargetDependency",
    )
    extension_dependency_for_app = project.add(
        "dependency:app-extension",
        {
            "isa": "PBXTargetDependency",
            "target": None,
            "targetProxy": project.add(
                "proxy:app-extension",
                {
                    "isa": "PBXContainerItemProxy",
                    "containerPortal": None,
                    "proxyType": 1,
                    "remoteGlobalIDString": None,
                    "remoteInfo": "VOIDExtension",
                },
                "PBXContainerItemProxy",
            ),
        },
        "PBXTargetDependency",
    )

    app_target = project.add(
        "target:app",
        {
            "isa": "PBXNativeTarget",
            "buildConfigurationList": None,
            "buildPhases": [
                app_sources,
                app_frameworks,
                app_resources,
                app_filters_script,
                app_embed_frameworks,
                app_embed_extensions,
            ],
            "buildRules": [],
            "dependencies": [core_dependency_for_app, extension_dependency_for_app],
            "name": "VOID",
            "productName": "VOID",
            "productReference": app_product,
            "productType": "com.apple.product-type.application",
        },
        "VOID",
    )

    # VOIDExtension
    extension_sources = phase(
        "extension-sources", "PBXSourcesBuildPhase", build_files(extension_files, "extension"), comment="Sources"
    )
    extension_frameworks = phase(
        "extension-frameworks",
        "PBXFrameworksBuildPhase",
        [framework_build_file("extension", "core", "VOIDCore.framework in Frameworks")],
        comment="Frameworks",
    )
    extension_resources = phase("extension-resources", "PBXResourcesBuildPhase", [], comment="Resources")
    extension_script = script_phase(
        "extension-web-resources",
        "Bundle web extension resources",
        'set -euo pipefail\n'
        'SRC="${SRCROOT}/SafariExtension/Resources"\n'
        'DEST="${TARGET_BUILD_DIR}/${UNLOCALIZED_RESOURCES_FOLDER_PATH}"\n'
        'mkdir -p "$DEST"\n'
        'rsync -a "${SRC}/" "$DEST/"\n'
        'test -f "$DEST/manifest.json" || { echo "error: manifest.json missing from appex" >&2; exit 1; }\n'
        'test -f "$DEST/rules/void-dnr.json" || { echo "error: DNR ruleset missing from appex" >&2; exit 1; }\n'
        'echo "Bundled web extension resources into $DEST"\n',
    )
    extension_embed = phase(
        "extension-embed-frameworks",
        "PBXCopyFilesBuildPhase",
        [framework_build_file("extension-embed", "core", "VOIDCore.framework in Embed Frameworks", ["CodeSignOnCopy", "RemoveHeadersOnCopy"])],
        {"dstPath": "", "dstSubfolderSpec": 10, "name": "Embed Frameworks"},
        comment="Embed Frameworks",
    )
    extension_dependency = project.add(
        "dependency:extension-core",
        {
            "isa": "PBXTargetDependency",
            "target": core_target,
            "targetProxy": project.add(
                "proxy:extension-core",
                {
                    "isa": "PBXContainerItemProxy",
                    "containerPortal": None,
                    "proxyType": 1,
                    "remoteGlobalIDString": core_target,
                    "remoteInfo": "VOIDCore",
                },
                "PBXContainerItemProxy",
            ),
        },
        "PBXTargetDependency",
    )
    extension_target = project.add(
        "target:extension",
        {
            "isa": "PBXNativeTarget",
            "buildConfigurationList": None,
            "buildPhases": [
                extension_sources,
                extension_frameworks,
                extension_resources,
                extension_script,
                extension_embed,
            ],
            "buildRules": [],
            "dependencies": [extension_dependency],
            "name": "VOIDExtension",
            "productName": "VOIDExtension",
            "productReference": extension_product,
            "productType": "com.apple.product-type.app-extension",
        },
        "VOIDExtension",
    )

    # VOIDCoreTests
    tests_sources = phase("tests-sources", "PBXSourcesBuildPhase", build_files(test_files, "tests"), comment="Sources")
    tests_frameworks = phase(
        "tests-frameworks",
        "PBXFrameworksBuildPhase",
        [framework_build_file("tests", "core", "VOIDCore.framework in Frameworks")],
        comment="Frameworks",
    )
    tests_resources = phase("tests-resources", "PBXResourcesBuildPhase", [], comment="Resources")
    tests_dependency_core = project.add(
        "dependency:tests-core",
        {
            "isa": "PBXTargetDependency",
            "target": core_target,
            "targetProxy": project.add(
                "proxy:tests-core",
                {
                    "isa": "PBXContainerItemProxy",
                    "containerPortal": None,
                    "proxyType": 1,
                    "remoteGlobalIDString": core_target,
                    "remoteInfo": "VOIDCore",
                },
                "PBXContainerItemProxy",
            ),
        },
        "PBXTargetDependency",
    )
    tests_target = project.add(
        "target:tests",
        {
            "isa": "PBXNativeTarget",
            "buildConfigurationList": None,
            "buildPhases": [tests_sources, tests_frameworks, tests_resources],
            "buildRules": [],
            "dependencies": [tests_dependency_core],
            "name": "VOIDCoreTests",
            "productName": "VOIDCoreTests",
            "productReference": tests_product,
            "productType": "com.apple.product-type.bundle.unit-test",
        },
        "VOIDCoreTests",
    )

    # --- Build configurations -----------------------------------------
    project_settings = {
        "ALWAYS_SEARCH_USER_PATHS": "NO",
        "CLANG_ENABLE_MODULES": "YES",
        "CLANG_ENABLE_OBJC_ARC": "YES",
        "CODE_SIGN_IDENTITY": "-",
        "CODE_SIGN_STYLE": "Manual",
        "COPY_PHASE_STRIP": "NO",
        "DEAD_CODE_STRIPPING": "YES",
        "ENABLE_STRICT_OBJC_MSGSEND": "YES",
        "GCC_C_LANGUAGE_STANDARD": "gnu17",
        "MACOSX_DEPLOYMENT_TARGET": "14.0",
        "SDKROOT": "macosx",
        "SWIFT_VERSION": "5.0",
        "DEVELOPMENT_TEAM": "",
    }

    def configuration(key: str, name: str, settings: dict) -> str:
        return project.add(
            f"config:{key}:{name}",
            {"isa": "XCBuildConfiguration", "buildSettings": settings, "name": name},
            name,
        )

    def configuration_list(key: str, debug: str, release: str) -> str:
        return project.add(
            f"configlist:{key}",
            {
                "isa": "XCConfigurationList",
                "buildConfigurations": [debug, release],
                "defaultConfigurationIsVisible": 0,
                "defaultConfigurationName": "Release",
            },
            "Build configuration list",
        )

    debug_project = {**project_settings}
    debug_project.update(
        {
            "DEBUG_INFORMATION_FORMAT": "dwarf",
            "ENABLE_TESTABILITY": "YES",
            "GCC_OPTIMIZATION_LEVEL": "0",
            "ONLY_ACTIVE_ARCH": "YES",
            "SWIFT_ACTIVE_COMPILATION_CONDITIONS": "DEBUG",
            "SWIFT_OPTIMIZATION_LEVEL": "-Onone",
        }
    )
    release_project = {**project_settings}
    release_project.update(
        {
            "DEBUG_INFORMATION_FORMAT": "dwarf-with-dsym",
            "ENABLE_NS_ASSERTIONS": "NO",
            "SWIFT_COMPILATION_MODE": "wholemodule",
            "SWIFT_OPTIMIZATION_LEVEL": "-O",
        }
    )
    project_config_list = configuration_list(
        "project",
        configuration("project", "Debug", debug_project),
        configuration("project", "Release", release_project),
    )

    core_common = {
        "BUILD_LIBRARY_FOR_DISTRIBUTION": "NO",
        "CURRENT_PROJECT_VERSION": "1",
        "DEFINES_MODULE": "YES",
        "DYLIB_COMPATIBILITY_VERSION": "1",
        "DYLIB_CURRENT_VERSION": "1",
        "DYLIB_INSTALL_NAME_BASE": "@rpath",
        "GENERATE_INFOPLIST_FILE": "YES",
        "INSTALL_PATH": "$(LOCAL_LIBRARY_DIR)/Frameworks",
        "LD_RUNPATH_SEARCH_PATHS": ["$(inherited)", "@executable_path/../Frameworks", "@loader_path/Frameworks"],
        "MARKETING_VERSION": "1.0.0",
        "PRODUCT_BUNDLE_IDENTIFIER": f"{BUNDLE_PREFIX}.Core",
        "PRODUCT_NAME": "$(TARGET_NAME)",
        "SKIP_INSTALL": "YES",
        "SWIFT_EMIT_LOC_STRINGS": "NO",
        "VERSIONING_SYSTEM": "apple-generic",
    }
    core_config_list = configuration_list(
        "core", configuration("core", "Debug", core_common), configuration("core", "Release", core_common)
    )

    app_common = {
        "ASSETCATALOG_COMPILER_APPICON_NAME": "AppIcon",
        "CODE_SIGN_ENTITLEMENTS": "macOS/Entitlements/VOID.entitlements",
        "COMBINE_HIDPI_IMAGES": "YES",
        "CURRENT_PROJECT_VERSION": "1",
        "ENABLE_HARDENED_RUNTIME": "YES",
        "GENERATE_INFOPLIST_FILE": "NO",
        "INFOPLIST_FILE": "macOS/Info.plist",
        "LD_RUNPATH_SEARCH_PATHS": ["$(inherited)", "@executable_path/../Frameworks"],
        "MARKETING_VERSION": "1.0.0",
        "PRODUCT_BUNDLE_IDENTIFIER": BUNDLE_PREFIX,
        "PRODUCT_NAME": "$(TARGET_NAME)",
        "SWIFT_EMIT_LOC_STRINGS": "YES",
    }
    app_config_list = configuration_list(
        "app", configuration("app", "Debug", app_common), configuration("app", "Release", app_common)
    )

    extension_common = {
        "APPLICATION_EXTENSION_API_ONLY": "YES",
        "CODE_SIGN_ENTITLEMENTS": "SafariExtension/Entitlements/VOIDExtension.entitlements",
        "CURRENT_PROJECT_VERSION": "1",
        "GENERATE_INFOPLIST_FILE": "NO",
        "INFOPLIST_FILE": "SafariExtension/Info.plist",
        "LD_RUNPATH_SEARCH_PATHS": [
            "$(inherited)",
            "@executable_path/../../../../Frameworks",
            "@executable_path/../Frameworks",
        ],
        "MARKETING_VERSION": "1.0.0",
        "PRODUCT_BUNDLE_IDENTIFIER": f"{BUNDLE_PREFIX}.Extension",
        "PRODUCT_NAME": "$(TARGET_NAME)",
        "SKIP_INSTALL": "YES",
        "SWIFT_EMIT_LOC_STRINGS": "NO",
    }
    extension_config_list = configuration_list(
        "extension",
        configuration("extension", "Debug", extension_common),
        configuration("extension", "Release", extension_common),
    )

    tests_common = {
        "CURRENT_PROJECT_VERSION": "1",
        "GENERATE_INFOPLIST_FILE": "YES",
        "MARKETING_VERSION": "1.0.0",
        "PRODUCT_BUNDLE_IDENTIFIER": f"{BUNDLE_PREFIX}.CoreTests",
        "PRODUCT_NAME": "$(TARGET_NAME)",
        "LD_RUNPATH_SEARCH_PATHS": ["$(inherited)", "@loader_path/../Frameworks", "@executable_path/../Frameworks"],
        "SWIFT_EMIT_LOC_STRINGS": "NO",
    }
    tests_config_list = configuration_list(
        "tests", configuration("tests", "Debug", tests_common), configuration("tests", "Release", tests_common)
    )

    for target, config_list in (
        (core_target, core_config_list),
        (app_target, app_config_list),
        (extension_target, extension_config_list),
        (tests_target, tests_config_list),
    ):
        project.objects[target]["buildConfigurationList"] = config_list

    # --- Project object ------------------------------------------------
    project_object = project.add(
        "project",
        {
            "isa": "PBXProject",
            "attributes": {
                "BuildIndependentTargetsInParallel": 1,
                "LastSwiftUpdateCheck": 1500,
                "LastUpgradeCheck": 1500,
                "TargetAttributes": {
                    core_target: {"CreatedOnToolsVersion": "15.0"},
                    app_target: {"CreatedOnToolsVersion": "15.0"},
                    extension_target: {"CreatedOnToolsVersion": "15.0"},
                    tests_target: {"CreatedOnToolsVersion": "15.0"},
                },
            },
            "buildConfigurationList": project_config_list,
            "compatibilityVersion": "Xcode 14.0",
            "developmentRegion": "en",
            "hasScannedForEncodings": 0,
            "knownRegions": ["en", "Base"],
            "mainGroup": main_group,
            "productRefGroup": products_group,
            "projectDirPath": "",
            "projectRoot": "",
            "targets": [core_target, app_target, extension_target, tests_target],
        },
        "Project object",
    )

    # Backfill the project reference in the container item proxies.
    for identifier, obj in project.objects.items():
        if obj.get("isa") == "PBXContainerItemProxy":
            obj["containerPortal"] = project_object

    # Group children were accumulated in a dict keyed by identifier.
    for identifier, children in groups.items():
        project.objects[identifier]["children"] = children

    # The extension dependency needs its target now that it exists.
    dependency = project.objects[extension_dependency_for_app]
    dependency["target"] = extension_target
    proxy = project.objects[dependency["targetProxy"]]
    proxy["remoteGlobalIDString"] = extension_target

    project_file = os.path.join(ROOT, f"{PROJECT_NAME}.xcodeproj", "project.pbxproj")
    os.makedirs(os.path.dirname(project_file), exist_ok=True)
    text = project.render(project_object)
    with open(project_file, "w", encoding="utf-8") as handle:
        handle.write(text)

    write_scheme(core_target, app_target, extension_target, tests_target, app_product, tests_product)
    print(f"Wrote {os.path.relpath(project_file, ROOT)} ({len(project.objects)} objects)")
    return 0


def write_scheme(core_target: str, app_target: str, extension_target: str, tests_target: str, app_product: str, tests_product: str) -> None:
    scheme = f"""<?xml version="1.0" encoding="UTF-8"?>
<Scheme LastUpgradeVersion = "1500" version = "1.7">
   <BuildAction parallelizeBuildables = "YES" buildImplicitDependencies = "YES">
      <BuildActionEntries>
         <BuildActionEntry buildForTesting = "YES" buildForRunning = "YES" buildForProfiling = "YES" buildForArchiving = "YES" buildForAnalyzing = "YES">
            <BuildableReference BuildableIdentifier = "primary" BlueprintIdentifier = "{app_target}" BuildableName = "VOID.app" BlueprintName = "VOID" ReferencedContainer = "container:VOID.xcodeproj"/>
         </BuildActionEntry>
         <BuildActionEntry buildForTesting = "YES" buildForRunning = "NO" buildForProfiling = "NO" buildForArchiving = "NO" buildForAnalyzing = "YES">
            <BuildableReference BuildableIdentifier = "primary" BlueprintIdentifier = "{core_target}" BuildableName = "VOIDCore.framework" BlueprintName = "VOIDCore" ReferencedContainer = "container:VOID.xcodeproj"/>
         </BuildActionEntry>
         <BuildActionEntry buildForTesting = "YES" buildForRunning = "NO" buildForProfiling = "NO" buildForArchiving = "NO" buildForAnalyzing = "YES">
            <BuildableReference BuildableIdentifier = "primary" BlueprintIdentifier = "{extension_target}" BuildableName = "VOIDExtension.appex" BlueprintName = "VOIDExtension" ReferencedContainer = "container:VOID.xcodeproj"/>
         </BuildActionEntry>
      </BuildActionEntries>
   </BuildAction>
   <TestAction buildConfiguration = "Debug" selectedDebuggerIdentifier = "Xcode.DebuggerFoundation.Debugger.LLDB" selectedLauncherIdentifier = "Xcode.DebuggerFoundation.Launcher.LLDB" shouldUseLaunchSchemeArgsEnv = "YES">
      <Testables>
         <TestableReference skipped = "NO">
            <BuildableReference BuildableIdentifier = "primary" BlueprintIdentifier = "{tests_target}" BuildableName = "VOIDCoreTests.xctest" BlueprintName = "VOIDCoreTests" ReferencedContainer = "container:VOID.xcodeproj"/>
         </TestableReference>
      </Testables>
   </TestAction>
   <LaunchAction buildConfiguration = "Debug" selectedDebuggerIdentifier = "Xcode.DebuggerFoundation.Debugger.LLDB" selectedLauncherIdentifier = "Xcode.DebuggerFoundation.Launcher.LLDB" launchStyle = "0" useCustomWorkingDirectory = "NO" ignoresPersistentStateOnLaunch = "NO" debugDocumentVersioning = "YES" debugServiceExtension = "internal" allowLocationSimulation = "YES">
      <BuildableProductRunnable runnableDebuggingMode = "0">
         <BuildableReference BuildableIdentifier = "primary" BlueprintIdentifier = "{app_target}" BuildableName = "VOID.app" BlueprintName = "VOID" ReferencedContainer = "container:VOID.xcodeproj"/>
      </BuildableProductRunnable>
   </LaunchAction>
   <ProfileAction buildConfiguration = "Release" shouldUseLaunchSchemeArgsEnv = "YES" savedToolIdentifier = "" useCustomWorkingDirectory = "NO" debugDocumentVersioning = "YES">
      <BuildableProductRunnable runnableDebuggingMode = "0">
         <BuildableReference BuildableIdentifier = "primary" BlueprintIdentifier = "{app_target}" BuildableName = "VOID.app" BlueprintName = "VOID" ReferencedContainer = "container:VOID.xcodeproj"/>
      </BuildableProductRunnable>
   </ProfileAction>
   <AnalyzeAction buildConfiguration = "Debug"/>
   <ArchiveAction buildConfiguration = "Release" revealArchiveInOrganizer = "YES"/>
</Scheme>
"""
    scheme_dir = os.path.join(ROOT, f"{PROJECT_NAME}.xcodeproj", "xcshareddata", "xcschemes")
    os.makedirs(scheme_dir, exist_ok=True)
    with open(os.path.join(scheme_dir, f"{PROJECT_NAME}.xcscheme"), "w", encoding="utf-8") as handle:
        handle.write(scheme)


if __name__ == "__main__":
    sys.exit(main())
