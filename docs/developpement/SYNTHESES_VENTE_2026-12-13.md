# GeoSylva Technicien · Du volume à la vente

Version de travail du 13 décembre 2026. Les [planches retenues](../maquettes/technicien/README.md) présentent les quatre vues. Les documents de démonstration utilisent des tiges et des offres fictives.

## Choisir une essence sur le terrain

Toucher la carte sélectionne l’essence. La loupe ouvre la photo seule. Revenir de la loupe laisse le sélecteur ouvert. Le nom scientifique et la recherche facilitent la distinction de deux taxons proches. Les neuf planches IA embarquées illustrent des feuilles ou organes sur rameau en ambiance forestière. Le cadrage est comparable, l’échelle est libre. L’IA peut déformer un détail anatomique. Une vignette ne permet pas de confirmer une détermination.

Les 106 entrées du catalogue partagent 104 vignettes. Les deux appellations du tremble et du cormier partagent chacune leur illustration. Le [registre des photos](../../app/src/main/assets/photos-essences/index.json) associe 103 entrées à un auteur, une licence, un lien Pl@ntNet et une empreinte. Les clichés sont stockés localement. Pour le pin noir d’Autriche, le pin laricio et le pin de Salzmann, attendre un cliché attribué au bon taxon avant d’activer la loupe. Vérifier les conditions de réutilisation pour chaque fichier auprès de [Pl@ntNet](https://docs.plantnet.org/en/reference/data-and-image-licensing/).

## Confirmer le cubage à chaque consultation

Le technicien confirme un choix par famille présente. Le dernier choix et le défaut explicite sont distincts et propres au compte ou à l’espace local. La mesure à 1,30 m et la compatibilité des classes restent à confirmer. La synthèse d’un relevé sans tarif recevable reste consultable. Ne pas en déduire un volume nul.

Lire [la gestion des familles](CUBAGE_GROUPES_2026-12-13.md) et [la qualification des tarifs](VERIFICATION_TARIFS_TERRAIN_2026-12-13.md). Les classes Schaeffer rapide et lent sont disponibles pour les numéros 1 à 20, de 15 à 100 cm par pas de 5 cm. Le choix dépend de témoins locaux et de la découpe visée. Aucun numéro n’est universel pour une essence. Les 720 cellules vérifiées documentent la reproduction des tableaux à leur précision de publication. Les sept formules historiques restent écartées du calcul proposé.

Une nouvelle révision mixte conserve le détail par famille dans le format V5. Une simulation sur une révision déjà clôturée conserve l’original. Le contrôle Python indépendant relit les exports V4 et V5 localement. Il ne prouve ni la justesse des mesures, ni l’identité du signataire, ni l’acceptation d’un dossier par un serveur.

## Comparer les modes de vente

Le [CNPF Nouvelle-Aquitaine](https://nouvelle-aquitaine.cnpf.fr/gestion-durable-des-forets/coupes-et-travaux/la-vente-de-bois) distingue la présentation des bois, le règlement et la mise en concurrence. Le [guide technique régional, p. 32](https://nouvelle-aquitaine.cnpf.fr/sites/nouvelle-aquitaine/files/2025-01/Guide%20technique%20Sylviculture%20irr%C3%A9guli%C3%A8re%20en%20Nouvelle-Aquitaine%20-%202024_compressed.pdf#page=32) permet de croiser les deux premiers axes. Le contrat, l’appel d’offres ou le gré à gré restent du ressort des parties.

| Livraison | En bloc | À l’unité de produit |
|---|---|---|
| Sur pied | Montant global proposé pour le lot | Prix saisis par produit et qualité, selon les quantités attendues |
| Bord de route | Montant global, exploitation à déduire | Valorisation par produit, exploitation à déduire |

1. Dans **Volumes**, saisir les produits envisagés, la qualité et les m³ par essence. Laisser un solde non valorisé en cas de pertes prévisibles. Chaque essence doit être représentée et la somme par essence doit rester dans son cubage. Modifier la répartition invalide les prix à l’unité correspondants.
2. Dans **Vente**, choisir le mode puis renseigner l’origine, la référence et la date. Distinguer une hypothèse d’une offre réelle. Saisir un total en bloc ou un prix en €/m³ pour chaque ligne. Les prix à la tonne ou au stère ne sont jamais transformés automatiquement en prix au m³.
3. Renseigner les honoraires et les autres frais. Pour les bois livrés bord de route, renseigner aussi les coûts d’exploitation. Saisir 0 si le montant est réellement nul. Une case vide, une date future ou une répartition incompatible suspend le calcul.
4. Le montant brut unitaire additionne les produits quantité × prix arrondis au centime par ligne. Le net vendeur HT déduit les frais saisis avant fiscalité. Une perte reste visible. Comparer à périmètre et qualité équivalents, en vérifiant le solde de bois non réparti et les conditions de réception.
5. Exporter le comparatif avant de quitter la simulation, de changer de tarif ou de clôturer. Les prix, les frais et les qualités simulés sont temporaires. Les observations et le diagnostic sanitaire restent indépendants.

### Cas fictif reproductible

Dix chênes sessiles de classe 40 au rapide 8 donnent 12,000 m³. Dix pins maritimes de classe 30 au lent 10 donnent 7,500 m³. La somme atteint **19,500 m³**. Les trois lignes de vente portent respectivement sur 8,400 m³ de chêne B, 3,600 m³ de chêne C et 7,500 m³ de pin B.

| Hypothèse HT | Prix | Brut | Exploitation | Honoraires | Autres frais | Net |
|---|---|---:|---:|---:|---:|---:|
| Sur pied en bloc | 1 480 € | 1 480 € | À la charge de l’acheteur | 90 € | 0 € | 1 390 € |
| Sur pied à l’unité | 120, 70 et 32 €/m³ | 1 500 € | À la charge de l’acheteur | 90 € | 0 € | 1 410 € |
| Bord de route à l’unité | 160, 110 et 60 €/m³ | 2 190 € | 546 € | 90 € | 0 € | 1 554 € |
| Bord de route en bloc | Offre absente | — | — | — | — | À compléter |

La réception peut changer les quantités payées. Le [CNPF, fiche 21](https://ifc.cnpf.fr/sites/ifc/files/2024-03/Fiche%20Gestion%2021%20-%20Estimer%20et%20Vendre%20ses%20Bois.pdf#page=2) distingue l’estimation des arbres sur pied des mesures des grumes façonnées.

## Repères départementaux hors connexion

Le [catalogue embarqué](../../app/src/main/assets/packs/wood-market-v1.json) référence l’empreinte des contours administratifs IGN. La commune ou à défaut le département enregistré détermine le territoire. Une contradiction bloque l’association. Seule la Dordogne possède un bulletin dans cette édition. Ses cinq fourchettes de [Fibois Nouvelle-Aquitaine, automne 2024, p. 5](https://fibois-na.fr/wp-content/uploads/2025/01/V1-OBS-RESS-FOCUS-Prix-bois-sur-pied-24-Automne-2024.pdf#page=5) restent historiques et indicatives. Elles ne remplissent aucune offre. Aucune interpolation nationale ni majoration automatique de qualité.

L’assemblage documentaire des 101 territoires conserve une preuve d’origine et les empreintes des fichiers. Il ne télécharge aucune tuile satellite, ne remplace aucun paquet cartographique signé et ne vaut pas autorisation de republier les données. Pour étendre la couverture, qualifier la source locale, le millésime, la zone, la présentation, les dimensions, le produit, la qualité, l’unité et les droits de diffusion.

## Documents distincts

- Le bordereau estimatif expose les tiges, tarifs et volumes sans prix. La [procédure FCBA CTB 505, p. 8 et 9](https://www.fcba.fr/wp-content/uploads/2026/02/DQ-CERT-26-301_PT_CTB505_CBR_en-publication.pdf#page=8) sert de repère pour distinguer cet état d’une réception en usine. Il n’atteste aucune réception.
- Le comparatif financier est réservé au vendeur. Il conserve les hypothèses, les montants et les coûts. Il ne constitue ni une facture ni un contrat.
- Le rapport DEPERIS rassemble l’état sanitaire, les classes par essence, le repérage des arbres localisés et le registre des notes. Les observations sans GPS restent dans le registre. La présentation suit les usages de la [fiche de massif de la DRAAF](https://draaf.auvergne-rhone-alpes.agriculture.gouv.fr/IMG/html/2601.html) et du [bilan sanitaire du DSF](https://draaf.normandie.agriculture.gouv.fr/IMG/pdf/20260114-resultats_du_road_sampling_chenes_en.pdf#page=1). Le document est émis par GeoSylva. Aucune homologation administrative n’est revendiquée.

La recette automatisée couvre des cas synthétiques. Avant un usage commercial, contrôler les mesures et la réception sur des lots réels, la sélection des tarifs avec des arbres témoins et la pertinence locale des critères de qualité.

## Suivi du chantier

La [fiche du 14 décembre](QUALITE_VENTE_CHANTIER_2026-12-14.md) décrit le passage de la ventilation commerciale au tri et le calcul des écarts sur réceptions validées.
