#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

RUN_CLEAN=false
SKIP_TESTS=false
BUILD_DIST=false
BUILD_APPIMAGE=false
BUILD_DEB=false
BUILD_EXE=false
BUILD_MSI=false
BUILD_WINDOWS=false
BUILD_UBERJAR=false
BUILD_INSTALLER=false
RUN_APP=false
GRADLE_PROPS=()

HOST_OS="$(uname -s)"
IS_WINDOWS_HOST=false
case "$HOST_OS" in
    MINGW*|MSYS*|CYGWIN*|Windows_NT) IS_WINDOWS_HOST=true ;;
esac

usage() {
    cat <<'EOF'
Usage: ./build.sh [OPTIONS]

Build and verify AaxionDesk (:core and :desktopApp).

Options:
  --clean       Run Gradle clean before building
  --skip-tests  Skip unit tests and run assemble only
  --dist        Create native desktop app image (:desktopApp:createDistributable)
  --appimage    Build Linux AppImage/app bundle (:desktopApp:packageAppImage)
  --deb         Build Debian package (:desktopApp:packageDeb, requires dpkg-deb)
  --exe         Build Windows .exe installer (:desktopApp:packageExe, requires Windows host + WiX)
  --msi         Build Windows .msi installer (:desktopApp:packageMsi, requires Windows host + WiX)
  --windows     On Windows: build .exe and .msi installers; on Linux/macOS: build Windows x64 runnable UberJAR
  --uberjar     Build runnable fat JAR for the current host OS
  --installer   Build native OS packages supported on this host
  --run         Launch the desktop app after build (:desktopApp:run)
  -h, --help    Show this help message

Examples:
  ./build.sh                    # Run tests + build
  ./build.sh --clean --dist     # Clean test, build, and create native app image
  ./build.sh --exe              # Build Windows .exe installer (on Windows)
  ./build.sh --windows          # Build Windows .exe/.msi (on Windows) or Windows x64 UberJAR (on Linux/macOS)
  ./build.sh --installer        # Build supported OS bundles (skips .deb if dpkg-deb missing)
  ./build.sh --run              # Build, test, and launch AaxionDesk
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --clean)
            RUN_CLEAN=true
            shift
            ;;
        --skip-tests)
            SKIP_TESTS=true
            shift
            ;;
        --dist|--package)
            BUILD_DIST=true
            shift
            ;;
        --appimage)
            BUILD_APPIMAGE=true
            shift
            ;;
        --deb)
            BUILD_DEB=true
            shift
            ;;
        --exe)
            BUILD_EXE=true
            shift
            ;;
        --msi)
            BUILD_MSI=true
            shift
            ;;
        --windows)
            BUILD_WINDOWS=true
            shift
            ;;
        --uberjar)
            BUILD_UBERJAR=true
            shift
            ;;
        --installer)
            BUILD_INSTALLER=true
            shift
            ;;
        --run)
            RUN_APP=true
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            echo "Unknown option: $1" >&2
            usage >&2
            exit 1
            ;;
    esac
done

TASKS=()
if $SKIP_TESTS; then
    TASKS+=(assemble)
else
    TASKS+=(test build)
fi

if $BUILD_DIST; then
    TASKS+=(:desktopApp:createDistributable)
fi

if $BUILD_APPIMAGE; then
    TASKS+=(:desktopApp:packageAppImage)
fi

if $BUILD_DEB; then
    if ! command -v dpkg-deb >/dev/null 2>&1; then
        echo "Error: --deb requires 'dpkg-deb' (not available on this system). Use --dist or --appimage instead." >&2
        exit 1
    fi
    TASKS+=(:desktopApp:packageDeb)
fi

if $BUILD_EXE; then
    if ! $IS_WINDOWS_HOST; then
        echo "Error: --exe requires a Windows host (with WiX Toolset). Use --windows to build a cross-OS Windows x64 UberJAR from $HOST_OS, or run .github/workflows/windows-build.yml." >&2
        exit 1
    fi
    TASKS+=(:desktopApp:packageExe)
fi

