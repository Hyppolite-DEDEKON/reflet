# Reflet, prototype Android 0.1

Affiche l'écran du téléphone dans le navigateur d'un ordinateur du même réseau. Aucune bibliothèque externe, aucun serveur.

- `core/LocalServer.java` : serveur HTTP et WebSocket, accords, reprise, limites. Java pur.
- `ScreenEncoder.java` : capture et H.264 matériel. `SoundCapture.java` : son des apps (Android 10+).
- `ShareService.java` : partage en cours et notifications. `MainActivity.java` : écrans. `Scene.java` : le motif animé (téléphone à gauche, ordinateur à droite).
- Langues : `res/values*/strings.xml` pour l’application, `TEXTS` au début de `assets/viewer.js` pour la page. Anglais par défaut, français, espagnol, portugais.
- `assets/viewer.html` et `viewer.js` : page ouverte sur l'ordinateur.

## Construire

Android Studio : ouvrir ce dossier, puis Run. Sans Android Studio, sous Ubuntu : `build-tools/build.sh SORTIE CLE.jks` (paquets listés en tête du script).

## Tester le serveur et la page sur un ordinateur

Il faut Java, ffmpeg, Chrome et Playwright pour Python. Les vidéos sont du H.264 Annex B avec un délimiteur AUD par image.

    javac -encoding UTF-8 -d classes app/src/main/java/app/reflet/partage/core/LocalServer.java test/ServerHarness.java
    python3 test/browser_test.py classes portrait.h264 paysage.h264

## Limites connues

- La page est en HTTP : la vidéo n'est pas chiffrée par l'app. À utiliser sur un réseau de confiance.
- Android 15 et plus coupe la capture au verrouillage. Les ordinateurs restent connectés 10 minutes ; au déverrouillage, Reflet affiche la demande d'accord qu'Android impose à chaque reprise (ou une notification, sans l'autorisation « Superposition » donnée pour l'écran sombre).
- « Masquer les notifications » active une règle « Ne pas déranger » pendant la capture (`Quiet.java`). Android laisse dans le volet les notifications du système.
- Trois ordinateurs au maximum. Pas de partage hors du réseau local.
- Police Schibsted Grotesk sous licence OFL (`assets/fonts/OFL.txt`).
