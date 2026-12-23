#!/usr/bin/env bash
# Mesure la consommation réelle d'ORBIT sur un appareil branché.
# Usage : tools/battery-report.sh [reset]
#   reset  : remet les statistiques à zéro avant une journée de test
# Sans argument : affiche le bilan accumulé depuis le dernier reset.
set -u
ADB="${ADB:-adb}"
PKG="${PKG:-com.orbit.pedometer}"
case "${1:-}" in
  reset)
    "$ADB" shell dumpsys batterystats --reset >/dev/null && echo "Statistiques remises à zéro. Utilisez le téléphone normalement, puis relancez sans argument."
    exit 0
    ;;
esac
if ! "$ADB" get-state >/dev/null 2>&1; then
  echo "Aucun appareil connecté (adb devices)." >&2
  exit 1
fi
echo "Modèle : $("$ADB" shell getprop ro.product.model | tr -d '\r')"
echo "Version Android : $("$ADB" shell getprop ro.build.version.release | tr -d '\r')"
echo
echo "=== Part de la batterie attribuée à $PKG ==="
"$ADB" shell dumpsys batterystats "$PKG" | grep -E "Uid |Capacity:|Computed drain|Screen on" | head -20
echo
echo "=== Réveils du processeur (wakelocks) ==="
"$ADB" shell dumpsys batterystats "$PKG" | grep -iE "wake lock|wakelock" | head -10 || echo "aucun"
echo
echo "=== Service de premier plan ==="
"$ADB" shell dumpsys activity services "$PKG" | grep -iE "isForeground|foregroundServiceType|startRequested" | head -5
echo
echo "Lecture : une part de quelques pour cent sur 24 h est normale pour un podomètre."
echo "Un wakelock tenu en permanence serait anormal : ouvrez une issue avec la sortie ci-dessus."
