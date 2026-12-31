#!/system/bin/sh
# Preflight version TERMUX — à exécuter sur le téléphone, sans PC, sans adb.
#
#   sh 00-preflight-termux.sh
#
# Écrit un rapport dans /sdcard/nothingos-backup/preflight-<horodatage>.txt
# Ne modifie rien.

OUT_DIR="/sdcard/nothingos-backup"
mkdir -p "$OUT_DIR" 2>/dev/null || OUT_DIR="$HOME"
REPORT="$OUT_DIR/preflight-$(date +%Y%m%d-%H%M%S).txt"

p() { printf '%s\n' "$*" | tee -a "$REPORT"; }
h() { p ""; p "=== $* ==="; }

p "Preflight Termux — $(date -u '+%Y-%m-%dT%H:%M:%SZ')"

h "1. Appareil"
p "modèle        : $(getprop ro.product.model)"
p "nom de code   : $(getprop ro.product.device)"
p "slot actif    : $(getprop ro.boot.slot_suffix)"
if [ "$(getprop ro.product.device)" != "husky" ]; then
  p "ATTENTION: ce plan est calibré pour husky (Pixel 8 Pro)."
fi

h "2. Build"
p "ro.build.id                     : $(getprop ro.build.id)"
p "ro.build.version.release        : $(getprop ro.build.version.release)"
p "ro.build.version.sdk            : $(getprop ro.build.version.sdk)"
p "ro.build.version.security_patch : $(getprop ro.build.version.security_patch)"
p "ro.build.version.incremental    : $(getprop ro.build.version.incremental)"
p "ro.build.fingerprint            : $(getprop ro.build.fingerprint)"
p "ro.build.flavor                 : $(getprop ro.build.flavor)"
p "ro.build.description            : $(getprop ro.build.description)"

h "3. Indices QPR"
getprop | grep -i qpr | sed 's/^/  /' | tee -a "$REPORT"
p "  (vide = pas de propriété exposée ; le préfixe du build ID reste l'indice principal)"

h "4. Root"
SU_OUT="$(su -c id 2>&1 | head -n 1)"
p "su -c id : $SU_OUT"
if printf '%s' "$SU_OUT" | grep -q 'uid=0'; then
  p "magisk -v : $(su -c 'magisk -v' 2>/dev/null)"
  p "magisk -V : $(su -c 'magisk -V' 2>/dev/null)"
  p "magisk --path : $(su -c 'magisk --path' 2>/dev/null)"
else
  p "su refusé : ouvre Magisk > Superutilisateur et autorise Termux."
fi

h "5. Modules Magisk"
su -c 'for m in /data/adb/modules/*; do echo "== $(basename $m)"; grep -E "^(name|version|versionCode|description)=" "$m/module.prop" 2>/dev/null; done' 2>/dev/null | tee -a "$REPORT"
p ""
p "Modules désactivés (fichier disable) :"
su -c 'find /data/adb/modules -maxdepth 2 -name disable 2>/dev/null' 2>/dev/null | tee -a "$REPORT"

h "6. Framework Xposed"
su -c 'ls /data/adb/lspd 2>/dev/null; ls /data/adb/lspd/config 2>/dev/null' | tee -a "$REPORT"

h "7. Espace disque"
df -h /data 2>/dev/null | tee -a "$REPORT"

h "8. Rapport"
p "fichier : $REPORT"
p "Copie son contenu ici, ou partage-le."
