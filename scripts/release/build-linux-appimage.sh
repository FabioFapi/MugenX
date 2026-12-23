#!/usr/bin/env bash
# Builds the Linux AppImage: build/release/mugenx-linux-x86_64.AppImage
#
#   scripts/release/build-linux-appimage.sh            Gradle release (ProGuard) + AppImage
#   SKIP_GRADLE=1 scripts/release/build-linux-appimage.sh   repack the last release folder
#
# The app folder is the ProGuard release distributable (createReleaseDistributable), the same one
# the tar.gz used: Compose's packageReleaseAppImage would rewrite it with the jars that ProGuard
# did not process. The Java runtime inside it comes from Temurin, not from the system JDK: the
# distribution's own JDK is linked against a recent glibc and would not
# start on older distributions. Like the other Linux packages, the AppImage uses the system's
# libmpv (libmpv2), or VLC.
# AppRun clears _JPACKAGE_LAUNCHER: when an older version restarts the app after an update, the
# launcher would inherit it and stop.
#
# Tools are downloaded once into ~/.cache/mugenx-release, pinned and checked by SHA-256.
set -euo pipefail

root=$(git -C "$(dirname "$0")" rev-parse --show-toplevel)
cache=${MUGENX_RELEASE_CACHE:-$HOME/.cache/mugenx-release}
out_dir="$root/build/release"
out="$out_dir/mugenx-linux-x86_64.AppImage"
app_src="$root/desktopApp/build/compose/binaries/main-release/app/MugenX"

jdk_version="21.0.13.1+2"
jdk_url="https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jdk_x64_linux_hotspot_21.0.13.1_2.tar.gz"
jdk_sha="bb8a93f9ae6e7a693b2b721e85dbeff26ae1a77447985a8d7afcdd9c7cf6222e"
tool_url="https://github.com/AppImage/appimagetool/releases/download/1.9.1/appimagetool-x86_64.AppImage"
tool_sha="ed4ce84f0d9caff66f50bcca6ff6f35aae54ce8135408b3fa33abfc3cb384eb0"
runtime_url="https://github.com/AppImage/type2-runtime/releases/download/20251108/runtime-x86_64"
runtime_sha="2fca8b443c92510f1483a883f60061ad09b46b978b2631c807cd873a47ec260d"

fetch() {
    local url=$1 file=$2 sha=$3
    if [ -f "$file" ] && echo "$sha  $file" | sha256sum -c --status; then return 0; fi
    mkdir -p "$(dirname "$file")"
    echo "Scarico $(basename "$file")"
    curl -fL --retry 3 -o "$file.part" "$url"
    if ! echo "$sha  $file.part" | sha256sum -c --status; then
        rm -f "$file.part"
        echo "SHA-256 errato per $url" >&2
        exit 1
    fi
    mv "$file.part" "$file"
}

[ "$(uname -m)" = x86_64 ] || { echo "Serve una macchina x86_64" >&2; exit 1; }

jdk_home="$cache/jdk-$jdk_version"
if [ "${SKIP_GRADLE:-0}" != 1 ] && [ ! -x "$jdk_home/bin/jlink" ]; then
    fetch "$jdk_url" "$cache/jdk-$jdk_version.tar.gz" "$jdk_sha"
    rm -rf "$jdk_home" "$jdk_home.tmp"
    mkdir -p "$jdk_home.tmp"
    tar -xzf "$cache/jdk-$jdk_version.tar.gz" -C "$jdk_home.tmp" --strip-components=1
    mv "$jdk_home.tmp" "$jdk_home"
fi
fetch "$tool_url" "$cache/appimagetool-1.9.1" "$tool_sha"
fetch "$runtime_url" "$cache/runtime-x86_64-20251108" "$runtime_sha"
chmod +x "$cache/appimagetool-1.9.1"

if [ "${SKIP_GRADLE:-0}" != 1 ]; then
    "$root/gradlew" -p "$root" :desktopApp:clean :desktopApp:createReleaseDistributable \
        -PdesktopJavaHome="$jdk_home" --console=plain
fi
[ -x "$app_src/bin/MugenX" ] || { echo "Cartella release mancante: $app_src" >&2; exit 1; }

appdir=$(mktemp -d)
trap 'rm -rf "$appdir"' EXIT
mkdir -p "$appdir/usr/lib"
cp -a "$app_src" "$appdir/usr/lib/mugenx"
cp "$root/desktopApp/icons/icon.png" "$appdir/mugenx.png"
ln -s mugenx.png "$appdir/.DirIcon"
cat > "$appdir/mugenx.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=MugenX
GenericName=Media aggregator
GenericName[it]=Aggregatore di contenuti
Comment=Browse, watch and track series, movies and anime from extensible providers
Comment[it]=Cerca, guarda e segui serie, film e anime da provider estendibili
Exec=mugenx %U
Icon=mugenx
Terminal=false
Categories=AudioVideo;Video;Player;
Keywords=anime;series;movies;streaming;player;
MimeType=x-scheme-handler/mugenx;x-scheme-handler/composestream;
StartupWMClass=com-rix-mugenx-desktop-MainKt
EOF
cat > "$appdir/AppRun" <<'EOF'
#!/bin/sh
unset _JPACKAGE_LAUNCHER
HERE=$(dirname "$(readlink -f "$0")")
exec "$HERE/usr/lib/mugenx/bin/MugenX" "$@"
EOF
chmod +x "$appdir/AppRun"

mkdir -p "$out_dir"
rm -f "$out"
APPIMAGE_EXTRACT_AND_RUN=1 ARCH=x86_64 "$cache/appimagetool-1.9.1" --no-appstream \
    --runtime-file "$cache/runtime-x86_64-20251108" "$appdir" "$out"
chmod +x "$out"
echo "AppImage: $out"
