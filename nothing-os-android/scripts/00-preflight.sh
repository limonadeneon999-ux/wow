#!/usr/bin/env bash
# Étape 1.1 — Preflight en lecture seule.
# Ne modifie RIEN sur le téléphone : lit les propriétés, liste les modules, teste su, écrit un rapport.
#
# Usage :
#   ./00-preflight.sh                 # appareil unique
#   ./00-preflight.sh --serial XXXX   # appareil précis
#   ./00-preflight.sh --allow-other   # ne bloque pas si le nom de code n'est pas husky
#
# Sortie : scripts/reports/preflight-<horodatage>.txt (+ résumé à l'écran)

set -uo pipefail

EXPECTED_DEVICE="husky"          # Pixel 8 Pro
ALLOW_OTHER=0
SERIAL=""

while [ $# -gt 0 ]; do
  case "$1" in
    --serial) SERIAL="${2:-}"; shift 2 ;;
    --allow-other) ALLOW_OTHER=1; shift ;;
    -h|--help) sed -n '2,10p' "$0"; exit 0 ;;
    *) echo "Option inconnue: $1" >&2; exit 2 ;;
  esac
done

REPORT_DIR="$(cd "$(dirname "$0")" && pwd)/reports"
mkdir -p "$REPORT_DIR"
REPORT="$REPORT_DIR/preflight-$(date +%Y%m%d-%H%M%S).txt"

ADB=(adb)
[ -n "$SERIAL" ] && ADB=(adb -s "$SERIAL")

say()  { printf '%s\n' "$*" | tee -a "$REPORT"; }
head2() { say ""; say "=== $* ==="; }
fail() { say "ECHEC: $*"; say ""; say "Rapport: $REPORT"; exit 1; }

say "Preflight Nothing OS — $(date -u '+%Y-%m-%dT%H:%M:%SZ')"
say "Hôte: $(uname -srm)"

head2 "1. Outils et appareil"
command -v adb >/dev/null 2>&1 || fail "adb introuvable. Installe platform-tools (adb + fastboot)."
say "adb: $(command -v adb) — $(adb version | head -n 1)"
command -v fastboot >/dev/null 2>&1 && say "fastboot: $(command -v fastboot)" || say "fastboot: ABSENT (à installer avant l'étape 1.6)"

"${ADB[@]}" start-server >/dev/null 2>&1
DEVCOUNT="$("${ADB[@]}" devices | awk 'NR>1 && $2=="device"' | wc -l | tr -d ' ')"
say "Appareils autorisés connectés: $DEVCOUNT"
if [ "$DEVCOUNT" -eq 0 ]; then
  say ""
  say "Aucun appareil en état 'device'. Vérifie :"
  say "  - câble USB de données (pas charge seule)"
  say "  - Options développeur > Débogage USB activé"
  say "  - autorisation 'Autoriser le débogage USB' acceptée sur le téléphone"
  "${ADB[@]}" devices | sed 's/^/    /' | tee -a "$REPORT"
  fail "aucun appareil exploitable"
fi
[ "$DEVCOUNT" -gt 1 ] && [ -z "$SERIAL" ] && fail "plusieurs appareils connectés : relance avec --serial <numéro>"

head2 "2. Identité de l'appareil"
prop() { "${ADB[@]}" shell getprop "$1" 2>/dev/null | tr -d '\r'; }
DEVICE="$(prop ro.product.device)"
MODEL="$(prop ro.product.model)"
say "ro.product.device  : $DEVICE"
say "ro.product.model   : $MODEL"
if [ "$DEVICE" != "$EXPECTED_DEVICE" ] && [ "$ALLOW_OTHER" -eq 0 ]; then
  say ""
  fail "nom de code '$DEVICE' != '$EXPECTED_DEVICE' (Pixel 8 Pro attendu). Relance avec --allow-other si c'est volontaire."
fi

