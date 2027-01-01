# Android 16 et pages de 16 Ko

Le projet compile les quatre modules Android avec le SDK 36. GeoSylva et l’application de prévisualisation cartographique ciblent l’API 36. GeoSylva conserve l’API minimale 26. Cette migration ne change ni l’identifiant de l’application, ni les calculs, ni le schéma Room 51.

## Construire

Utiliser le JDK 17, la plateforme Android 36 et le wrapper du dépôt. Le projet utilise le plugin Android Gradle 8.11.1 et Gradle 8.14.3. La somme SHA-256 de la distribution est fixée dans le wrapper. Sous Windows, remplacer `./gradlew` par `.\gradlew.bat`.

```sh
./gradlew assembleDebug :app:assembleDebugAndroidTest
./gradlew testDebugUnitTest testReleaseUnitTest :capsule-verifier:test
./gradlew :app:assembleRelease :app:bundleRelease
```

Sans configuration de signature de livraison, le bundle produit sert aux contrôles. Ne pas publier les APK de test.

## Bibliothèques natives

- CameraX 1.4.2 fournit les fonctions de conversion du viseur et de traitement des images.
- Le pilote `net.zetetic:sqlcipher-android:4.22.0` remplace `android-database-sqlcipher:4.5.4`. GeoSylva passe par l’interface SupportSQLite de Room. L’application fournit les versions de Kotlin et SQLite de cet ensemble. Le pilote Kotlin multiplateforme optionnel de SQLCipher n’est pas utilisé.
- La fabrique de la base conserve une copie privée de la clé pour les ouvertures différées et les lectures simultanées du journal WAL. La fermeture efface la copie. Le traitement des erreurs préserve le fichier d’origine. Une erreur d’ouverture ne justifie jamais la suppression des données.
- Le plugin Android assure l’alignement dans le fichier installable. La seule vérification des segments d’une bibliothèque ne couvre pas cet empaquetage.
- L’APK d’instrumentation est installé séparément. La dépendance Android inutilisée de MockK 1.13.10 embarquait un agent natif aligné sur 4 Ko. Seuls les tests JVM utilisent MockK. La CI contrôle aussi l’APK d’instrumentation dès qu’il contient du code natif.

## Contrôler les livrables

Depuis la racine du dépôt, avec Python 3, les outils de compilation Android et [bundletool](https://developer.android.com/tools/bundletool).

```sh
python -B -m unittest discover -s tools/verification -v
python -B tools/verification/verifier_pages_android.py app/build/outputs/apk/debug/app-debug.apk app/build/outputs/bundle/release/app-release.aab
zipalign -c -P 16 -v 4 app/build/outputs/apk/debug/app-debug.apk
bundletool validate --bundle=app/build/outputs/bundle/release/app-release.aab
bundletool dump config --bundle=app/build/outputs/bundle/release/app-release.aab
```

Attendre zéro échec pour les segments ELF sur ARM64 et x86-64 et pour les bibliothèques non compressées des APK. Dans le bundle, contrôler `PAGE_ALIGNMENT_16K` puis vérifier également les APK générés par bundletool. Le décalage d’un fichier interne dans le bundle ne prédit pas celui de l’APK installé.

## Recette sur appareils isolés

1. Vérifier la taille de page avec `adb shell getconf PAGE_SIZE`. Contrôler séparément 4096 et 16384. L’API du système ne suffit pas pour conclure.
2. Sur 4 Ko, créer des données fictives avec la version précédente, mettre à jour avec la même signature et relire le dossier. Garder les données et le magasin de clés intacts entre les deux versions.
3. Sur 16 Ko, installer l’application et ses tests. Exécuter les migrations Room, la reprise après interruption, les lectures simultanées et les essais du viseur. Pour `CameraXCompatibilityTest`, utiliser un appareil de recette équipé d’une caméra arrière et accorder au préalable l’autorisation. Un test ignoré ne prouve rien sur la conversion d’image.
4. Essayer aussi une installation issue du bundle optimisé. Avant diffusion, compléter par des essais sur le terrain avec un téléphone ARM64 et ses vrais capteurs.

Références — [Guide Android sur les pages de 16 Ko](https://developer.android.com/guide/practices/page-sizes), [versions de CameraX](https://developer.android.com/jetpack/androidx/releases/camera) et [pilote SQLCipher pour Android](https://github.com/sqlcipher/sqlcipher-android).
