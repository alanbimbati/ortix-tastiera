#!/bin/bash
# Compila l'APK di rilascio firmato di Ortix Tastiera. Le password passano solo nell'ambiente, mai a video.
set -e
cd "$(dirname "$0")/.."
p="${ORTIX_FIRMA:-$HOME/.config/ortix-tastiera/signing.properties}"
v(){ sed -n "s/^$1=//p" "$p"; }
export RELEASE_KEYSTORE="$(v storeFile)" RELEASE_KEYSTORE_PASSWORD="$(v storePassword)"
export RELEASE_KEY_ALIAS="$(v keyAlias)" RELEASE_KEY_PASSWORD="$(v keyPassword)"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}" GRADLE_GUARD_XMX="${GRADLE_GUARD_XMX:-4096m}" GRADLE_GUARD_METASPACE="${GRADLE_GUARD_METASPACE:-1024m}"
unset LOCAL_BUILD   # quella versione registra il testo digitato: mai distribuirla
exec bash scripts/gradle-guard.sh assembleRelease
