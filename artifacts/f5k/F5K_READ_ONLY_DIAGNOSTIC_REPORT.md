# F5K — Diagnostic technique des BUS-101, BUS-103 et BUS-105

**Projet :** `D:\Projects\CityMove`  
**Date du diagnostic :** 4 décembre 2026, 22:26 (Africa/Lagos, UTC+01:00)  
**Mode :** lecture seule — analyse de fichiers et de sources existants.

## Verdict

**CAUSE PARTIELLEMENT IDENTIFIÉE**

Les traces archivées établissent qu’à 12:16–12:17 le 4 décembre, les coordonnées des BUS-101, BUS-103 et BUS-105 sont restées constantes sur quatre observations espacées d’environ 17 à 20 secondes, tandis que celles des BUS-102, BUS-104 et BUS-106 changeaient. Les horodatages serveur/CORBA progressaient pour les six bus et leur état archivé était `EN_SERVICE`. Cela établit une absence de progression géographique dans cet échantillon ancien, mais ne permet pas d’en déduire l’état actuel ni de prouver les ACK TCP au niveau du transport.

Le code source inspecté prévoit une attente avant l’heure de départ prévue. Les horaires archivés placent cependant les six départs au lendemain de ces échantillons (les bus impairs à 06:00, les pairs à 06:15). Ce décalage est compatible avec une attente planifiée à ces instants, mais il ne démontre pas que cette attente est la cause effective de l’immobilité observée ou du comportement actuel.

Pour Passenger, le code source actuellement présent ne construit pas le texte `-` dans la colonne État du tableau des arrivées : il convertit les états connus en libellés et traite un état nul/inconnu comme indisponible. La source ne suffit donc pas à localiser le tiret effectivement vu par l’utilisateur. La version/JAR chargée par la fenêtre Passenger actuelle n’a pas été reliée à un processus de façon indépendante. L’immobilité et le tiret ne peuvent pas être rattachés à une cause commune démontrée.

## Portée et méthode

L’analyse a porté sur les rapports et fichiers déjà présents, les journaux archivés, les instantanés CORBA sauvegardés, les données de planning et le code source du simulateur, des mappers et des interfaces. Aucune application ou interface n’a été pilotée. Aucun processus n’a été interrogé ou modifié pendant ce diagnostic, aucun test réseau n’a été exécuté et aucun message n’a été envoyé ou consommé.

### Fichiers et familles de fichiers consultés

- `artifacts/f5_stabilization_2quater/live-observation.txt` — quatre échantillons CORBA/CORBA-DTO sauvegardés autour de 12:16–12:17.
- `artifacts/f5_stabilization_2quater/pre-restart-snapshot.txt` — bus, lignes, stations, courses, horaires, alertes et incidents autour de 12:02.
- `artifacts/f5_stabilization_2quater/server-direct-out.log`, `server-out.log`, `simulator-out.log` — sorties archivées de lancement et du serveur.
- `artifacts/f5d_f5e/logs/server-1796407271617.log`, `simulator-*.log`, autres journaux serveur/simulateur archivés — anciens journaux et fixtures.
- `artifacts/f5_stabilization_2ter/server-classpath.txt` — ancien classpath enregistré.
- Rapports F5G, F5H, F5I, F5J ainsi que les rapports d’audit/Launcher dans `artifacts` — éléments historiques et limitations déjà consignées.
- Sources du seeder, des courses/routes, de `SimulatedBus`, `BusFleetSimulator`, du mapper CORBA, des services clients Passenger et Control Center, et des composants construisant leurs tableaux.
- JARs disponibles sous les `target` des modules client/serveur et empreintes déjà consignées dans le rapport F5I.

### Commandes de lecture utilisées

- `Get-ChildItem -LiteralPath ... | Select-Object ...` pour inventorier les fichiers existants.
- `Get-Content -LiteralPath ...` pour lire les instantanés et journaux archivés.
- Recherches `rg --files` et `rg` dans `artifacts` et dans les sources pour retrouver les rapports, traces, identifiants de bus, mappers et chemins de rendu.
- Lecture des fichiers source ciblés avec `Get-Content`/recherches de symboles.
- `Get-Date -Format o` pour dater l’analyse.