head2 "3. Build Android"
BUILD_ID="$(prop ro.build.id)"
RELEASE="$(prop ro.build.version.release)"
SDK="$(prop ro.build.version.sdk)"
PATCH="$(prop ro.build.version.security_patch)"
INCREMENTAL="$(prop ro.build.version.incremental)"
say "ro.build.id                    : $BUILD_ID"
say "ro.build.version.release       : $RELEASE"
say "ro.build.version.sdk           : $SDK"
say "ro.build.version.security_patch: $PATCH"
say "ro.build.version.incremental   : $INCREMENTAL"
say "ro.build.fingerprint           : $(prop ro.build.fingerprint)"
say "ro.boot.slot_suffix            : $(prop ro.boot.slot_suffix)"
say "ro.crypto.state                : $(prop ro.crypto.state)"

if [ "$SDK" != "37" ]; then
  say "ATTENTION: SDK $SDK détecté, le plan est calibré pour Android 17 (SDK 37). Signale-le avant de continuer."
fi

head2 "4. Indices de niveau QPR"
"${ADB[@]}" shell getprop 2>/dev/null | tr -d '\r' | grep -i qpr | sed 's/^/  /' | tee -a "$REPORT" \
  || say "  (aucune propriété contenant 'qpr' — build sans QPR ou propriété non exposée)"
say "  sécurité (mois du patch) : ${PATCH:0:7}"

head2 "5. Magisk"
su_run() { "${ADB[@]}" shell "su -c '$1'" 2>&1 | tr -d '\r'; }
SU_TEST="$(su_run id 2>&1 | head -n 1)"
say "su -c id : $SU_TEST"
if ! printf '%s' "$SU_TEST" | grep -q 'uid=0'; then
  say ""
  say "ECHEC: su n'est pas accordé au shell."
  say "Magisk 31.1 n'affiche plus de popup de demande de root : ouvre Magisk > onglet Superutilisateur"
  say "et ajoute l'entrée 'Shell' (UID 2000). Relance ensuite ce script."
  fail "su indisponible"
fi

say "magisk -v  : $(su_run 'magisk -v')"
say "magisk -V  : $(su_run 'magisk -V')"
say "magisk --path : $(su_run 'magisk --path')"
say "Ramdisk (init_boot) : $(prop ro.boot.hardware) / slot $(prop ro.boot.slot_suffix)"

head2 "6. Zygisk"
ZYGISK_DIR="$(su_run 'ls -d /data/adb/modules/zygisksu 2>/dev/null')"
if [ -n "$ZYGISK_DIR" ]; then
  say "Zygisk alternatif détecté (module zygisksu) : $(su_run 'grep -E "^(version|versionCode)=" /data/adb/modules/zygisksu/module.prop' | tr '\n' ' ')"
else
  say "Pas de module zygisksu : on utilisera le Zygisk intégré à Magisk 31.1"
fi
say "Zygisk désactivé par Safe Mode ? $(su_run 'ls /data/adb/modules/.zygisk_disabled 2>/dev/null || echo non')"

head2 "7. Modules installés"
"${ADB[@]}" shell "su -c 'ls -1 /data/adb/modules'" 2>/dev/null | tr -d '\r' | sed 's/^/  /' | tee -a "$REPORT"
say ""
say "États particuliers (fichiers disable/remove) :"
"${ADB[@]}" shell "su -c 'find /data/adb/modules -maxdepth 2 -name disable -o -maxdepth 2 -name remove 2>/dev/null'" \
  2>/dev/null | tr -d '\r' | sed 's/^/  /' | tee -a "$REPORT" || say "  aucun"

head2 "8. Framework Xposed"
"${ADB[@]}" shell "su -c 'ls -d /data/adb/modules/*lsposed* /data/adb/modules/*vector* /data/adb/lspd 2>/dev/null'" \
  2>/dev/null | tr -d '\r' | sed 's/^/  /' | tee -a "$REPORT"
say "  (vide = aucun framework Xposed installé)"

head2 "9. Espace disque"
"${ADB[@]}" shell df -h /data 2>/dev/null | tr -d '\r' | sed 's/^/  /' | tee -a "$REPORT"

head2 "10. Résumé"
say "Appareil        : $MODEL ($DEVICE)"
say "Android         : $RELEASE (SDK $SDK), build $BUILD_ID"
say "Patch sécurité  : $PATCH"
say "su (shell)      : OK"
say "Rapport complet : $REPORT"
say ""
say "Prochaine étape : récupérer l'init_boot.img USINE du build $BUILD_ID"
say "  https://developers.google.com/android/images#husky"
say "puis lancer ./01-backup.sh"
