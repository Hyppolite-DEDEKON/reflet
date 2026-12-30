<p align="center"><img src="store/fr-FR/banniere-1024x500.png" alt="Reflet affiche l'écran de votre téléphone Android sur un ordinateur. Un navigateur suffit." width="820"></p>

# Reflet

**Partage d'écran Android vers PC, open source, dans un simple navigateur.** Reflet affiche l'écran de votre téléphone, avec le son, sur un ordinateur connecté au même Wi-Fi. Rien à installer sur l'ordinateur : ni logiciel, ni extension, ni câble, ni débogage USB, ni compte.

[Read in English](README.md) · [Article](https://evrarts.didavie.net/blog/reflet-partage-ecran-android-pc-open-source) · [Politique de confidentialité](https://evrarts.didavie.net/reflet/confidentialite) · [Licence GPL-3.0](LICENSE)

- Android 8.0 ou plus récent, son à partir d'Android 10
- Windows, macOS, Linux ou ChromeOS, avec un navigateur récent
- Fonctionne en Wi-Fi ou avec le point d'accès du téléphone, même sans internet
- Français, anglais, espagnol et portugais, thèmes clair et sombre
- Écrit en Java et JavaScript, sans bibliothèque externe

<p align="center">
<img src="store/fr-FR/capture-1.png" alt="L'écran du téléphone en direct sur l'ordinateur" width="24%">
<img src="store/fr-FR/capture-2.png" alt="L'adresse à taper dans le navigateur de l'ordinateur" width="24%">
<img src="store/fr-FR/capture-3.png" alt="Le même nombre s'affiche sur le téléphone et l'ordinateur avant le partage" width="24%">
<img src="store/fr-FR/capture-4.png" alt="Boutons pause, masquer, son et sombre pendant le partage" width="24%">
</p>

## Fonctions

**Sur l'ordinateur**
- Image en direct dans le navigateur, en plein écran, avec rotation
- Son des applications (Android 10 et plus). Le haut-parleur du téléphone se coupe pendant que l'ordinateur joue le son
- Capture de l'image en PNG
- Annotations pour montrer un détail
- Jusqu'à trois ordinateurs en même temps
- Reconnexion automatique après une courte coupure

**Sur le téléphone**
- Chaque nouvel ordinateur demande votre accord, avec le même nombre affiché des deux côtés
- Pause, écran masqué, son coupé ou arrêt depuis l'application ; arrêt aussi depuis la notification
- Écran sombre : le téléphone baisse sa luminosité, l'ordinateur continue de voir l'image
- Notifications masquées pendant le partage (facultatif, Android 10 et plus ; les appels passent)
- Trois qualités : auto, fluide et nette

| Qualité | Grand côté | Images par seconde visées | Débit maximal |
|---|---|---|---|
| Auto | 1600 px | 30 | 5 Mbit/s, réduit si le réseau ne suit pas |
| Fluide | 1280 px | 60 | 7 Mbit/s |
| Nette | 1920 px | 30 | 9 Mbit/s |

Si la puce vidéo du téléphone refuse une taille, Reflet en essaie une plus petite.

## Utilisation

1. Connectez le téléphone et l'ordinateur au même Wi-Fi. Pas de Wi-Fi ? Activez le point d'accès du téléphone et connectez-y l'ordinateur.
2. Dans Reflet, touchez **Partager mon écran**, puis tapez l'adresse affichée dans le navigateur de l'ordinateur.
3. Vérifiez que le même nombre apparaît des deux côtés, touchez **Autoriser**, puis acceptez la capture d'écran demandée par Android.

Pour le son, cliquez sur le bouton d'activation du son sur l'ordinateur : les navigateurs ne le jouent qu'après un clic.

## Comparaison

Reflet est une alternative à scrcpy, ScreenStream, Vysor, AirDroid Cast, ApowerMirror, LetsView et Mobile connecté (Phone Link) quand il s'agit seulement de **montrer** un téléphone sur un ordinateur. Ces outils n'ont pas tous le même but ; voici un résumé honnête, vérifié en décembre 2026.

| | Reflet | scrcpy | ScreenStream (modes navigateur) |
|---|---|---|---|
| Licence | GPL-3.0 | Apache-2.0 | MIT |
| Application sur le téléphone | Oui | Non | Oui |
| Programme sur l'ordinateur | Aucun, un navigateur | Oui | Aucun, un navigateur |
| Débogage USB | Inutile | Nécessaire, sauf en mode OTG | Inutile |
| Fonctionne sans internet | Oui | Oui | MJPEG : oui. WebRTC : non |
| Son du téléphone | Android 10 et plus | Android 11 et plus | MJPEG : non. WebRTC : oui |
| Contrôle du téléphone | Non | Oui | Non |
| Vision depuis un autre réseau | Non | Possible avec des réglages réseau | WebRTC : oui |
| Chiffré par l'outil | Non | Par ADB, selon la configuration | MJPEG : non. WebRTC : oui |

**Prenez un autre outil si** vous voulez piloter le téléphone au clavier et à la souris (scrcpy), ou partager avec quelqu'un qui est loin (ScreenStream en mode WebRTC). Vysor, AirDroid Cast, ApowerMirror, LetsView et Mobile connecté sont propriétaires et offrent des fonctions en plus, comme le contrôle ou le partage à distance, selon le produit et la formule.

## Construire l'application

Reflet n'est pas encore sur Google Play : pour l'instant, il faut le construire soi-même.

**Android Studio :** ouvrez ce dossier, attendez la synchronisation, puis Run.

**En ligne de commande :** il faut le JDK 17 ou plus récent et le SDK Android (plateforme 36).

```bash
git clone https://github.com/Hyppolite-DEDEKON/reflet.git
cd reflet
export ANDROID_HOME="$HOME/Android/Sdk"   # à adapter
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

**Sans le SDK Android (Ubuntu) :** `build-tools/build.sh SORTIE CLE.jks` construit un APK avec les seuls paquets Ubuntu, listés en tête du script. Il attend une clé de test dont le mot de passe est `android`. Le dossier `SORTIE` est effacé à chaque construction : donnez-lui un dossier à part.

## Fonctionnement

```
Téléphone                                                 Ordinateur (navigateur)
MediaProjection → MediaCodec (H.264) → LocalServer → WebSocket → fragments MP4 → <video>
Capture du son  → PCM 48 kHz stéréo  → LocalServer → WebSocket → Web Audio
```

1. Le téléphone ouvre un petit serveur HTTP et WebSocket sur son adresse locale (port tiré au hasard entre 7000 et 9999, différent à chaque partage).
2. L'encodeur H.264 matériel du téléphone compresse l'écran.
3. La page emballe le H.264 brut en MP4 fragmenté et le lit avec Media Source Extensions. WebCodecs serait plus simple, mais les navigateurs le réservent aux pages sécurisées, pas à une adresse locale en HTTP.
4. Quand un ordinateur ne suit plus, Reflet saute jusqu'à la prochaine image complète, pour que le retard ne s'accumule pas. En qualité auto, il réduit aussi le débit, puis le remonte.

Le rôle de chaque fichier est décrit dans le [README anglais](README.md#how-it-works).

## Sécurité et vie privée

- **Aucune image ne quitte le téléphone avant votre accord.** Chaque nouvelle demande affiche un nombre de 10 à 99 sur les deux appareils.
- Pas de serveur sur internet, pas de compte, pas de publicité, pas de mesure d'audience. La vidéo va directement du téléphone à l'ordinateur.
- Le serveur refuse les requêtes dont l'en-tête `Host` ou `Origin` ne correspond pas à son adresse, ce qui bloque les attaques venant d'autres sites.
- Après trois refus, un ordinateur est bloqué jusqu'au prochain partage.
- Masquer l'écran jette les images en attente d'envoi. Arrêter ferme le port et annule tous les accords.
- **La connexion est en HTTP simple : Reflet ne chiffre pas la vidéo.** Une personne sur le même réseau pourrait l'intercepter. Utilisez un réseau de confiance, pas un Wi-Fi public.

Vous avez trouvé une faille ? Écrivez à mehahippolyte@gmail.com plutôt que d'ouvrir un ticket public.

## Autorisations

| Autorisation | Raison |
|---|---|
| Capture d'écran | Demandée par Android à chaque partage |
| Micro (`RECORD_AUDIO`) | Android l'exige pour capter le son des applications. Reflet n'écoute jamais le micro. Vous pouvez refuser et partager sans le son |
| Notifications | Signaler les demandes et permettre d'arrêter le partage |
| Superposition (facultative) | Écran sombre, et réouverture de Reflet au déverrouillage |
| Ne pas déranger (facultative) | Masquer les notifications pendant le partage |
| Réseau, maintien en éveil, service au premier plan | Joindre l'ordinateur et garder le partage actif |

## Limites connues

- Lecture seule : l'ordinateur ne contrôle pas le téléphone.
- Réseau local uniquement, trois ordinateurs au maximum.
- Android 15 et plus coupe la capture au verrouillage. Les ordinateurs restent connectés 10 minutes ; au déverrouillage, Android redemande votre accord.
- Certaines applications bloquent la capture de leur image ou de leur son, par exemple celles des banques et du streaming.
- Quand les notifications sont masquées, Android garde les siennes dans le volet.
- Les tests automatiques utilisent Chrome. Les autres navigateurs récents compatibles avec Media Source Extensions et H.264 devraient convenir, sans test automatique.

## Dépannage

| Problème | À essayer |
|---|---|
| La page ne s'ouvre pas | Vérifiez que les deux appareils sont sur le même réseau, et tapez `http://` et le port. Les Wi-Fi invités ou publics isolent souvent les appareils : utilisez le point d'accès du téléphone |
| Image noire dans une application | Cette application bloque la capture. Reflet ne peut pas la contourner |
| Pas de son | Autorisez le micro, activez le son sur l'ordinateur et vérifiez que vous avez Android 10 ou plus. Certaines applications bloquent leur son |
| Image saccadée | Choisissez **Fluide**, rapprochez-vous de la box ou passez au Wi-Fi 5 GHz |
| « Ordinateur bloqué » | Trois demandes ont été refusées. Arrêtez le partage et relancez-le |

## Tests

Le serveur est en Java pur : il tourne aussi sur un ordinateur, avec une vidéo en boucle à la place du téléphone. Le test ouvre la page dans Chrome et vérifie l'accord, la lecture, la rotation, la pause, le masquage, le son, le verrouillage, la reconnexion et les refus. Il faut Java, Chrome, Playwright pour Python et deux vidéos H.264 Annex B avec un délimiteur AUD par image : une en portrait (886 × 1920) et une en paysage (1600 × 720).

```bash
mkdir -p classes
javac -encoding UTF-8 -d classes app/src/main/java/app/reflet/partage/core/LocalServer.java test/ServerHarness.java
python3 test/browser_test.py classes portrait.h264 paysage.h264
```

## Contribuer

Signalements, traductions et propositions de code sont les bienvenus, en français ou en anglais.

- Pour un problème, indiquez le modèle du téléphone, la version d'Android, le navigateur et les étapes pour le reproduire.
- Les textes de l'application sont dans `app/src/main/res/values*/strings.xml`, ceux de la page dans `TEXTS`, au début de `assets/viewer.js`. L'espagnol et le portugais gagneraient à être relus par une personne dont c'est la langue.
- Gardez l'application sans bibliothèque externe, sans traceur et sans serveur distant.

## Licence

Copyright © 2026 Dèdékon Hyppolite Meha ([Evr'Arts Studio](https://evrarts.didavie.net)).

Reflet est un logiciel libre sous [licence publique générale GNU v3.0](LICENSE) : vous pouvez l'utiliser, l'étudier, le modifier et le partager. Si vous distribuez une version modifiée, vous devez en publier le code sous la même licence.

La police Schibsted Grotesk est sous [licence SIL Open Font](app/src/main/assets/fonts/OFL.txt). scrcpy, ScreenStream, Vysor, AirDroid, ApowerMirror, LetsView et Mobile connecté appartiennent à leurs propriétaires respectifs ; Reflet ne leur est pas affilié.