Aucune capture d’écran n’a été créée ou consultée. Aucun fichier de preuve existant n’a été modifié. Le seul fichier créé par cette mission est ce rapport.

## Tableau comparatif des six bus

Les colonnes « actuel » sont explicitement marquées non disponibles lorsque les sources archivées ne prouvent pas une valeur au moment présent. L’affichage décrit comme observé par l’utilisateur est distingué des données rendues lues dans ces traces.

| Bus | Dernière télémétrie / horodatage disponible | ACK / rejet | Position évolutive | Départ planifié archivé | État serveur archivé | État Passenger | Conclusion étayée |
| --- | --- | --- | --- | --- | --- | --- | --- |
| BUS-101 | Échantillon sauvegardé 12:17:21.657, 04-12-2026; `lastUpdated` change à chaque échantillon. Télémétrie live actuelle : Non disponible. | ACK/rejet TCP par bus : Non disponible. | Non évolutive sur les quatre échantillons : `(120,520)`; évolutive actuellement : Non disponible. | `DEMO-L1-101`, 05-12-2026 06:00; origine ST-1, terminus ST-4. | `EN_SERVICE` dans les échantillons. Valeur brute actuelle : Non disponible. | `-` selon le constat utilisateur; rendu live non relu. | Heartbeats/actualisations archivés, sans mouvement des coordonnées dans cet échantillon. Cause actuelle non démontrée. |
| BUS-102 | Échantillon sauvegardé 12:17:21.659; horodatage progresse. Télémétrie live actuelle : Non disponible. | ACK/rejet TCP par bus : Non disponible. | Évolutive : `(521.384,266.021)` au premier échantillon, puis `(566.731,244.859)` au dernier. | `DEMO-L1-102`, 05-12-2026 06:15; origine ST-1, terminus ST-4. | `EN_SERVICE` archivé. Actuel : Non disponible. | État décrit comme normal par l’utilisateur; texte exact : Non disponible. | Mouvement démontré uniquement dans l’échantillon archivé. |
| BUS-103 | Échantillon sauvegardé 12:17:21.657; horodatage progresse. Télémétrie live actuelle : Non disponible. | ACK/rejet TCP par bus : Non disponible. | Non évolutive sur les quatre échantillons : `(150,180)`; actuelle : Non disponible. | `DEMO-L2-103`, 05-12-2026 06:00; origine ST-5, terminus ST-7. | `EN_SERVICE` archivé. Actuel : Non disponible. | `-` selon le constat utilisateur; rendu live non relu. | Même constat de progression que BUS-101 dans l’ancien échantillon; cause actuelle non démontrée. |
| BUS-104 | Échantillon sauvegardé 12:17:21.657; horodatage progresse. Télémétrie live actuelle : Non disponible. | ACK/rejet TCP par bus : Non disponible. | Évolutive : `(609.266,495.159)` au premier échantillon, puis `(652.750,508.539)` au dernier. | `DEMO-L2-104`, 05-12-2026 06:15; origine ST-5, terminus ST-7. | `EN_SERVICE` archivé. Actuel : Non disponible. | État décrit comme normal par l’utilisateur; texte exact : Non disponible. | Mouvement démontré uniquement dans l’échantillon archivé. |
| BUS-105 | Échantillon sauvegardé 12:17:21.657; horodatage progresse. Télémétrie live actuelle : Non disponible. | ACK/rejet TCP par bus : Non disponible. | Non évolutive sur les quatre échantillons : `(220,620)`; actuelle : Non disponible. | `DEMO-L3-105`, 05-12-2026 06:00; origine ST-9, terminus ST-12. | `EN_SERVICE` archivé. Actuel : Non disponible. | `-` selon le constat utilisateur; rendu live non relu. | Même constat de progression que BUS-101/103 dans l’ancien échantillon; cause actuelle non démontrée. |
| BUS-106 | Échantillon sauvegardé 12:17:21.659; horodatage progresse. Télémétrie live actuelle : Non disponible. | ACK/rejet TCP par bus : Non disponible. | Évolutive : `(751.663,357.064)` au premier échantillon, puis `(806.191,354.467)` au dernier. | `DEMO-L3-106`, 05-12-2026 06:15; origine ST-9, terminus ST-12. | `EN_SERVICE` archivé. Actuel : Non disponible. | État décrit comme normal par l’utilisateur; texte exact : Non disponible. | Mouvement démontré uniquement dans l’échantillon archivé. |

