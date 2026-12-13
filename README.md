# Apps

Android-App mit einer alphabetischen Übersicht aller installierten Apps und einer
Buchstabenleiste zum Wischen. Hintergrund: eigenes, weichgezeichnetes Bild (gewähltes Bild oder
Hintergrundbild mit Dateizugriff), sonst das System-Hintergrundbild ohne Weichzeichnung.
Auf breiten Bildschirmen (aufgeklapptes Fold, ab 600 dp) Raster statt Liste.

Build: GitHub Actions baut bei jedem Push auf `main` eine APK und hängt sie an ein Release.
Lokal: `./gradlew assembleRelease` (Android SDK mit Plattform 37 nötig).

Signatur: Ohne die Secrets `SIGNING_KEYSTORE_B64`, `SIGNING_STORE_PASSWORD`,
`SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD` wird mit einem wechselnden Debug-Schlüssel
signiert; Updates lassen sich dann nur nach Deinstallation installieren.
