# Politique de confidentialité de GeoSylva

Version de travail 3.0.0 du 1er janvier 2027

Cette notice décrit GeoSylva pour Android en mode local. Elle distingue les fonctions disponibles sans compte des services réservés aux versions reliées à Quintessences. Elle doit être validée par l’éditeur avant diffusion publique.

## Vos choix sur le terrain

Vous pouvez travailler sans compte. Vos relevés sont enregistrés sur cet appareil. Vous pouvez saisir des mesures sans activer le GPS ni utiliser la caméra. Le mode sans compte n’empêche pas les échanges nécessaires aux services en ligne, notamment les cartes.

Pour poser une question ou exercer vos droits, écrivez à Horizon Origin via l’adresse d’assistance indiquée sur la fiche Google Play de GeoSylva. Ne joignez ni mot de passe, ni photographie sensible, ni dossier complet à un premier message.

## 1. Dossiers, relevés et photos

GeoSylva enregistre les informations que vous saisissez pour retrouver une forêt, délimiter ses parcelles, documenter des observations et calculer les synthèses d’inventaire et de martelage. Selon les champs utilisés, cela comprend les coordonnées de propriétaires et gestionnaires, les noms des intervenants, les références cadastrales, les mesures, les positions des arbres, les notes et les historiques de correction.

Limitez les informations sur des tiers à ce qui est nécessaire à votre mission. Les champs libres, les pièces jointes, les photos et leurs métadonnées peuvent identifier des personnes ou des lieux. Si vous travaillez pour une organisation, suivez ses consignes pour l’information des personnes concernées, les habilitations et les durées de conservation.

L’autorisation Caméra permet de réaliser une prise de vue ou de viser un arbre pour une mesure. Pour ajouter une image existante, vous choisissez le fichier dans le sélecteur Android. GeoSylva ne demande pas à lire toute votre photothèque. Une copie enregistrée dans le dossier peut subsister si vous supprimez l’original de votre galerie, et inversement.

## 2. Position et tracés GPS

La position peut servir à vous repérer, à placer un point, à mesurer une hauteur ou à enregistrer un trajet. Vous pouvez refuser l’autorisation. Les fonctions qui exigent une position précise restent alors indisponibles. Le choix manuel d’un emplacement reste possible sur les cartes qui le proposent.

Sur la carte, le bouton de démarrage lance l’enregistrement du parcours. La notification propose une pause et une fin de trajet. Dans un martelage actif, utilisez « Activer le tracé GPS » pour la placette concernée. « Arrêter le tracé GPS » arrête les futures positions sans effacer les précédentes. La pause du martelage interrompt aussi le tracé. La reprise du martelage seule ne le relance pas.

Une fois lancé, un tracé peut continuer quand vous changez d’écran ou éteignez l’affichage. Android utilise un service de premier plan. La visibilité de sa notification dépend de vos réglages. Revenez dans GeoSylva pour arrêter le suivi. Vous pouvez également retirer l’autorisation de localisation dans les paramètres Android.

Pour obtenir une position, GeoSylva utilise notamment les services de localisation Google Play disponibles sur l’appareil, même sans compte GeoSylva. Selon les réglages Android, ils peuvent combiner le GPS, les réseaux et les capteurs. Le tracé que vous enregistrez dans GeoSylva reste dans votre dossier local tant que vous ne choisissez pas de l’exporter ou de le partager.

## 3. Cartes et connexions à des services externes

Les fournisseurs sollicités peuvent recevoir votre adresse IP, des informations techniques sur l’application et l’appareil, ainsi que la zone demandée. Une emprise ou une suite de requêtes peut révéler un lieu sensible, notamment si la carte est centrée sur votre position.

### Mapbox

Mapbox fournit les cartes et leurs ressources. Selon les fonctions utilisées et les autorisations accordées, Mapbox peut recevoir votre adresse IP, des identifiants techniques de session ou de facturation, des données d’utilisation et des positions. Sa télémétrie est activée par défaut. Pour la désactiver, ouvrez le bouton d’attribution « i » de la carte Mapbox. Ce choix ne retire pas la permission Android de localisation et n’interrompt pas les requêtes nécessaires à l’affichage de la carte.

Informations du fournisseur sur https://www.mapbox.com/legal/privacy

### Recherche et couches géographiques

Dans « Ajouter une forêt », les suggestions du formulaire de saisie manuelle consultent uniquement les données locales. Il en va de même pour le cadrage automatique par nom de forêt lors de la création d’une parcelle.

Sur la carte, les suggestions peuvent interroger la Géoplateforme de l’IGN dès la saisie de trois caractères dans le champ de recherche. Si le pack local ne suffit pas, un extrait puis, si nécessaire, le texte de la recherche peuvent être transmis. Une recherche d’adresse en ligne peut aussi transmettre le texte saisi. Évitez d’y inscrire des noms de propriétaires.