Dans le snapshot de 12:02, les bus appariés partageaient les mêmes positions d’origine par ligne. À 12:16, les bus pairs étaient déjà déplacés, alors que les impairs restaient aux coordonnées d’origine. Les vitesses configurées dans ce snapshot étaient toutes positives (101 30, 102 33, 103 36, 104 30, 105 33, 106 36). Ces valeurs et positions sont historiques; elles ne constituent pas l’état actuel.

## 1. Les trois bus impairs envoient-ils de la télémétrie ?

**Preuve historique : oui, au sens où les enregistrements sauvegardés montrent que leurs horodatages `lastUpdated` progressaient à chaque observation** du jeu `live-observation.txt`. Les six bus ont aussi des événements `REPRISE_SERVICE` archivés autour de 12:15:26. Cela indique que des mises à jour concernant les trois bus impairs ont atteint/apparu dans l’état serveur pendant cette séquence.

**État actuel : non disponible.** Aucun journal récent consulté ne fournit une dernière trame TCP par bus ou un relevé actuel. Les timestamps ne sont pas eux-mêmes une capture brute des paquets transportés.

## 2. Le serveur accepte-t-il leurs messages ?

Les instantanés sauvegardés exposent `EN_SERVICE` et des horodatages actualisés pour les bus impairs; c’est un indice fort que leur état a été actualisé côté serveur pendant la séquence archivée. En revanche, aucun ACK TCP brut corrélé par identifiant de bus, aucune ligne d’acceptation/rejet par trame et aucun code de réponse correspondant n’a été retrouvé. La réception de télémétrie et l’ACK transport ne doivent donc pas être confondus.

Le serveur a aussi enregistré des transitions `SIGNAL_PERDU` autour de 12:10:31 puis `REPRISE_SERVICE` autour de 12:15:26 pour les six bus. Ce comportement commun ne prouve pas un rejet particulier des bus impairs.

## 3. Les positions évoluent-elles ?

Dans les quatre échantillons archivés, non pour BUS-101/103/105; oui pour BUS-102/104/106. Les timestamps de position/état avancent pour tous. La divergence historique porte donc sur la position, pas sur une absence totale de mise à jour serveur. Aucune série actuelle n’est disponible.

## 4. Trajets et horaires

Chaque bus impair est apparié avec un bus pair sur la même ligne et le même parcours général : 101/102 sur L1, 103/104 sur L2, 105/106 sur L3. Les terminus et séquences de stations sont identiques au sein de chaque paire. Les départs sauvegardés sont décalés de 15 minutes : 06:00 pour les impairs et 06:15 pour les pairs le 5 décembre 2026.

Les sources inspectées contiennent une phase `WAITING` avant l’heure de départ prévue, puis des phases de repositionnement/activité selon la position de départ. Le seeder positionne normalement les bus impairs à leur station d’origine. Ces règles rendent possible une attente avant départ et expliquent pourquoi une absence de mouvement avant l’horaire peut être intentionnelle. Mais les échantillons à 12:16 du 4 décembre précèdent les départs du lendemain de près de 18 heures; ils ne permettent pas de conclure que l’attente planifiée est le défaut ou l’unique cause du symptôme rapporté.

Les journaux historiques du serveur comportent des avertissements « Aucune telemetrie recente » visant tantôt les six bus lors de certains démarrages. Ils datent d’autres sessions, ne ciblent pas les seuls impairs et ne prouvent pas une panne actuelle.

## 5–6. État fourni à Passenger et origine du tiret

