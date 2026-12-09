# Parcours Android de GeoSylva

Référence de navigation de la version de construction 3.0.0, au commit
`3c57225a5331c32af856253a7e8372a03e6e8272`. Le premier lancement hors ligne
jusqu’à l’accueil Technicien a été observé sur Android 16 en émulateur.

## Premier lancement

```mermaid
flowchart LR
    metier["Choix du métier"] --> compte["Bienvenue"]
    compte -->|Continuer hors ligne| autorisations["Autorisations Android"]
    compte -->|Session ouverte| packs["Packs facultatifs"]
    packs --> autorisations
    autorisations --> accueil["Accueil selon le métier"]
```

Le choix est conservé dans les préférences du téléphone. Une installation déjà
configurée ouvre directement l’accueil. Modifier le métier reste possible dans
Réglages. Le choix détermine les entrées visibles du parcours. Les autorisations
sur les données sont vérifiées séparément.
[Démarrage](../../app/src/main/java/com/forestry/counter/presentation/navigation/ForestryNavigation.kt) · [Réglages](../../app/src/main/java/com/forestry/counter/presentation/navigation/SettingsNavGraph.kt)

## Parcours Technicien

```mermaid
flowchart LR
    accueil["Accueil"] --> explorer["Explorer"]
    explorer --> forets["Forêts"]
    forets --> gestion["Gestion de la forêt"]
    gestion --> placettes["Placettes de la parcelle"]
    placettes --> releve["Fiche de la placette"]
    gestion --> synthese["Synthèse de la forêt"]
```

La gestion de la forêt donne aussi accès à la carte et aux actions du dossier.
Une méthode de cubage doit être qualifiée pour produire un résultat utilisable.
[Navigation des forêts et des placettes](../../app/src/main/java/com/forestry/counter/presentation/navigation/ForestryFlowNavGraph.kt) · [Accès depuis la forêt](../../app/src/main/java/com/forestry/counter/presentation/navigation/ForestDetailNavGraph.kt)

### Revue avec le Fondateur — 9 décembre 2026

| Écran | Décision ou étape de revue | Version de départ |
| --- | --- | --- |
| Choix du métier | Maquette V2 validée, thème clair | [Capture](../assets/captures/3.0/choix-du-metier.png) |
| Bienvenue / connexion | Écran actuel retenu, vidéo à refaire ultérieurement | [Capture](../assets/captures/3.0/bienvenue.png) |
| Accueil Technicien | Écran actuel retenu | [Capture](../assets/captures/3.0/accueil-technicien.png) |
| Explorer | [Maquette V2 validée](../maquettes/demarrage/README.md#explorer-technicien) | [Capture](../assets/captures/3.0/explorer-technicien.png) |
| Forêts | [Maquette V1 validée](../maquettes/technicien/README.md#forêts), avec fond déterminé par le département le plus représenté | [Liste de trois dossiers](../assets/captures/3.0/forets-technicien-trois-dossiers.png) · [Liste vide](../assets/captures/3.0/forets-technicien.png) |
| Ajouter une forêt | [Maquette V2 validée](../maquettes/technicien/README.md#ajouter-une-forêt), intégration Android en cours de recette | [Capture 3.0.0](../assets/captures/3.0/ajouter-une-foret-technicien.png) |
| Gestion d’une forêt, parcelles, placettes, relevés, diagnostics et carte | Écrans à présenter au fil du parcours et à valider individuellement | APK 3.0.0 |
| Comptage et ajout d’essence | Raccourcis nommés au-dessus des classes, astuce mémorisée après fermeture, sélecteur illustré | APK 3.0.0 |
| Synthèse | Conception dédiée après la revue des autres interfaces Technicien | Synthèse actuelle à présenter |

La revue suit un écran à la fois. Dès que le Fondateur valide une maquette, le
lot inclut son intégration Android, une démonstration de la version installée
et les retouches retenues avant de passer à l’écran suivant.

Le sélecteur d’essences intègre en local 103 vignettes Pl@ntNet sur les 106
entrées du catalogue. Le bouton d’information affiche l’auteur, la licence et
le lien vers l’observation. Les photos conservent leur licence indiquée dans
[l’index des crédits](../../app/src/main/assets/photos-essences/index.json).
Le pin noir d’Autriche, le pin laricio de Corse et le pin de Salzmann
attendent une photo dont l’identification précise est confirmée.

La vidéo de connexion fera l’objet d’un lot dédié. Higgsfield est une piste
proposée par le Fondateur. Pour le jalon Technicien du 31 décembre, la recette
cible les profils public et privé. Le parcours doit être vérifié sur téléphone
avec conservation des données locales, reprise hors ligne, calculs et exports.
La qualification du back-end doit couvrir les accès entre comptes,
la synchronisation du périmètre retenu et la restauration des données de test.
La bêta suit ces vérifications.

## Parcours Conducteur de travaux

```mermaid
flowchart LR
    accueil["Accueil du Conducteur"] --> chantiers["Chantiers"]
    chantiers --> dossier["Dossier du chantier"]
    dossier --> carnet["Carnet du chantier"]
    dossier --> bois["Bois associés"]
    dossier --> receptions["Réceptions"]
```

Le dossier conserve le contexte du chantier sélectionné lorsqu’il ouvre le
carnet ou les réceptions. La fiche du bois retenue reste à raccorder.
[Dossier du chantier](../../app/src/main/java/com/forestry/counter/presentation/screens/field/WorksitesScreen.kt) · [Suivi des raccordements](SUIVI_INTEGRATION_MAQUETTES.md)

Le [catalogue des maquettes](../maquettes/README.md) documente les décisions
visuelles. Le [schéma de conception historique](../UI_NAVIGATION_MAP.md)
documente les parcours envisagés dans la spécification 3.0 v0.8.0.
