# Conservation des maquettes de GeoSylva

Les fichiers image de ce dossier sont les originaux récupérés, dans leur format
d'origine, sans retouche. Ils servent de références visuelles seulement quand
leur identité et la décision du Fondateur sont établies. Un prompt, une trace de
génération ou une image uniquement visible dans une conversation ne suffit pas.

- [Manifeste des images](MANIFESTE_IMAGES.json) : identifiant, chemin, SHA-256,
  dimensions, provenance et décision sourcée.
- [Choix du métier](demarrage/README.md#choix-du-métier) présente la maquette retenue le
  19 novembre, sa variante précédente et le brief de génération.
- [Bienvenue](demarrage/README.md#bienvenue) donne la capture de l’écran
  retenu et l’historique des propositions.
- [Accueil Technicien](demarrage/README.md#accueil-technicien) donne la
  référence de la 3.0.0 retenue le 23 novembre et la proposition écartée.
  Le [fond par peuplement](technicien/README.md#accueil-technicien) validé le 18 décembre
  conserve cette disposition.
- [Explorer Technicien](demarrage/README.md#explorer-technicien) présente
  l’écran 3.0.0 et le compromis V2 validé le 9 décembre.
- [Forêts Technicien](technicien/README.md#forêts) présente la maquette
  validée et le choix du fond suivant le département dominant.
- [Liste des parcelles](technicien/README.md#liste-des-parcelles) présente la V1
  avec les outils de la forêt et la vignette de chaque parcelle.
- [Infos parcelle](technicien/README.md#infos-parcelle) conserve la V1 à trois onglets.
- [Détails de la forêt](technicien/README.md#détails-de-la-forêt) conserve les cinq onglets et les menus de la V1.
- [Relevé IBP](technicien/README.md#relevé-ibp) conserve les dix planches de la V2 en clair et en sombre.
- [Cartes hors ligne](technicien/README.md#cartes-hors-ligne) présente le choix des départements et la gestion des mises à jour.
- [Mode Cartes](technicien/README.md#mode-cartes) regroupe la carte de Lanmary, les couches du pack et les réglages de la légende.
- [Repères de placettes](technicien/README.md#repères-de-placettes) présente le choix de la teinte sur la carte et dans Apparence.
- [Ajouter une forêt](technicien/README.md#ajouter-une-forêt) présente la V2
  validée, la carte plein écran et le menu d’outils.
- [Choisir une parcelle](technicien/README.md#choisir-une-parcelle) conserve la
  V2 retenue pour le choix du contour sur la carte.
- [Évolution de la placette](technicien/README.md#évolution-de-la-placette)
  conserve la V1 retenue, ses deux thèmes et les fenêtres de la placette.
- [Diagnostics](technicien/README.md#diagnostics) conserve la V2 retenue,
  les deux thèmes et la fenêtre de sélection de la placette.
- [Bilan de récupération du 16 novembre](RECUPERATION_2026-11-16.md) : résultat,
  emplacements examinés, limites et suites proposées.
- [Originaux de travail introuvables](MAQUETTES_INTROUVABLES_2026-11-16.csv) :
  une ligne par référence manquante, métier, état de codage et marche à suivre.
- [Repères historiques exclus du travail](HORS_TRAVAIL_INTROUVABLES_2026-11-16.csv) :
  dix autres images manquantes, sans les ajouter aux 107 références de travail.
- [Décompte maquette → écran](../developpement/DECOMPTE_MAQUETTES_ECRANS_2026-11-16.md)
  et [registre de preuves](../developpement/PREUVES_MAQUETTES_ECRANS_2026-11-16.json).

## Règle obligatoire pour une nouvelle maquette ou une modification

Dans **la même session**, avant de terminer :

1. Enregistrer les octets de l'image sous `docs/maquettes/<famille>/`, avec un
   nom dérivé de son identifiant. Garder le format d'origine. Une variante reçoit
   son propre identifiant et son fichier : ne pas écraser un original retenu.
2. Inscrire l'image au manifeste avec SHA-256, largeur, hauteur, source de
   récupération/création, date et statut (`retenue`, `remplacée`, `non finalisée`).
   Mettre à jour la référence du décompte et ses preuves dans le même lot.
3. Lier l'image à la décision du Fondateur : tour/élément ou décision versionnée,
   citation exacte et variante concernée. Si le choix est en attente, le dire et
   utiliser `non finalisée` ; ne jamais inventer une validation. Une référence
   visuelle retenue exige cette décision et un original effectivement conservé.
4. Contrôler le contenu visible et les métadonnées avant tout ajout au dépôt
   public. Signaler toute donnée personnelle, secret ou donnée réelle de client
   et garder le fichier concerné hors Git jusqu'au traitement explicite du cas.
   Ne pas retoucher un original en silence. Ne pas publier d'URL signée ni de jeton.
5. Exécuter le contrôle ci-dessous, committer sur une branche dédiée et pousser
   sur une branche distante avant la fin de session. Vérifier le SHA distant et
   effectuer aussi la sauvegarde distante datée prévue dans
   [REPRISE_AGENTS](../developpement/REPRISE_AGENTS.md#sauvegarde-obligatoire-à-la-fin-de-chaque-session).

**Une maquette qui n'existe que dans une conversation n'est pas une référence.**
Les 107 références de travail de l’audit du 16 novembre restent l’index
historique. Le registre comprend aussi la référence « Choix du métier »
retenue le 19 novembre. La conformité visuelle se vérifie sur les écrans
Android, en comparant les captures aux originaux.

## Ajouts après l’audit de novembre

Le 1er janvier 2027, les deux originaux du [menu Cartes V1](technicien/README.md#menu-cartes)
portent le registre à 153 références de travail. La décision concerne le menu de droite.

L’[annexe des validations](REGISTRE_COMPLEMENTS.json) accueille les nouvelles références sans réécrire l’état historique. Le 13 décembre 2026, les sept planches Technicien validées, dont le [catalogue et la synthèse](technicien/README.md#catalogue-et-synthèse-de-cubage), s’ajoutent aux 114 références de travail. Le contrôle automatique vérifie les deux listes ensemble. Les règles sur les doublons, les fichiers absents et les empreintes s’appliquent aux deux listes.

Le 14 décembre, la [planche Qualité et vente et Suivi du chantier](technicien/qualite-vente-chantier-v01.png) porte l’ensemble à 122 références. Une seule image est comptée pour les deux métiers.

Le 17 décembre, la [V1 de Parcelles](technicien/parcelles-v01.png) porte l’ensemble
à 123 références de travail.
Les deux présentations validées le même jour pour les [placettes](technicien/placettes-v02.png)
et le [relevé sur toute la parcelle](technicien/parcelle-entiere-v02.png)
portent le total à 125.
La [planche des fenêtres communes](technicien/menus-contextuels-v01.png), validée le 17 décembre 2026 pour tous les métiers, porte le total à 126 références.

Le 18 décembre, Infos parcelle, les packs départementaux, le mode Cartes et le
[fond de l’accueil Technicien](technicien/accueil-peuplement-v01.png)
portent le total à 130 références de travail.

Le 19 décembre, la [V1 des repères de placettes](technicien/reperes-placettes-v01.png)
porte le total à 131 références. Ses cinq vues complémentaires documentent la même décision.

## Contrôle automatique

Depuis la racine du dépôt, Python 3.10 ou plus récent, sans dépendance :

```sh
python3 -m unittest discover -s tools/tests -p 'test_check_mockup_images.py' -v
python3 tools/check_mockup_images.py
```

Le workflow [Conservation des maquettes](../../.github/workflows/maquettes.yml)
exécute ces commandes sur les changements concernés. Le contrôle lit toutes les
références de travail du registre : fichier présent, SHA-256 du manifeste,
dimensions de l'en-tête et cohérence du statut de présence. Les chemins sortant
de ce dossier, doublons et incohérences sont des erreurs bloquantes. Les fichiers
manquants sont listés avec métier et état de codage ; leur absence seule avertit
sans faire échouer la CI tant que le stock historique est incomplet.

Une fois les originaux complétés, ajouter `--strict` à la dernière commande du
workflow, dans une demande de fusion relue :

```sh
python3 tools/check_mockup_images.py --strict
```

Cette commande existe dès maintenant pour vérifier le manque ; elle sort `1`
tant qu'une image de travail manque. Ne pas retirer de référence, changer son
statut de travail ou abaisser un contrôle pour simuler un stock complet. Une
suppression ou un remplacement de référence exige une décision sourcée distincte.

Le contrôle de conservation ne détermine ni l'authenticité d'une décision, ni
l'absence de données sensibles, ni la conformité des écrans Android. Celle-ci
requiert une comparaison de captures avec l'original sur la version testée.