Dans le code inspecté, `CorbaDtoMapper.toDto(Bus)` transforme un `BusState` reconnu en valeur enum `BusStatus`; un état nul est converti en `HORS_LIGNE`. Le service Passenger récupère les bus depuis le dépôt et passe par ce mapper partagé. C’est la valeur de source examinée, pas une lecture de l’objet DTO réellement reçu aujourd’hui par le processus Passenger.

Le tableau Passenger concerné est construit dans le composant des arrivées planifiées (`PassengerScheduledArrivalDisplay`); sa colonne `STATUS` transforme les états connus en libellés (« In service », « Delayed », « Breakdown », « Out of service » selon la valeur), et les états nuls/inconnus en libellé indisponible. Le code source actuel inspecté ne rend pas littéralement `-` pour cette colonne État. Les tirets éventuels de l’ETA appartiennent à une autre colonne.

En conséquence, **le niveau précis où le tiret vu par l’utilisateur apparaît n’est pas démontré**. Il pourrait relever d’un chemin d’affichage ou d’une version différente de la source inspectée, mais il n’existe pas de preuve reliant le rendu observé à un JAR ancien ou à un processus donné. Le serveur, le DTO effectivement reçu, la valeur du renderer et le texte visible n’ont pas été capturés au même instant pour chaque bus.

## Versions et empreintes disponibles

Les éléments de version sont des artefacts locaux/historiques, pas une identité des processus actifs :

- Client `citymove-clients-1.0.0-SNAPSHOT.jar` : 223 079 octets, horodatage antérieurement relevé 04-12-2026 19:56:46 WAT, SHA-256 `C1089FC89175747BB33C1F131BF7AA8B1F8B3442C8CF682454F9D181C118D39D`.
- Serveur `citymove-server-1.0.0-SNAPSHOT.jar` : 79 043 octets, horodatage antérieurement relevé 04-12-2026 09:45:40 WAT, SHA-256 `06395B352FABE8DB40CB3D3CF1D7D418622B0A40A133A8F4D4EE6F9AD0B65161`.
- Des JARs de l’environnement isolé F5F existent aussi avec tailles/empreintes différentes; ils ne démontrent pas l’emploi de ces fichiers par l’environnement partagé.
- `server-classpath.txt` est un classpath sauvegardé antérieur, et non une ligne de commande authentifiée d’un processus en cours.

Aucun chemin de JAR n’a pu être associé à la fenêtre Passenger actuelle. Il n’est donc pas permis de conclure qu’une ancienne version est active ou qu’un écart de JAR cause le tiret.

## Journaux incomplets et limites d’accès

- Les journaux serveur archivés contiennent des messages READY et des avertissements de télémétrie périmée pour les six bus à certains moments. Ils ne donnent pas un historique de trames TCP/ACK/rejets par bus.
- Un journal serveur historique comprend également une tentative de lancement échouée avec `NoClassDefFoundError: org/omg/PortableServer/Servant`; il s’agit d’un essai de lancement archivé, pas d’une preuve d’échec du serveur observé dans les échantillons CORBA ultérieurs.
- Certains journaux simulateur archivés sont vides. D’autres contiennent des chaînes de fixture comme `fixture-ready`/`fixture-stopped` et ne sont pas des journaux runtime de CityMove. Le journal vide ne prouve ni activité ni inactivité.
- Le rapport F5I consigne un refus système de connexion à `localhost:1050` (`java.net.SocketException: Permission denied: connect`) lors d’une sonde CORBA à 22:13:22, et un refus d’accès aux informations CIM/processus à 22:12. Aucun contournement ni élévation n’a été tenté pour F5K. La vérification live des ports, commandes de processus, processus et JAR chargés reste donc indisponible.
- Le rapport F5I rapporte une observation de fenêtres Java 8, mais sans ligne de commande/classpath complet attribuable à ces instances; cela ne permet pas de comparer le binaire actuellement chargé au source.
- Aucun état live des interfaces n’a été relu dans F5K, conformément à la consigne d’utiliser les traces/fichiers existants et de ne pas utiliser de captures.

## Faits confirmés, indices et hypothèses

### Faits confirmés par les artefacts consultés

