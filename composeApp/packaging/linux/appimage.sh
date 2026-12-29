#!/usr/bin/env bash
set -euo pipefail

root="${DECKLE_WORK:?}/Deckle.AppDir"
rm -rf "$root"
mkdir -p "$root/opt" "$DECKLE_TARGET"
cp -r "${DECKLE_APP:?}" "$root/opt/deckle"
rm -f "$root"/opt/deckle/lib/app/*-windows-x86_64-*.jar
cp ../deckle.png "$root/deckle.png"
sed 's|^Exec=.*|Exec=Deckle|' deckle.desktop > "$root/deckle.desktop"
install -Dm644 ../../../LICENSE "$root/usr/share/licenses/deckle/LICENSE"
install -Dm644 ../../../NOTICE "$root/usr/share/licenses/deckle/NOTICE"
cat > "$root/AppRun" <<'RUN'
#!/bin/sh
exec "$(dirname "$(readlink -f "$0")")/opt/deckle/bin/Deckle" "$@"
RUN
chmod +x "$root/AppRun"
ARCH=x86_64 appimagetool --no-appstream "$root" "$DECKLE_TARGET/Deckle-${DECKLE_VERSION:?}-x86_64.AppImage"
