#!/usr/bin/env python3
"""Source-only prebuild gate; never evaluate project scripts or payload settings."""

import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
GRADLE_HASHES = {
    "build.gradle.kts": "f868bd5fa5ae351250d6d3b25a16c579cb08d3132c6f3a1938cdab9c50e0fc58",
    "settings.gradle.kts": "a42381098c2bf05ee05dd21b27f09686a26f24f9ae51c2e9b5216826c13d5e62",
    # Reviewed host-test JUnit dependency; no executable hook was added.
    "shared/build.gradle.kts": "15ee49efd1fc2e8282717c5ad423f620da6410588fe28dd32c64c6f30cb50a3d",
    "androidApp/build.gradle.kts": "b1a9f0205843912dd9fee35ba8ff1cb67f4b35e1020fc7ca9d709fe47eaf3e89",
}
KOTLIN_PHASE = '''if [ "YES" = "$OVERRIDE_KOTLIN_BUILD_IDE_SUPPORTED" ]; then
  echo "Skipping Gradle build task invocation due to OVERRIDE_KOTLIN_BUILD_IDE_SUPPORTED environment variable set to \\"YES\\""
  exit 0
fi
cd "$SRCROOT/.."
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :shared:embedAndSignAppleFrameworkForXcode
'''


def check_project(project, allow_kotlin_phase=True):
    objects = project["objects"]
    phases = [(key, obj) for key, obj in objects.items()
              if obj.get("isa") == "PBXShellScriptBuildPhase"]
    if allow_kotlin_phase:
        if len(phases) != 1:
            raise ValueError("Xcode must contain exactly one documented Kotlin shell phase")
        key, phase = phases[0]
        if key != "DAE2EF9C2708FB07121A2F49" or phase.get("name") != "Compile Kotlin Framework":
            raise ValueError("Unapproved Xcode shell phase")
        if phase.get("shellPath") != "/bin/sh" or phase.get("shellScript") != KOTLIN_PHASE:
            raise ValueError("Kotlin phase body changed; manual source review is required")
    elif phases:
        raise ValueError("Secondary Xcode projects must not contain executable shell phases")
    if any(obj.get("isa") == "PBXBuildRule" for obj in objects.values()):
        raise ValueError("Unapproved Xcode custom build rule")
    for obj in objects.values():
        for setting, value in obj.get("buildSettings", {}).items():
            if setting == "A870EE4" or re.search(r"curl|wget|\bsh -c\b|base64|\bxxd\b", str(value)):
                raise ValueError("Executable/encoded Xcode build setting found")


def source_files(root=ROOT):
    """Walk repository sources without traversing generated output or following symlinks."""
    for directory, directories, files in os.walk(root):
        directories[:] = sorted(name for name in directories if name not in
                                (".git", ".gradle", ".build", "build", "node_modules"))
        for name in sorted(files):
            yield Path(directory) / name


def main():
    for name, expected in GRADLE_HASHES.items():
        data = (ROOT / name).read_bytes()
        if hashlib.sha256(data).hexdigest() != expected:
            raise ValueError(f"{name} changed since source review; review before updating the allowlist")
    # Detect newly introduced build scripts, including imported Gradle scripts.
    files = list(source_files())
    actual = {str(path.relative_to(ROOT)) for path in files
              if path.name.endswith((".gradle", ".gradle.kts"))}
    if actual != set(GRADLE_HASHES):
        raise ValueError("Unexpected Gradle build script; source review required")
    main_project = ROOT / "iosApp/iosApp.xcodeproj/project.pbxproj"
    projects = [path for path in files if path.name == "project.pbxproj"]
    if main_project not in projects:
        raise ValueError("The documented Kotlin Xcode project is missing")
    for path in projects:
        result = subprocess.run(["plutil", "-convert", "json", "-o", "-", str(path)],
                                capture_output=True, text=True, check=True)
        try:
            check_project(json.loads(result.stdout), allow_kotlin_phase=path == main_project)
        except ValueError as failure:
            raise ValueError(f"{path.relative_to(ROOT)}: {failure}") from failure
    for scheme in (path for path in files if path.suffix == ".xcscheme"):
        if "ExecutionAction" in scheme.read_text():
            raise ValueError("Unapproved Xcode scheme execution action")
    print("PASS: reviewed Gradle sources, all Xcode projects and schemes, and exactly the documented Kotlin phase")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, OSError, subprocess.CalledProcessError) as failure:
        print(f"BLOCKED: {failure}", file=sys.stderr)
        sys.exit(1)
