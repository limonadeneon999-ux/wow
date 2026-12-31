#!/system/bin/sh
# Exécuté par Magisk à l'installation du module.

ui_print "*******************************************"
ui_print " Font Nothing OS — module systemless"
ui_print "*******************************************"

COUNT=$(find "$MODPATH/system/fonts" -type f \( -name '*.ttf' -o -name '*.otf' \) 2>/dev/null | wc -l)
if [ "$COUNT" -eq 0 ]; then
  ui_print "! Aucune police trouvée dans system/fonts/"
  ui_print "! Le module s'installera mais ne changera rien."
else
  ui_print "- $COUNT fichier(s) de police :"
  find "$MODPATH/system/fonts" -type f \( -name '*.ttf' -o -name '*.otf' \) | while read -r f; do
    ui_print "    $(basename "$f")"
  done
fi

if [ -f "$MODPATH/system/etc/fonts.xml" ]; then
  ui_print "- fonts.xml personnalisé inclus (risque de bootloop plus élevé)"
fi

set_perm_recursive "$MODPATH/system/fonts" 0 0 0644 0644
ui_print "- Terminé. Redémarre pour appliquer."