1. Quatre observations serveur/CORBA archivées, de 12:16:26 à 12:17:21 le 4 décembre, listent six bus et trois bindings CORBA.
2. Les horodatages avancent pour les six bus et l’état sauvegardé est `EN_SERVICE`.
3. Les coordonnées des trois impairs sont constantes au cours de ces observations; celles des trois pairs changent.
4. Les courses archivées ont des départs 06:00 pour les impairs, 06:15 pour les pairs, le 5 décembre; les paires partagent ligne et parcours.
5. Dans le source inspecté, un état serveur nul est mappé à `HORS_LIGNE`; le rendu Passenger de la colonne État source n’émet pas `-` pour les valeurs nulles/inconnues.

### Indices historiques

- Les horodatages serveur continus pour les impairs suggèrent des mises à jour reçues pendant l’échantillon, mais les ACK TCP ne sont pas consignés.
- Des alertes `SIGNAL_PERDU` puis `REPRISE_SERVICE` concernent les six bus ensemble.
- La logique `WAITING` avant départ et le décalage de planning peuvent expliquer certaines périodes sans mouvement; leur rôle effectif lors du symptôme n’est pas établi.

### Hypothèses non prouvées

- Un `-` pourrait provenir d’un renderer ou chemin DTO/runtime différent de celui des sources consultées.
- L’échantillon de mouvement figé pourrait refléter la phase de simulation, une validation/commit de pas, ou une autre condition de runtime; aucune cause parmi celles-ci n’est démontrée par les traces consultées.
- Un JAR ancien pourrait différer du source local; aucun JAR ancien n’a été prouvé actif.

### Informations impossibles à obtenir avec les preuves accessibles

- Télémétrie, ACK et rejets TCP actuels par bus.
- État serveur, DTO, valeur renderer et texte Passenger actuels échantillonnés ensemble.
- Heure serveur utilisée par la simulation au moment des anciens échantillons et état exact de phase des six objets simulateur.
- PID, arguments, classpath et JAR actuellement utilisés par les fenêtres concernées.
- Une corrélation prouvée entre l’immobilité et le tiret.

## Réponses synthétiques aux questions

1. **Les impairs envoient-ils de la télémétrie ?** Indices d’actualisations reçues côté serveur pour les trois pendant l’échantillon historique; activité actuelle non disponible.
2. **Le serveur accepte-t-il leurs messages ?** L’état et `lastUpdated` archivé ont été actualisés; ACK/rejet TCP spécifique non disponible.
3. **Leurs positions évoluent-elles ?** Non dans les quatre observations archivées; situation actuelle non disponible.
4. **Trajets/horaires différents ?** Même ligne et parcours général que leurs pairs; départ 15 minutes plus tôt pour les impairs dans les horaires archivés.
5. **Le serveur fournit-il un état valide à Passenger ?** L’échantillon archivé présente `EN_SERVICE`; mapper source convertit l’état nul en `HORS_LIGNE`. DTO actuel réellement reçu non disponible.
6. **Où apparaît le tiret ?** Non localisable avec preuve runtime. Le code Passenger inspecté n’affiche pas littéralement `-` dans sa colonne État.
7. **Cause commune démontrée ?** Non. Aucune preuve ne relie l’absence de progression et le tiret à une même couche.

## Conclusion

L’immobilité géographique des BUS-101/103/105 est **confirmée dans un échantillon historique**, face aux BUS-102/104/106 qui y progressent. Les mises à jour/horodatages des six bus et leur état serveur archivé sont présents, ce qui écarte l’hypothèse simple d’une absence totale de données pour les impairs durant cet échantillon. L’attente de départ prévu est présente dans la logique, mais ne peut être désignée comme cause démontrée.

Le tiret Passenger reste **non localisé** : le comportement source inspecté est différent, mais les valeurs et la version effectivement rendues dans l’application active ne sont pas accessibles. Les deux symptômes peuvent être indépendants; une cause commune n’est pas démontrée. Les contrôles d’accès live et les journaux incomplets empêchent un diagnostic causal total. Aucune correction n’a été appliquée ni proposée comme déjà validée.
