# Utiliser les méthodes de cubage complémentaires sur Android

| Champ | Valeur |
|---|---|
| Identifiant | GeoSylva · Cubage complémentaire |
| Version | 1.0.0 |
| Statut | Draft |
| Date | 2026-12-13 |
| Auteur | Codex, à la demande du Fondateur |

## 1. Choisir le mode de calcul

Dans **Synthèse → Cubage → Autres méthodes**, choisir une fiche. La même entrée est disponible au bas de l’onglet du volume confirmé. Une simulation reste locale à la fiche. La quitter ne modifie aucun choix enregistré. Pour rouvrir un calcul complémentaire, il faut ressaisir ses paramètres.

- **Mon relevé** reprend les tiges de la parcelle, de la placette et de la session en cours de consultation. Confirmer les diamètres à 1,30 m. Pour un aménagement, vérifier le rattachement effectif à la forêt concernée. Pour un tarif Douglas individuel, vérifier la hauteur totale de chaque tige.
- **Saisie manuelle** concerne un cas indépendant. Cette option sert par exemple à cuber une grume ou à vérifier un Douglas isolé dans un mélange. Une fiche manuelle ne complète pas les tiges manquantes d’un lot.
- **Modifier les paramètres** permet de recalculer le même cas. Le retour à la liste écarte le calcul précédent. Les valeurs d’un mode ne sont jamais réutilisées dans l’autre.

Les deux séries Schaeffer de diamètre restent disponibles dans le [sélecteur par famille](CUBAGE_GROUPES_2026-12-13.md). Les fiches ci-dessous n’alimentent pas le volume confirmé, la vente, les PDF, les préférences Schaeffer ni les archives V4/V5.

## 2. Repères de contrôle

D est le diamètre et C la circonférence, exprimés en cm et mesurés à 1,30 m. H est la hauteur totale individuelle, Ho la hauteur dominante du peuplement. Les hauteurs et longueurs sont exprimées en m. Les valeurs de contrôle sont arrondies après le calcul.

| Fiche | Cas de contrôle | Résultat | Mode admis |
|---|---|---:|---|
| Algan, classes concordantes | D40, n° 9 | 1,300 m³ | Relevé ou saisie |
| Algan, Lobsann | Feuillu, D20, table locale n° 12 | 0,250 m³ | Relevé ou saisie |
| Algan, Reichshoffen | Résineux, D100, table historique n° 11 | 11,000 m³ | Relevé ou saisie |
| Schaeffer rapide en tour | Classe mesurée C130, n° 9 | 1,386 m³ | Saisie |
| Schaeffer lent en tour | Classe mesurée C130, n° 9 | 1,422 m³ | Saisie |
| Douglas en futaie régulière | France, D40, Ho 28 | 1,404 m³ | Relevé ou saisie |
| Douglas individuel | France, D40, H 20 | 1,025 m³ | Relevé ou saisie |
| Coefficient de forme | Sur écorce, D70, découpe 28, facteur 0,5 | 5,388 m³ | Saisie |
| Mesure de décroissance | C170, mi-longueur 125 cm, longueur 20 | 5,000 cm/m | Saisie |
| Volume par décroissance | C170, longueur 10, décroissance 5 cm/m | 1,790 m³ | Saisie |
| EMERGE complet | Chêne sessile, C90, H 25 | 0,951 m³ | Saisie |
| EMERGE simplifié ONF | Chêne sessile, C90, H 25 | 0,918 m³ | Saisie |
| Label bas-carbone, équation 31 | C90, H 25, formule imprimée sans correction | 0,799 m³ | Saisie |
| Schumacher-Hall | Ajustement publié de Puebla, Pinus ayacahuite, D30, H 25 | 0,810 m³ | Saisie documentée |
| Collines alsaciennes, hauteur | Chêne sessile, 20 m²/ha, hauteur moyenne 25 | 227,000 m³/ha | Saisie |
| Collines alsaciennes, catégories | Schaeffer lent n° 10, surfaces 5, 9, 8 et 4 m²/ha | 284,240 m³/ha | Saisie |
| Huber | Longueur 5,70, tour médian 99 cm | 0,445 m³ | Saisie |
| Smalian | Même longueur, tours des extrémités 129 et 89 cm | 0,557 m³ | Saisie |
| Newton | Même longueur, tours 129, 99 et 89 cm | 0,482 m³ | Saisie |
| Pile rectangulaire | Protocole Manitoba, 4 × 2,60 × 2,50 | 26,000 m³ apparents | Saisie |
| Chaudé n° 16, extrait | Douglas sur écorce, fin bout 18 cm, D70, découpe 28 | 5,353 m³ | Douze couples publiés |

## 3. Limites et refus

