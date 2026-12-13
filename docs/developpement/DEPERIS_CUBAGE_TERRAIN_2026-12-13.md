# DEPERIS et cubage · Recette du 13 décembre 2026

Les deux parcours se testent séparément avec un compte d’essai ou en local, dans une forêt de démonstration. Ne pas ajouter de fausses observations à un dossier de production. Les [maquettes de la notation, du bilan et de la carte](../maquettes/technicien/README.md#deperis) sont archivées avec leurs empreintes.

## Visite sanitaire

1. Dans **Explorer → Diagnostics**, choisir une forêt, une parcelle et une placette. Ouvrir **Dépérissement · DEPERIS**. La création d’un inventaire ou d’un martelage n’est jamais nécessaire.
2. Choisir un repère puis une essence. Toucher le bandeau de localisation au pied de l’arbre. Vérifier la précision GPS. Une photographie du houppier se prend ensuite avec le recul approprié. La position et la photo sont indépendantes.
3. Noter la mortalité des branches, puis le manque de ramification ou d’aiguilles. La seconde ligne dépend du groupe de l’essence. Utiliser **Barème** et les fiches du [Département de la santé des forêts](https://agriculture.gouv.fr/la-methode-deperis-comment-quantifier-et-mesurer-letat-de-sante-dune-foret-et-son-evolution). Vérifier que la saison et la visibilité du houppier fonctionnel permettent une observation valable.
4. Enregistrer et poursuivre. L’essence reste sélectionnée, le repère numérique avance et les notes, la photo et la position sont remises à zéro. Un repère en double bloque l’enregistrement.
5. Ouvrir **Voir la visite**, puis la carte. Vérifier que chaque arbre localisé possède un repère à sa propre position, que sa couleur correspond à sa classe et que sa fiche retrouve les notes d’origine. Un arbre sans GPS figure au bilan et au registre. L’absence de position ne lui attribue aucune coordonnée de substitution.
6. Revenir au bilan et contrôler les comptes. La part dégradée utilise D, E et F parmi les vivants notés. Le sous-total E et F est inclus dans ce chiffre. Les morts sont comptés séparément. Si aucun arbre vivant n’est noté, la proportion est indéterminée.
7. Appuyer sur **Clôturer et générer le PDF** puis confirmer. Android propose la destination du fichier. Une annulation du choix de destination laisse les observations clôturées. Pour recréer le PDF, ouvrir le bilan clôturé dans **Historique** puis **Exporter le PDF**.
8. Ouvrir une nouvelle visite. Si l’opérateur reconnaît avec certitude le même sujet vivant, il peut confirmer la correspondance par repère et essence. La seule proximité GPS ne crée aucun lien.

### Cas attendus

| Repère | Essence | MB | MR ou MA | GPS | Résultat |
|---|---|---:|---|---|---|
| A01 | Chêne sessile | 2 | MR 2 | Position de test | D, marqueur et fiche |
| A02 | Chêne sessile | 1 | MR 1 | Absent | B, présent dans le registre |
| B01, autre visite | Pin maritime | 5 | MA 5 | Facultatif | Mort, confirmation requise |

Pour A01 et A02 seuls, contrôler 2 observés, 2 vivants, 0 mort, 1 localisé et 50,0 % de dégradés. Les heures du PDF utilisent le fuseau de Paris. L’affichage mobile suit l’appareil.

Le PDF récapitule la visite, les classes et les essences. Son registre indique les repères, heures, notes et précisions des positions. Un croquis peut accompagner les points suffisamment distincts d’une visite locale lorsque la table des essences laisse la place nécessaire. Il ne restitue aucune limite cadastrale. Les coordonnées précises restent sensibles lors de la diffusion.

La grille de la version `DEPERIS_DSF_V1` est celle des fiches [Chêne sessile](https://agriculture.gouv.fr/telecharger/126316), [Pin maritime](https://agriculture.gouv.fr/telecharger/126330) et [Mélèze](https://agriculture.gouv.fr/telecharger/137736). Les résultats portent sur les arbres observés. L’application ne valide pas le plan d’échantillonnage et ne déduit pas de pronostic à partir des photos.

## Cubage par classes

Dans une session non clôturée sur une placette, consulter **Synthèse → Bois → Choisir un tarif**. Confirmer les classes de diamètre à 1,30 m et la série retenue au regard d’arbres témoins. Changer une entrée du relevé puis vérifier que la confirmation précédente perd sa validité. Une classe hors de la plage de 15 à 100 cm par pas de 5 invalide le calcul d’ensemble. Les archives restent inchangées.

| Relevé simulé | Série et numéro | Total attendu avant arrondi | Affichage |
|---|---|---:|---:|
| 2 alisiers blancs en classe 20, 3 chênes sessiles en classe 30 et 1 en classe 40 | Rapide 9 | 969/280 m³ | 3,461 m³ |
| 1 chêne sessile en classe 30 | Rapide 9 | 17/28 m³ | 0,607 m³ |

Ces témoins vérifient la formule et le mode d’arrondi. Le choix du numéro pour un peuplement donné reste une décision de terrain. Voir [Massenet, chapitre 6](https://jymassenet-foret.fr/cours/dendrometrie/Coursdendrometriepdf/DENDRO6-2007.pdf#page=18) et [l’annexe 7.1.5 de Cuzieu publiée par l’ONF](https://www.onf.fr/%2B%2Bamgt%2B%2BA011906X/%2B%2Bzfiles%2B%2B25d1e2b2#page=30).

## Contrôles de non-régression

- `DeperisTest`, `DeperisRoomTest` et `DeperisFieldTest` couvrent le classement, la persistance, le cloisonnement, les visites, la lecture des photos, les positions présentes ou absentes, la clôture et le rendu PDF. Le scénario de huit chênes de démonstration donne 37,5 % de dégradés.
- `GeographicSelectionFeaturesTest` vérifie le lien des repères aux identifiants. Tester visuellement les points sur un appareil prenant en charge le rendu Mapbox et disposant des ressources nécessaires.
- `SchaefferClassCubageTest`, `SynthesisReportTest` et `MartelagePlotSynthesisTest` couvrent les calculs et leurs conditions d’application.
- Avant bêta, éprouver l’ergonomie en plein jour, les GPS sous couvert, le mode avion, la reprise après interruption, la lecture sur téléphone, les fichiers de grande taille et les dossiers de référence d’un professionnel.
