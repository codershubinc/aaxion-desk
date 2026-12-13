#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

RUN_CLEAN=false
SKIP_TESTS=false
BUILD_DIST=false
BUILD_APPIMAGE=false
BUILD_DEB=false
BUILD_UBERJAR=false
BUILD_INSTALLER=false
RUN_APP=false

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
  --uberjar     Build runnable fat JAR (:desktopApp:packageUberJarForCurrentOS)
  --installer   Build native OS packages supported on this host
  --run         Launch the desktop app after build (:desktopApp:run)
  -h, --help    Show this help message

Examples:
  ./build.sh                    # Run tests + build
  ./build.sh --clean --dist     # Clean test, build, and create native app image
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

if $BUILD_UBERJAR; then
    TASKS+=(:desktopApp:packageUberJarForCurrentOS)
fi

if $BUILD_INSTALLER; then
    if [[ "$(uname -s)" == "Linux" ]] && ! command -v dpkg-deb >/dev/null 2>&1; then
        echo "==> Note: 'dpkg-deb' not found on Linux; skipping .deb and building native app image instead."
    fi
    TASKS+=(:desktopApp:packageDistributionForCurrentOS)
fi

if $RUN_CLEAN; then
    echo "==> Cleaning previous build outputs..."
    ./gradlew clean --no-configuration-cache --console=plain
fi

echo "==> Running: ./gradlew ${TASKS[*]} --no-configuration-cache --no-parallel --console=plain"
./gradlew "${TASKS[@]}" --no-configuration-cache --no-parallel --console=plain

echo ""
echo "==> Build outputs:"
echo "    :core JAR        -> core/build/libs/"
echo "    :desktopApp JAR  -> desktopApp/build/libs/"
if $BUILD_DIST || $BUILD_APPIMAGE || $BUILD_INSTALLER; then
    echo "    App executable   -> desktopApp/build/compose/binaries/main/app/AaxionDesk/bin/AaxionDesk"
fi
if $BUILD_UBERJAR; then
    echo "    UberJAR          -> desktopApp/build/compose/jars/"
fi
if $BUILD_DEB || ($BUILD_INSTALLER && command -v dpkg-deb >/dev/null 2>&1); then
    echo "    Deb package      -> desktopApp/build/compose/binaries/main/deb/"
fi

if $RUN_APP; then
    echo ""
    echo "==> Launching AaxionDesk..."
    ./gradlew :desktopApp:run --no-configuration-cache --console=plain
fi
