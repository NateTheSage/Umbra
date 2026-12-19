#!/usr/bin/env bash
# Creates the release signing key for Umbra and prints the values to store as
# GitHub Actions secrets. Run this ONCE, on a computer you trust, not on a CI or cloud machine.
# Keep the .jks file and its passwords backed up offline: losing them means existing installs
# can never be updated again; leaking them lets anyone ship updates that look like yours.
set -euo pipefail

out=${1:-umbra-release.jks}
alias=${UMBRA_KEY_ALIAS:-umbra}

if [ -e "$out" ]; then
  echo "Refusing to overwrite existing $out" >&2
  exit 1
fi
command -v keytool >/dev/null || { echo "keytool not found (install a JDK)" >&2; exit 1; }

read -r -s -p "Keystore password (min 12 chars): " pass; echo
read -r -s -p "Repeat password: " pass2; echo
[ "$pass" = "$pass2" ] || { echo "Passwords differ" >&2; exit 1; }
[ ${#pass} -ge 12 ] || { echo "Password too short" >&2; exit 1; }

# PKCS12 keystores use one password for the store and the key.
umask 077
KS_PASS="$pass" keytool -genkeypair -v \
  -keystore "$out" -storetype PKCS12 \
  -storepass:env KS_PASS -keypass:env KS_PASS \
  -alias "$alias" -keyalg RSA -keysize 4096 -validity 10950 \
  -dname "CN=Umbra"

fingerprint=$(KS_PASS="$pass" keytool -list -v -keystore "$out" -storepass:env KS_PASS -alias "$alias" \
  | sed -n 's/^[[:space:]]*SHA256: //p' | head -1)

cat <<INFO

Created $out

Add these in GitHub: Settings > Secrets and variables > Actions.
Secrets (Environment "release" recommended):
  UMBRA_KEYSTORE_BASE64   output of:  base64 -w0 $out   (macOS: base64 -i $out)
  UMBRA_KEYSTORE_PASSWORD the password you just entered
  UMBRA_KEY_PASSWORD      the same password
  UMBRA_KEY_ALIAS         $alias
Variable:
  UMBRA_CERT_SHA256       $fingerprint

Publish the certificate fingerprint in the README so users can verify downloads
(Obtainium / AppVerifier):
  $fingerprint
INFO
