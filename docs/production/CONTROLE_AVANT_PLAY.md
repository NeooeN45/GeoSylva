# Contrôles de GeoSylva avant Google Play

Ces contrôles s’exécutent à la racine du dépôt avec Python 3, le JDK 17 et [bundletool](https://developer.android.com/tools/bundletool). Ils ne signent ni ne transmettent de fichier. La procédure complète les [essais Android 16](../developpement/ANDROID_16.md).

## 1. Vérifier la construction locale

```sh
./gradlew testDebugUnitTest testReleaseUnitTest :capsule-verifier:test :app:lintDebug
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease :app:bundleRelease
python -B -m unittest discover -s tools/verification -v
python -B tools/verification/verifier_publication.py app/build/outputs/bundle/release/app-release.aab --bundletool /chemin/bundletool.jar --preparation
```

Sous Windows, utiliser `gradlew.bat`. Le mode préparation accepte un bundle non signé. Il contrôle le manifeste réellement livré, la cible, les permissions, les services privés de localisation, les bibliothèques et la configuration 16 Ko. Les deux notices doivent correspondre à la ressource empaquetée. Le contrôle des images compare les empreintes des fichiers avec le catalogue. Une concordance ne prouve ni le droit d’exploitation ni la version de licence.

La CI contrôle l’empreinte de [bundletool 1.18.2](https://github.com/google/bundletool/releases/tag/1.18.2) avant utilisation. Le manifeste compilé exprime le type [localisation de ServiceInfo](https://developer.android.com/reference/android/content/pm/ServiceInfo#FOREGROUND_SERVICE_TYPE_LOCATION) sous la forme `0x00000008`. Une nouvelle autorisation ou un type de service supplémentaire doit déclencher une revue de son usage et des déclarations avant sa prise en compte dans le vérificateur.

La variante sans serveur de comptes doit fonctionner sans identifiants. Tester le changement de compte, la suppression distante et la synchronisation séparément lorsque le serveur est configuré. Ne jamais déposer un jeton, une clé, un dossier d’utilisateur ou une capture contenant des coordonnées privées dans le dépôt.

Les tests de signature créent deux certificats jetables et des fichiers JAR fictifs dans un répertoire temporaire. Ils vérifient l’acceptation d’une archive signée par le certificat attendu et le rejet d’un certificat différent, d’une signature de débogage et d’une archive non signée ou partiellement signée. Ils ne sollicitent aucun secret du développeur.

## 2. Vérifier la livraison signée

Relever le plus grand code de version utilisé sur les pistes de la console et l’empreinte publique SHA-256 du **certificat d’importation** attendu. Utiliser zéro uniquement pour une nouvelle application dont aucune version n’a été importée. La valeur de référence doit provenir d’une source indépendante du fichier contrôlé. Utiliser la configuration de signature locale déjà prévue par Gradle, puis recompiler et passer en mode strict.

```sh
python -B tools/verification/verifier_publication.py chemin/vers/candidat.aab --bundletool /chemin/bundletool.jar --dernier-code "$DERNIER_CODE" --certificat-import "$EMPREINTE_PUBLIQUE"
```

La vérification JAR du JDK lit les entrées jusqu’au bout, contrôle la présence du signataire, le certificat, sa validité et son empreinte. Une clé de débogage ne convient pas à l’importation. Cette commande locale ne consulte pas Play Console. Elle ne confirme ni l’acceptation du numéro par Google ni la garde des clés. [Signature d’applications Android](https://developer.android.com/studio/publish/app-signing?hl=fr).

## 3. Contrôles fonctionnels

- Installer depuis les morceaux du bundle prévus pour un appareil anglophone, puis activer le mode avion et choisir le français. Contrôler le choix de métier, la notice et le bouton de poursuite locale. Tester aussi le passage inverse. Les deux langues de GeoSylva sont livrées ensemble. Sans ce réglage, le français pouvait rester indisponible sur un appareil configuré en anglais. [Configuration du module de base](https://developer.android.com/guide/app-bundle/configure-base) et [filtrage des traductions des bibliothèques](https://developer.android.com/reference/tools/gradle-api/8.11/com/android/build/api/dsl/ApplicationAndroidResources#localeFilters()).

- Ouvrir un dossier sans géométrie, avec et sans pack. Le libellé privé ne doit pas servir de recherche distante. Vérifier ensuite une recherche publique volontaire.
- Joindre une photo dans le carnet par le sélecteur système et revenir après annulation. Aucun accès global à la galerie ne doit être demandé. [Autorisations photo](https://support.google.com/googleplay/android-developer/answer/14115180?hl=fr).
- Rouvrir une séance de martelage active avec permission GPS déjà accordée. Le tracé doit rester arrêté. Démarrer, arrêter, rouvrir, redémarrer puis mettre la séance en pause. Vérifier aussi refus, perte de permission, notification, changement de dossier, écran éteint et reprise. Documenter séparément les tracés de la carte et du martelage. [Services de premier plan](https://support.google.com/googleplay/android-developer/answer/13392821?hl=fr).
- Revoir les transmissions du SDK cartographique, la confidentialité, l’effacement et la fiche sur l’artefact destiné aux essais. Contrôler les droits de chaque média, le contact d’assistance et la page web publique avant toute publication.
- Garder les essais sur émulateur, ceux sur appareil physique et l’installation depuis une piste Google Play comme trois résultats distincts.
