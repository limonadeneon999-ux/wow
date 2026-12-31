# Template — module Magisk de police système

Ce dossier est une **coquille vide** : il ne contient volontairement aucun fichier de police.
Tu y déposes les TTF que tu possèdes, tu zippes, tu installes.

> Rappel : NDot 57 et Nothing Sans sont des actifs propriétaires de Nothing Technology. Ce dépôt ne
> les distribue pas. Si tu ne les possèdes pas, utilise **Doto** (SIL OFL) :
> https://fonts.google.com/specimen/Doto — et **Inter** pour le texte courant.

---

## 1. Inventorier les polices réellement présentes sur ton build

Ne devine jamais les noms de fichiers : Android 17 peut différer d'Android 14.

```bash
adb shell ls -l /system/fonts
adb shell ls -l /system/etc/fonts.xml
```

Note les fichiers que tu veux remplacer. Sur la plupart des builds récents, tu verras au minimum :

```
Roboto-Regular.ttf
Roboto-Italic.ttf
Roboto-Medium.ttf
Roboto-Bold.ttf
```

## 2. Remplir le template

Règle absolue : **même nom de fichier que celui du système**. Le système cherche
`/system/fonts/Roboto-Regular.ttf` ; si tu fournis `Inter-Regular.ttf`, rien ne change.

```bash
cd modules/font-nothing-template
cp /chemin/vers/Inter-Regular.ttf system/fonts/Roboto-Regular.ttf
cp /chemin/vers/Inter-Medium.ttf  system/fonts/Roboto-Medium.ttf
cp /chemin/vers/Inter-Bold.ttf    system/fonts/Roboto-Bold.ttf
cp /chemin/vers/Inter-Italic.ttf  system/fonts/Roboto-Italic.ttf
```

Vérifie que chaque fichier est bien une police valide :

```bash
python3 -c "from fontTools.ttLib import TTFont; import sys; [print(f, TTFont(f)['name'].getDebugName(1)) for f in sys.argv[1:]]" system/fonts/*.ttf
```

(si `fontTools` manque : `pip install fonttools`)

## 3. `fonts.xml` : ne pas y toucher au début

`/system/etc/fonts.xml` décrit les familles, les graisses et les replis par langue. Remplacer les TTF
en gardant les mêmes noms suffit dans la très grande majorité des cas.

Ne fournis un `fonts.xml` personnalisé que si tu dois **ajouter** une famille, et dans ce cas :

- copie d'abord l'original : `adb pull /system/etc/fonts.xml system/etc/fonts.xml` ;
- modifie-le à la main, jamais depuis un modèle trouvé en ligne (les identifiants changent à chaque
  version d'Android) ;
- garde l'`init_boot.img` usine à portée de main : une erreur ici est la cause n°1 de bootloop de
  police.

## 4. Construire et installer

```bash
chmod +x build.sh customize.sh
./build.sh                       # produit ../font-nothingos.zip
adb push ../font-nothingos.zip /sdcard/Download/
```

Puis : Magisk → **Modules** → *Installer depuis le stockage* → le zip → redémarrer.

## 5. Vérifier

```bash
adb shell su -c 'ls -l /system/fonts/Roboto-Regular.ttf'   # taille = celle de ton fichier
adb shell su -c 'magisk --path'                            # point de montage du module
adb shell su -c 'ls /data/adb/modules/font_nothingos'
```

Si la taille affichée est celle de ton fichier, le montage a fonctionné.

## 6. Désinstaller / rollback

Sans redémarrer dans un état cassé :

```bash
adb shell su -c 'touch /data/adb/modules/font_nothingos/remove'
adb reboot
```

En cas de bootloop : `adb shell magisk --remove-modules`, ou Safe Mode Magisk (voir
`../../06-rollback-bootloop.md`).

## 7. Périmètre

Ce module ne remplace que ce que tu mets dans `system/fonts/`. Il ne modifie ni `fonts.xml`, ni les
polices de `product/`, ni celles embarquées dans les APK. C'est volontaire : c'est la version la plus
réversible.
