#!/system/bin/sh
# Sauvegarde version TERMUX — à exécuter sur le téléphone, sans PC, sans adb.
#
#   sh 01-backup-termux.sh
#
# Copie dans /sdcard/nothingos-backup/ :
#   init_boot_a.img, init_boot_b.img  (état actuel, rooté)
#   magisk-state.tgz                  (magisk.db + modules)
#   xposed-state.tgz                  (framework Xposed, si présent)
#   props.txt, magisk-info.txt, MANIFEST.txt
#
# L'init_boot USINE ne peut PAS être produit ici : il vient de l'image Google
# (voir 01-securite-backup.md §1.2). Cette sauvegarde ne remplace pas ce fichier.

OUT="/sdcard/nothingos-backup"
mkdir -p "$OUT" || { echo "Impossible de créer $OUT"; exit 1; }
MANIFEST="$OUT/MANIFEST.txt"

log() { printf '%s\n' "$*" | tee -a "$MANIFEST"; }
h()   { log ""; log "--- $* ---"; }

log "Sauvegarde Termux — $(date -u '+%Y-%m-%dT%H:%M:%SZ')"
log "destination : $OUT"

h "0. root"
su -c id 2>&1 | grep -q 'uid=0' || { log "ECHEC: su refusé (autorise Termux dans Magisk > Superutilisateur)"; exit 1; }
log "su OK"

h "1. propriétés"
getprop > "$OUT/props.txt"
log "props.txt : $(wc -l < "$OUT/props.txt") lignes"

h "2. magisk"
{
  echo "magisk -v     : $(su -c 'magisk -v')"
  echo "magisk -V     : $(su -c 'magisk -V')"
  echo "magisk --path : $(su -c 'magisk --path')"
  echo "build         : $(getprop ro.build.id)"
  echo "slot          : $(getprop ro.boot.slot_suffix)"
} > "$OUT/magisk-info.txt"
cat "$OUT/magisk-info.txt" | tee -a "$MANIFEST"

h "3. modules"
su -c 'ls -1 /data/adb/modules' > "$OUT/modules.txt" 2>/dev/null
sed 's/^/  /' "$OUT/modules.txt" | tee -a "$MANIFEST"
su -c 'for m in /data/adb/modules/*; do echo "### $(basename $m)"; cat "$m/module.prop" 2>/dev/null; echo; done' > "$OUT/modules-props.txt" 2>/dev/null

h "4. /data/adb"
su -c "tar -czf /data/local/tmp/nothingos-magisk.tgz -C /data/adb magisk.db modules" 2>/dev/null \
  && su -c "cp /data/local/tmp/nothingos-magisk.tgz $OUT/magisk-state.tgz" \
  && log "magisk-state.tgz OK" || log "ECHEC magisk-state.tgz"

if [ -d /data/adb/lspd ]; then
  su -c "tar -czf /data/local/tmp/nothingos-xposed.tgz -C /data/adb lspd" 2>/dev/null \
    && su -c "cp /data/local/tmp/nothingos-xposed.tgz $OUT/xposed-state.tgz" \
    && log "xposed-state.tgz OK" || log "ECHEC xposed-state.tgz"
else
  log "pas de /data/adb/lspd : aucun framework Xposed"
fi
su -c 'rm -f /data/local/tmp/nothingos-*.tgz'

h "5. init_boot (état actuel, rooté)"
for slot in a b; do
  if su -c "dd if=/dev/block/by-name/init_boot_$slot of=$OUT/init_boot_$slot.img bs=4M" 2>/dev/null; then
    log "init_boot_$slot.img : $(du -h "$OUT/init_boot_$slot.img" 2>/dev/null | cut -f1)"
  else
    log "init_boot_$slot.img : lecture impossible"
  fi
done

h "6. empreintes"
( cd "$OUT" && sha256sum ./*.img ./*.tgz 2>/dev/null ) | tee -a "$MANIFEST"

h "7. à faire ensuite"
log "1. Télécharger l'image usine du build $(getprop ro.build.id) :"
log "   https://developers.google.com/android/images#husky"
log "2. En extraire init_boot.img, noter son sha256."
log "3. Vérifier qu'il DIFFÈRE des empreintes ci-dessus (l'un est patché, l'autre non)."
log "4. Copier $OUT sur PC + cloud : un backup resté sur le téléphone ne sert à rien en cas de bootloop."
