#!/bin/sh
# Manual, offline native checks. No app build hook, downloads or package installation.
set -eu
cd "$(dirname "$0")/.."
task_output="$PWD/.build/native-ai-checks"
mkdir -p "$task_output"
compile_checked() {
    python3 scripts/check_build_hooks.py
    xcrun swiftc "$@"
}
python3 - "$task_output/action-schema.json" <<'PY'
import sys
from pathlib import Path
source = Path('shared/src/commonMain/kotlin/com/example/tafakkurai/ai/domain/OnDeviceActionSchema.kt').read_text()
Path(sys.argv[1]).write_text(source.split('"""', 2)[1])
PY
compile_checked iosApp/iosApp/LocalGGUFModelPackage.swift iosApp/iosApp/NativeActionSchema.swift \
    iosApp/Tests/LocalModelPackageChecks.swift -o "$task_output/package-checks"
"$task_output/package-checks" "$task_output/action-schema.json"
compile_checked -emit-module -emit-library -module-name Shared iosApp/Tests/Support/SharedTestPorts.swift \
    -o "$task_output/libShared.dylib"
compile_checked -I "$task_output" -L "$task_output" -lShared -Xlinker -rpath -Xlinker "$task_output" \
    iosApp/iosApp/AppleLanguageModelRouter.swift iosApp/Tests/Support/PlatformTestFactories.swift \
    iosApp/Tests/ProviderRouterChecks.swift -o "$task_output/router-checks"
"$task_output/router-checks"
