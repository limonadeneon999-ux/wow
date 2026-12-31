#!/usr/bin/env bash
# Étape 1.3 / 1.4 — Sauvegarde de l'état root et des partitions de démarrage.
#
# Usage :
#   ./01-backup.sh                        # init_boot_a/_b + magisk.db + modules + lspd
#   ./01-backup.sh --with-boot            # ajoute boot_a/_b (~64 Mo chacun)
#   ./01-backup.sh --out ~/pixel-backup   # dossier de destination
#   ./01-backup.sh --serial XXXX
#
# Ce script N'ÉCRIT RIEN de destructif : il lit, copie, calcule des empreintes.
# L'init_boot USINE (image Google) ne peut pas être extrait ici : voir 01-securite-backup.md §1.2.

set -uo pipefail

SERIAL=""
OUT=""
WITH_BOOT=0
while [ $# -gt 0 ]; do
  case "$1" in
    --serial) SERIAL="${2:-}"; shift 2 ;;
    --out) OUT="${2:-}"; shift 2 ;;
    --with-boot) WITH_BOOT=1; shift ;;
    -h|--help) sed -n '2,12p' "$0"; exit 0 ;;
    *) echo "Option inconnue: $1" >&2; exit 2 ;;
  esac
done

ADB=(adb)
[ -n "$SERIAL" ] && ADB=(adb -s "$SERIAL")
[ -z "$OUT" ] && OUT="$(cd "$(dirname "$0")" && pwd)/backups/backup-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT" || { echo "Impossible de créer $OUT" >&2; exit 1; }
MANIFEST="$OUT/MANIFEST.txt"
TMPD="/data/local/tmp/nothingos-backup"

log()  { printf '%s\n' "$*" | tee -a "$MANIFEST"; }
step() { printf '\n--- %s ---\n' "$*" | tee -a "$MANIFEST"; }
die()  { printf 'ECHEC: %s\n' "$*" | tee -a "$MANIFEST"; exit 1; }

sh_() { "${ADB[@]}" shell "$@"; }
su_() { "${ADB[@]}" shell "su -c '$1'"; }

command -v adb >/dev/null 2>&1 || die "adb introuvable"
[ "$("${ADB[@]}" devices | awk 'NR>1 && $2=="device"' | wc -l | tr -d ' ')" -ge 1 ] || die "aucun appareil en état 'device'"

log "Sauvegarde Nothing OS — $(date -u '+%Y-%m-%dT%H:%M:%SZ')"
log "Destination : $OUT"

step "0. Contrôle de l'accès root"
SU="$(su_ id 2>&1 | head -n 1)"
printf '%s' "$SU" | grep -q 'uid=0' || die "su refusé pour le shell. Magisk > Superutilisateur > ajouter Shell (UID 2000)."
log "su OK : $SU"
DEVICE="$(sh_ getprop ro.product.device | tr -d '\r')"
BUILD="$(sh_ getprop ro.build.id | tr -d '\r')"
log "Appareil : $DEVICE — build $BUILD"

step "1. Propriétés système"
sh_ getprop | tr -d '\r' > "$OUT/props.txt"
log "props.txt : $(wc -l < "$OUT/props.txt") lignes"

step "2. Versions Magisk"
{
  echo "magisk -v      : $(su_ 'magisk -v')"
  echo "magisk -V      : $(su_ 'magisk -V')"
  echo "magisk --path  : $(su_ 'magisk --path')"
  echo "slot actif     : $(sh_ getprop ro.boot.slot_suffix | tr -d '\r')"
} > "$OUT/magisk-info.txt"
tee -a "$MANIFEST" < "$OUT/magisk-info.txt"

step "3. Liste des modules"
su_ 'ls -1 /data/adb/modules' | tr -d '\r' > "$OUT/modules.txt"
log "modules installés :"
sed 's/^/  /' "$OUT/modules.txt" | tee -a "$MANIFEST"
{
  for m in $(cat "$OUT/modules.txt"); do
    echo "### $m"
    su_ "cat /data/adb/modules/$m/module.prop 2>/dev/null" | tr -d '\r'
    echo
  done
} > "$OUT/modules-props.txt"

step "4. Sauvegarde de /data/adb (magisk.db + modules)"
su_ "rm -rf $TMPD && mkdir -p $TMPD"
su_ "tar -czf $TMPD/magisk-state.tgz -C /data/adb magisk.db modules 2>/dev/null || tar -czf $TMPD/magisk-state.tgz -C /data/adb modules"
"${ADB[@]}" pull "$TMPD/magisk-state.tgz" "$OUT/magisk-state.tgz" >/dev/null 2>&1 \
  || die "pull de magisk-state.tgz impossible"
log "magisk-state.tgz : $(du -h "$OUT/magisk-state.tgz" | cut -f1)"

if [ -n "$(su_ 'ls -d /data/adb/lspd 2>/dev/null' | tr -d '\r')" ]; then
  su_ "tar -czf $TMPD/xposed-state.tgz -C /data/adb lspd"
  "${ADB[@]}" pull "$TMPD/xposed-state.tgz" "$OUT/xposed-state.tgz" >/dev/null 2>&1
  log "xposed-state.tgz : présent (framework Xposed détecté)"
else
  log "xposed-state.tgz : aucun framework Xposed (/data/adb/lspd absent)"
fi

step "5. Partitions de démarrage"
su_ 'ls -l /dev/block/by-name/ | grep -E "init_boot|boot_"' | tr -d '\r' | tee -a "$MANIFEST"

dump_part() {
  local part="$1" file="$2"
  su_ "dd if=/dev/block/by-name/$part of=$TMPD/$file bs=4M 2>/dev/null" >/dev/null 2>&1 \
    || { log "  $part : lecture impossible (partition absente ?)"; return 0; }
  "${ADB[@]}" pull "$TMPD/$file" "$OUT/$file" >/dev/null 2>&1 \
    || { log "  $part : pull impossible"; return 0; }
  log "  $file : $(du -h "$OUT/$file" | cut -f1) — sha256 $(sha256sum "$OUT/$file" | cut -d' ' -f1)"
}

for slot in a b; do
  dump_part "init_boot_$slot" "init_boot_$slot.img"
done
if [ "$WITH_BOOT" -eq 1 ]; then
  for slot in a b; do
    dump_part "boot_$slot" "boot_$slot.img"
  done
fi

step "6. Nettoyage du temporaire sur l'appareil"
su_ "rm -rf $TMPD"
log "temporaire supprimé"

step "7. Manifeste et empreintes"
( cd "$OUT" && sha256sum ./* 2>/dev/null | grep -v MANIFEST.txt ) >> "$MANIFEST"
log ""
log "Contenu de $OUT :"
( cd "$OUT" && ls -lh | sed 's/^/  /' ) | tee -a "$MANIFEST"

step "8. À faire maintenant, à la main"
log "1. Télécharger l'image USINE du build $BUILD :"
log "   https://developers.google.com/android/images#husky"
log "2. En extraire init_boot.img, noter son sha256, et le copier sur 3 supports."
log "3. Vérifier que ce sha256 DIFFÈRE de celui de init_boot_a/b.img ci-dessus."
log ""
log "Rappel : sans l'init_boot.img usine, tu n'as pas de retour à l'état stock."
