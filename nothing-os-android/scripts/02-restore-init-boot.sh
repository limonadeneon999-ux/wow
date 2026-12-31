#!/usr/bin/env bash
# Étape 1.6 / 06 — Restauration d'un init_boot.img en fastboot (rollback).
#
# ATTENTION : flasher l'init_boot USINE SUPPRIME le root (Magisk n'est plus patché).
# C'est exactement le comportement voulu en cas de bootloop.
#
# Usage :
#   ./02-restore-init-boot.sh --image ./init_boot.img                  # slot actif, confirmation demandée
#   ./02-restore-init-boot.sh --image ./init_boot.img --slot a
#   ./02-restore-init-boot.sh --image ./init_boot.img --yes            # sans confirmation interactive
#
# Le script refuse de flasher si :
#   - le fichier est absent ou fait moins de 1 Mo ;
#   - fastboot ne voit pas l'appareil ;
#   - le bootloader n'est pas déverrouillé ;
#   - la confirmation tapée n'est pas exactement RESTORE.

set -uo pipefail

IMAGE=""
SLOT="active"
ASSUME_YES=0
while [ $# -gt 0 ]; do
  case "$1" in
    --image) IMAGE="${2:-}"; shift 2 ;;
    --slot) SLOT="${2:-}"; shift 2 ;;
    --yes) ASSUME_YES=1; shift ;;
    -h|--help) sed -n '2,14p' "$0"; exit 0 ;;
    *) echo "Option inconnue: $1" >&2; exit 2 ;;
  esac
done

[ -n "$IMAGE" ] || { echo "Erreur: --image <init_boot.img> requis" >&2; exit 2; }
[ -f "$IMAGE" ] || { echo "Erreur: $IMAGE introuvable" >&2; exit 2; }
SIZE=$(stat -c %s "$IMAGE" 2>/dev/null || stat -f %z "$IMAGE")
[ "$SIZE" -gt 1000000 ] || { echo "Erreur: $IMAGE ne fait que $SIZE octets, image suspecte" >&2; exit 2; }
case "$SLOT" in active|a|b) ;; *) echo "Erreur: --slot doit être active, a ou b" >&2; exit 2 ;; esac

command -v adb >/dev/null 2>&1      || { echo "Erreur: adb introuvable" >&2; exit 2; }
command -v fastboot >/dev/null 2>&1 || { echo "Erreur: fastboot introuvable" >&2; exit 2; }

echo "Image    : $IMAGE"
echo "Taille   : $SIZE octets"
echo "SHA-256  : $(sha256sum "$IMAGE" | cut -d' ' -f1)"
echo "Slot     : $SLOT"
echo
echo "Cette opération écrit init_boot et SUPPRIME le root jusqu'au prochain patch Magisk."
if [ "$ASSUME_YES" -ne 1 ]; then
  printf 'Tape RESTORE pour confirmer : '
  read -r CONFIRM
  [ "$CONFIRM" = "RESTORE" ] || { echo "Annulé."; exit 1; }
fi

echo
echo "--- Redémarrage en bootloader ---"
adb reboot bootloader || { echo "Erreur: redémarrage impossible (appareil visible en adb ?)" >&2; exit 1; }

echo "--- Attente de fastboot (max 90 s) ---"
for i in $(seq 1 45); do
  if fastboot devices | grep -q .; then break; fi
  sleep 2
done
fastboot devices | grep -q . || { echo "Erreur: fastboot ne voit pas l'appareil" >&2; exit 1; }
fastboot devices

UNLOCKED=$(fastboot getvar unlocked 2>&1 | grep -i '^unlocked' | awk -F: '{print $2}' | tr -d ' ')
echo "unlocked : ${UNLOCKED:-inconnu}"
[ "${UNLOCKED:-yes}" = "yes" ] || { echo "Erreur: bootloader verrouillé, flash impossible" >&2; exit 1; }
echo "current-slot : $(fastboot getvar current-slot 2>&1 | grep -i '^current-slot' | awk -F: '{print $2}' | tr -d ' ')"

echo
echo "--- Flash ---"
if [ "$SLOT" = "active" ]; then
  fastboot flash init_boot "$IMAGE"
else
  fastboot flash "init_boot_$SLOT" "$IMAGE"
fi
RC=$?

if [ "$RC" -ne 0 ]; then
  echo "ECHEC du flash (code $RC). L'appareil reste en bootloader : ne débranche pas." >&2
  echo "Diagnostic : fastboot getvar current-slot ; fastboot getvar all | head -40" >&2
  exit "$RC"
fi

echo
echo "--- Redémarrage ---"
fastboot reboot
echo "Terminé. Au prochain démarrage : appareil stock (sans Magisk)."
echo "Pour re-rooter : patcher l'init_boot usine dans l'app Magisk, puis fastboot flash init_boot."