- **Algan.** Le tarif commun exclut dix cases où les éditions divergent. Les deux tables ONF sont distinctes. Lobsann accepte les feuillus au n° 12. Reichshoffen emploie le n° 13 pour les feuillus et le n° 11 pour les résineux dans l’édition 2006–2025. En mode relevé, une commune renseignée et incompatible bloque l’essai. L’absence de code communal impose de vérifier soi-même le rattachement. La commune seule ne prouve pas l’appartenance à l’aménagement.
- **Relevé.** Une seule tige hors domaine invalide le total. Le résultat correspond à la somme des tiges observées. Les sous-totaux affichés par essence sont arrondis séparément. Un chêne et un pin ne peuvent pas être additionnés dans un même total Douglas. Une classe de diamètre ne permet pas de retrouver la circonférence initialement mesurée.
- **Hauteurs.** Le tarif Douglas estime le bois fort à la découpe de 7 cm. La hauteur de découpe du calcul par facteur de forme est une autre mesure. Une modification de l’écorce ou de cette hauteur impose de renseigner le facteur à nouveau. Les contrôles de saisie de GeoSylva sont distincts des plages publiées. Pour les méthodes concernées, une mesure de hauteur dépassant 65 m ou un diamètre dépassant 300 cm demande une vérification hors application.
- **Arbre entier.** Les trois équations de volume aérien n’ont pas la même correction. La fiche signale l’absence de vérification des plages individuelles. Aucun calcul de crédits carbone. Pour Schumacher-Hall, renseigner l’ajustement multiplicatif, sa source, ses limites, l’essence et le territoire. Le cas mexicain est un témoin de calcul. Il n’existe aucun coefficient français par défaut.
- **Peuplement.** Les surfaces terrières par catégorie excluent les perches. Un zéro explicite est requis en l’absence d’une catégorie. L’utilisateur vérifie le territoire d’application et le protocole d’échantillonnage. Le résultat par hectare ne s’ajoute pas aux volumes de tiges.
- **Réception.** Les tours ou diamètres des grumes sont saisis en cm avec une même convention d’écorce. Modifier la convention ou le type de mesure efface les sections. Les trois résultats géométriques n’engagent pas une réception contractuelle. Une pile inclut les vides. Aucun coefficient d’empilage implicite.

## 4. Reproduction et sources

[Qualification des formules, tables, éditions et sources primaires](QUALIFICATION_CUBAGE_2026-12-13.md). Le cas de décroissance suit la convention de la [fiche 26 du CNPF](https://ifc.cnpf.fr/sites/socle/files/cnpf-old/498015_volume_pied_1.pdf#page=3). L’affectation des tarifs locaux s’appuie sur les documents ONF de [Lobsann](https://www.onf.fr/%2B%2Bamgt%2B%2BA019090F/%2B%2Bzfiles%2B%2B6ced0733#page=67) et de [Reichshoffen](https://www.onf.fr/%2B%2Bamgt%2B%2BA003970R/%2B%2Bzfiles%2B%2BPRD%3A58a0cc75#page=85). Pour les contrôles de commune, voir les fiches INSEE de [Lobsann](https://www.insee.fr/fr/metadonnees/geographie/commune/67271-lobsann) et de [Reichshoffen](https://www.insee.fr/fr/metadonnees/geographie/commune/67388-reichshoffen).

Les trois méthodes de cubage des grumes sont appliquées à la même pièce du [tableau 6.6 de la FAO](https://www.fao.org/4/x6831f/X6831f16.htm). On conserve π en double précision. Le document FAO fournit des valeurs en cm³ compatibles avec 22/7. L’exemple de coefficient de forme du CNPF affiche 5,385 m³ avec un calcul compatible avec π = 3,14.

- Tests Kotlin avec `./gradlew :app:testDebugUnitTest --tests '*AdditionalCubageTest'`.
- Tests des fiches sur une cible Android de test avec `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.forestry.counter.ui.AdditionalCubageUiTest`.
- Les essais vérifient le calcul, les conditions d’entrée et les arrondis. Une calibration exige des lots indépendants avec contrôles par essence, station, classe et découpe.

Les 1 893 vérifications de transmission des paramètres de `AdditionalCubageTest` se répartissent ainsi. Les coordonnées exclues doivent produire un refus. Les valeurs de référence relues dans les publications et les empreintes des éditions se trouvent dans `StandingReferenceTest` et `HeightVolumeEvidenceTest`.

| Vérification des correspondances entre formulaire et moteur | Combinaisons |
|---|---:|
| Deux séries Schaeffer de tour, 26 classes et 20 numéros | 1 040 |
| Algan commun, 17 classes et 20 numéros | 340 |
| Algan local, 24 classes de Lobsann et deux séries de 22 à Reichshoffen | 68 |
| Collines alsaciennes, 19 lignes de hauteur et 7 hauteurs | 133 |
| Collines alsaciennes, 4 catégories, 3 séries et 20 numéros | 240 |
| EMERGE complet et simplifié ONF, 30 lignes par formule | 60 |
| Chaudé n° 16, couples de contrôle publiés | 12 |

Un essai de grume représente une seule pièce par opération. Les contrôles de la somme des cinq pièces FAO portent sur le cumul des valeurs non arrondies. Seul l’affichage final passe à trois décimales pour les cas de référence.

## 5. Historique

Le 13 décembre 2026, ajout des fiches complémentaires et des contrôles de saisie sur le sélecteur validé.