if $BUILD_MSI; then
    if ! $IS_WINDOWS_HOST; then
        echo "Error: --msi requires a Windows host (with WiX Toolset). Use --windows to build a cross-OS Windows x64 UberJAR from $HOST_OS, or run .github/workflows/windows-build.yml." >&2
        exit 1
    fi
    TASKS+=(:desktopApp:packageMsi)
fi

if $BUILD_WINDOWS; then
    if $IS_WINDOWS_HOST; then
        TASKS+=(:desktopApp:packageExe :desktopApp:packageMsi)
    else
        echo "==> Note: Native .exe/.msi packaging requires a Windows host (use .github/workflows/windows-build.yml on GitHub Actions); bundling Windows x64 runnable UberJAR (-PtargetOs=windows) instead."
        GRADLE_PROPS+=(-PtargetOs=windows)
        BUILD_UBERJAR=true
    fi
fi

if $BUILD_UBERJAR; then
    TASKS+=(:desktopApp:packageUberJarForCurrentOS)
fi

if $BUILD_INSTALLER; then
    if [[ "$HOST_OS" == "Linux" ]] && ! command -v dpkg-deb >/dev/null 2>&1; then
        echo "==> Note: 'dpkg-deb' not found on Linux; skipping .deb and building native app image instead."
    fi
    TASKS+=(:desktopApp:packageDistributionForCurrentOS)
fi

if $RUN_CLEAN; then
    echo "==> Cleaning previous build outputs..."
    ./gradlew clean --no-configuration-cache --console=plain
fi

echo "==> Running: ./gradlew ${TASKS[*]} ${GRADLE_PROPS[*]:-} --no-configuration-cache --no-parallel --console=plain"
./gradlew "${TASKS[@]}" ${GRADLE_PROPS[@]+"${GRADLE_PROPS[@]}"} --no-configuration-cache --no-parallel --console=plain

if $BUILD_WINDOWS && ! $IS_WINDOWS_HOST; then
    for jar in desktopApp/build/compose/jars/AaxionDesk-*.jar; do
        [ -f "$jar" ] || continue
        case "$jar" in
            *windows-x64*) ;;
            *)
                win_jar="${jar/-linux-x64-/-windows-x64-}"
                win_jar="${win_jar/-macos-x64-/-windows-x64-}"
                win_jar="${win_jar/-macos-arm64-/-windows-x64-}"
                if [ "$win_jar" != "$jar" ]; then
                    mv -f "$jar" "$win_jar"
                fi
                ;;
        esac
    done
fi

echo ""
echo "==> Build outputs:"
echo "    :core JAR        -> core/build/libs/"
echo "    :desktopApp JAR  -> desktopApp/build/libs/"
if $BUILD_DIST || $BUILD_APPIMAGE || $BUILD_INSTALLER; then
    echo "    App executable   -> desktopApp/build/compose/binaries/main/app/AaxionDesk/bin/AaxionDesk"
fi
if $BUILD_EXE || ($BUILD_WINDOWS && $IS_WINDOWS_HOST); then
    echo "    Windows EXE      -> desktopApp/build/compose/binaries/main/exe/"
fi
if $BUILD_MSI || ($BUILD_WINDOWS && $IS_WINDOWS_HOST); then
    echo "    Windows MSI      -> desktopApp/build/compose/binaries/main/msi/"
fi
if $BUILD_UBERJAR; then
    if $BUILD_WINDOWS && ! $IS_WINDOWS_HOST; then
        echo "    Windows UberJAR  -> desktopApp/build/compose/jars/ (targetOs=windows; run on Windows with Java 21 + VLC)"
    else
        echo "    UberJAR          -> desktopApp/build/compose/jars/"
    fi
fi
if $BUILD_DEB || ($BUILD_INSTALLER && command -v dpkg-deb >/dev/null 2>&1); then
    echo "    Deb package      -> desktopApp/build/compose/binaries/main/deb/"
fi

if $RUN_APP; then
    echo ""
    echo "==> Launching AaxionDesk..."
    ./gradlew :desktopApp:run --no-configuration-cache --console=plain
fi
