#!/usr/bin/env bash
# Builds the MugenX Flatpak and the single-file bundle build/flatpak/MugenX-linux-x64.flatpak.
#   packaging/flatpak/build.sh            release build with Gradle, then the Flatpak
#   SKIP_GRADLE=1 packaging/flatpak/build.sh   reuse the existing MugenX-linux-x64.tar.gz
#   INSTALL=1 packaging/flatpak/build.sh       also install it for the current user
# Needs flatpak and flatpak-builder (or the org.flatpak.Builder app) with the flathub remote;
# the GNOME SDK is installed on the first run. DESKTOP_JAVA_HOME is passed to Gradle as
# -PdesktopJavaHome (a full JDK with jmods, as for the other packages).
set -euo pipefail

ROOT=$(cd "$(dirname "$0")/../.." && pwd)
cd "$ROOT"
APP_ID=com.rix.mugenx
OUT=build/flatpak
RELEASE=desktopApp/build/compose/binaries/main-release
TARBALL=$RELEASE/tar/MugenX-linux-x64.tar.gz

if [ "${SKIP_GRADLE:-0}" != 1 ]; then
  ./gradlew :desktopApp:createReleaseDistributable ${DESKTOP_JAVA_HOME:+-PdesktopJavaHome="$DESKTOP_JAVA_HOME"} --console=plain
  mkdir -p "$RELEASE/tar"
  tar -czf "$TARBALL" -C "$RELEASE/app" MugenX
fi
[ -f "$TARBALL" ] || { echo "Missing $TARBALL: run without SKIP_GRADLE=1" >&2; exit 1; }

if command -v flatpak-builder >/dev/null 2>&1; then
  builder=(flatpak-builder)
else
  builder=(flatpak run --env=FLATPAK_USER_DIR="${FLATPAK_USER_DIR:-$HOME/.local/share/flatpak}" --command=flatpak-builder org.flatpak.Builder)
fi

MANIFEST=packaging/flatpak/$APP_ID.yml
RUNTIME_VERSION=$(sed -n "s/^runtime-version: *'\{0,1\}\([^']*\)'\{0,1\}$/\1/p" "$MANIFEST")
for ref in org.gnome.Sdk//"$RUNTIME_VERSION" org.gnome.Platform//"$RUNTIME_VERSION"; do
  flatpak info --user "$ref" >/dev/null 2>&1 || flatpak info --system "$ref" >/dev/null 2>&1 \
    || flatpak install --user -y --noninteractive flathub "$ref"
done

mkdir -p "$OUT"
"${builder[@]}" --user --force-clean --ccache \
  --state-dir="$OUT/state" --repo="$OUT/repo" \
  "$OUT/app" "$MANIFEST"

flatpak build-bundle --runtime-repo=https://dl.flathub.org/repo/flathub.flatpakrepo \
  "$OUT/repo" "$OUT/MugenX-linux-x64.flatpak" $APP_ID
echo "Bundle: $ROOT/$OUT/MugenX-linux-x64.flatpak"

if [ "${INSTALL:-0}" = 1 ]; then
  flatpak install --user -y --reinstall --bundle "$OUT/MugenX-linux-x64.flatpak"
fi