Selon les fonds et couches demandés, l’IGN reçoit l’emprise visible pour renvoyer les limites cadastrales ou forestières. Les recherches de parcelles publiques de l’ONF peuvent aussi solliciter les services ArcGIS d’Esri. Un téléchargement de pack ou de zone indique au fournisseur les ressources demandées. Les liens externes de documentation et de photographies ouvrent le site indiqué.

Ces opérateurs peuvent traiter des données en dehors de l’Espace économique européen. Les pays, les durées et les garanties contractuelles applicables à la distribution publique sont à confirmer par l’éditeur. Les demandes d’affichage de cartes ne constituent pas une sauvegarde de vos dossiers.

## 4. Stockage, sauvegardes et exports

La base métier locale est chiffrée avec SQLCipher. Une protection Android contribue à protéger sa clé. Ce chiffrement ne s’étend pas automatiquement aux pièces jointes, aux cartes téléchargées, aux fichiers exportés ni aux copies que vous déplacez hors de GeoSylva.

La sauvegarde périodique des compteurs est facultative et désactivée par défaut. Elle produit un fichier ZIP local non chiffré contenant les groupes de compteurs, les compteurs et les formules. Cette archive ne permet pas de restaurer à elle seule les forêts et les relevés. Vérifiez le contenu de vos exports avant une réinstallation.

Lorsque vous exportez ou partagez un document, la destination choisie peut recevoir des données de propriétaires, des coordonnées, des photos ou des notes. Vérifiez le fichier et son destinataire. Une copie transmise reste sous le contrôle du service ou du destinataire choisi.

GeoSylva conserve aussi des préférences d’affichage et de mesure, des ressources cartographiques et des informations techniques utiles au diagnostic des erreurs.

## 5. Compte et synchronisation selon la version

Si l’accueil indique que cette version fonctionne sans compte, la connexion, la création de compte et la synchronisation GSIE ne sont pas proposées. Aucun identifiant n’est nécessaire pour continuer.

Dans une version configurée pour les comptes, une connexion volontaire peut transmettre à Quintessences l’adresse de contact, les éléments d’authentification, le nom affiché et les informations techniques nécessaires à la session. Si la connexion Google est proposée et choisie, Google participe à l’authentification. Un coffre chiffré conserve les jetons de session locaux.

La connexion seule n’active pas le partage des dossiers. Sur les versions proposant la synchronisation, vérifiez le périmètre présenté avant activation. Les données sélectionnées peuvent comprendre les références des dossiers, noms, surfaces, géométries, paramètres forestiers, remarques, versions et dates. Les changements et suppressions peuvent être mis en attente pour la reprise du transfert. Une déconnexion ne supprime pas un compte ni les données déjà reçues par un serveur.

L’hébergement, les durées de conservation à distance et la demande de suppression de compte doivent être précisés et vérifiés avant l’ouverture de ces services au public.

## 6. Durées et suppression sur cet appareil

Les dossiers restent sur l’appareil jusqu’à leur suppression. Des traces de correction et des éléments de reprise peuvent rester dans l’historique local après une modification. Les sauvegardes locales peuvent s’accumuler et doivent être gérées séparément.

Dans les paramètres, « Supprimer les données locales » permet, après confirmation, d’effacer les données forestières concernées, les photos gérées par GeoSylva, les rapports de martelage et ses sauvegardes locales. Cette opération est irréversible. Elle ne supprime pas les originaux de votre galerie, les exports sauvegardés ailleurs, les comptes ni les copies distantes.

Les préférences, les données de référence, certains caches et les compteurs indépendants peuvent rester présents. Si vous devez céder un appareil, vérifiez les données restantes et les fichiers exportés avant de l’effacer. La suppression des données de l’application dans Android peut faire perdre les dossiers locaux.

## 7. Droits et responsabilités

Pour les informations que vous saisissez dans le cadre d’une mission, l’organisme qui en détermine les finalités doit déterminer la base du traitement et informer les personnes concernées. Les bases envisagées selon les traitements sont l’exécution du service demandé, l’intérêt légitime de sécurité et de fiabilité ou le consentement lorsqu’il est requis. Une autorisation Android est un réglage technique.

Selon les conditions applicables, vous pouvez demander l’accès à vos données, leur rectification, leur effacement, la limitation du traitement ou la portabilité, vous opposer à certains traitements et retirer votre consentement. Les calculs et diagnostics sont des aides à la décision du professionnel.

Horizon Origin édite GeoSylva. Pour une donnée conservée dans un dossier professionnel, adressez-vous aussi au responsable du dossier. Vous pouvez saisir la CNIL sur https://www.cnil.fr/fr/plaintes
