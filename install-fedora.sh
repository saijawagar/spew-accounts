#!/usr/bin/env bash
set -euo pipefail

# One-step installer for Fedora:
# 1. Installs Java 21 (OpenJDK) if missing
# 2. Installs spew-accounts.jar to ~/.local/opt/spew-accounts/
#    (from ./target/spew-accounts.jar, ./spew-accounts.jar, or a GitHub Release URL passed as $1)
# 3. Creates the desktop app menu shortcut in ~/.local/share/applications/

APP_DIR="${HOME}/.local/opt/spew-accounts"
DESKTOP_FILE="${HOME}/.local/share/applications/spew-accounts.desktop"
JAR_DEST="${APP_DIR}/spew-accounts.jar"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

echo "==> Checking Java 21..."
if ! command -v java >/dev/null 2>&1 || ! java -version 2>&1 | grep -qE '"(21|22|23|24|25)\.'; then
    echo "Installing Java 21 (OpenJDK) via dnf..."
    sudo dnf install -y java-21-openjdk
fi

mkdir -p "${APP_DIR}" "${HOME}/.local/share/applications"

if [ -n "${1:-}" ]; then
    echo "==> Downloading spew-accounts.jar from $1..."
    curl -fsSL "$1" -o "${JAR_DEST}"
elif [ -f "${SCRIPT_DIR}/spew-accounts.jar" ]; then
    echo "==> Copying local spew-accounts.jar..."
    cp "${SCRIPT_DIR}/spew-accounts.jar" "${JAR_DEST}"
elif [ -f "${SCRIPT_DIR}/target/spew-accounts.jar" ]; then
    echo "==> Copying target/spew-accounts.jar..."
    cp "${SCRIPT_DIR}/target/spew-accounts.jar" "${JAR_DEST}"
else
    echo "Error: spew-accounts.jar not found. Pass a GitHub Release URL or place spew-accounts.jar next to this script."
    exit 1
fi

cat > "${DESKTOP_FILE}" <<EOF
[Desktop Entry]
Type=Application
Name=SPEW Workshop Accounts
Comment=Offline workshop and family accounts for Sri Periyandavar Engineering Works
Exec=java -jar ${JAR_DEST}
Terminal=false
Categories=Office;Finance;
EOF

chmod +x "${DESKTOP_FILE}"
update-desktop-database "${HOME}/.local/share/applications" >/dev/null 2>&1 || true

echo "==> Done! 'SPEW Workshop Accounts' is now in your Fedora app menu."
echo "    Database & backups will be stored in: ${HOME}/.local/share/spew-accounts/"
