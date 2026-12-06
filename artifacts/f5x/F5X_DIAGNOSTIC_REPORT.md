# F5X — Diagnostic comparatif des six bus CityMove

**Projet :** `D:\Projects\CityMove`  
**Observation runtime :** 5 décembre 2026, environ 21:07–21:13 (Africa/Lagos, UTC+01:00)  
**Verdict : `CAUSE PROBABLE — PREUVES INCOMPLÈTES` — la différence des phases courantes est expliquée par repositionnement vs attente planifiée; l’historique d’événements comporte toutefois un repositionnement initial BUS-101/BUS-105 non expliqué par les startIndex des sources actuelles. Aucun défaut de course commerciale n’est démontré.

## Résumé

Le Simulator affiche six courses chargées. L’Admin Dashboard confirme six bus, trois lignes et douze stations; son écran de planning indique que les horaires sont saisis et présentés dans `Africa/Tunis`. Les courses de démonstration visibles dans les données de projet sont prévues le **6 décembre 2026**, départs à **06:00** pour BUS-101/103/105 et **06:15** pour BUS-102/104/106. À 21 h le 5 décembre, les six départs sont encore dans le futur.

Le Simulator distingue explicitement deux états :

- BUS-101, BUS-103 et BUS-105 commencent à l’origine de leur ligne. Ils sont à l’arrêt en `WAITING` jusqu’à leur départ à 06:00.
- BUS-102, BUS-104 et BUS-106 commencent à d’autres stations. Ils se déplacent en `REPOSITIONING` vers l’origine, sans course commerciale active, avant leur départ à 06:15.

Ainsi, les bus pairs **ne parcourent pas encore leur course planifiée** dans les observations faites ici. Leur déplacement visible est un repositionnement pré-commercial. Il n’y a pas d’écart de date ou de fuseau établi. Aucune correction de code ni modification de planning n’est justifiée.

## Tableau comparatif des six bus

Les coordonnées ci-dessous sont celles de la carte de mouvement du Simulator, à deux instants ou plus. Elles décrivent l’état local de simulation affiché, pas une capture GPS brute. Les positions des bus en repositionnement évoluent; celles des bus en attente restent identiques.

| Bus | Course / ligne / ordre réel des stations | Départ prévu (`Africa/Tunis`) | Index initial dans le code actuel et cible | Positions Simulator observées | Phase et interprétation |
|---|---|---|---|---|---|
| BUS-101 | `DEMO-L1-101`, L1 : ST-1 Gare Centrale → ST-2 Place Republique → ST-8 Cite Jardin → ST-3 Campus Nord → ST-4 Technopole | 06-12-2026 06:00; arrivée prévue 06:20 | Index 0 / origine ST-1; cible ST-2 | `(120.0,520.0)` à 21:07:12, 21:07:43 et 21:12:26 — inchangées | `WAITING`; attente normale à l’origine avant départ |
| BUS-102 | `DEMO-L1-102`, même ligne et même ordre L1 que BUS-101 | 06-12-2026 06:15; arrivée prévue 06:35 | Index 2 / ST-8; cible finale de repositionnement ST-1 | `(846.2,144.6)` à 21:08:31; `(857.6,140.8)` à 21:08:45; `(651.5,247.0)` à 21:13:04; `(645.8,250.0)` à 21:13:11 | `REPOSITIONING`; mouvement vers l’origine, sans `tripId` commercial |
| BUS-103 | `DEMO-L2-103`, L2 : ST-5 Port Commercial → ST-10 Marche Central → ST-2 Place Republique → ST-6 Hopital Habib → ST-7 Stade Municipal | 06-12-2026 06:00; arrivée prévue 06:20 | Index 0 / origine ST-5; cible ST-10 | `(150.0,180.0)` à 21:08:51 et 21:12:39 — inchangées | `WAITING`; attente normale à l’origine avant départ |
| BUS-104 | `DEMO-L2-104`, même ligne et même ordre L2 que BUS-103 | 06-12-2026 06:15; arrivée prévue 06:35 | Index 3 / ST-6; cible de repositionnement ST-5 | `(712.5,499.0)` à 21:09:05; `(705.9,495.3)` à 21:09:14; `(530.0,395.5)` à 21:13:17 | `REPOSITIONING`; mouvement vers l’origine, sans `tripId` commercial |
| BUS-105 | `DEMO-L3-105`, L3 : ST-9 Parc Urbain → ST-2 Place Republique → ST-11 Zone Industrielle → ST-12 Aeroport | 06-12-2026 06:00; arrivée prévue 06:15 | Index 0 / origine ST-9; cible ST-2 | `(220.0,620.0)` à 21:09:20 et 21:12:51 — inchangées | `WAITING`; attente normale à l’origine avant départ |
| BUS-106 | `DEMO-L3-106`, même ligne et même ordre L3 que BUS-105 | 06-12-2026 06:15; arrivée prévue 06:30 | Index 2 / ST-11; cible de repositionnement ST-9 | `(630.7,456.9)` à 21:09:30; `(478.6,517.3)` à 21:12:14; `(472.0,519.9)` à 21:12:21 | `REPOSITIONING`; mouvement vers l’origine, sans `tripId` commercial |

Les cours du planning ont respectivement cinq arrêts pour L1/L2 (passages espacés de cinq minutes) et quatre arrêts pour L3, d’où les heures d’arrivée calculées dans le tableau. Les identifiants d’affectation et horaires concordent avec les six courses de `DataSeeder`; aucun changement de date, heure, ligne ou course n’a été effectué.

## Différence technique prouvée

Dans les sources actuellement présentes, `BusRoute.seededRoutes()` fixe les positions initiales suivantes :

- BUS-101 / 103 / 105 : `startIndex = 0`, station d’origine;
- BUS-102 / 106 : `startIndex = 2`;
- BUS-104 : `startIndex = 3`.

Lorsqu’un plan existe, `SimulatedBus` choisit `WAITING` si le bus commence à l’index 0, et `REPOSITIONING` sinon. `advanceScheduled()` fait progresser le bus hors origine vers l’index 0 sans `tripId`; quand il est déjà à l’origine, il conserve ses coordonnées jusqu’au départ. Les événements visibles dans le journal Simulator incluent « Waiting for scheduled course » pour les impairs et « Non-commercial repositioning » pour les pairs.

La télémétrie de repositionnement porte `motionMode=REPOSITIONING` et aucun `tripId`. Le `tripId` n’est ajouté que dans la phase `ACTIVE` de la course planifiée. C’est pourquoi un état de service vert « Active » dans la liste du Simulator ou de l’Admin ne signifie pas « course commerciale commencée » : il décrit l’état de service du bus, tandis que le panneau de mouvement expose la phase du plan.

## Télémétrie, ACK et limites de preuve

- Le Simulator affichait `TCP connected`, `Telemetry transmitting`, serveur `localhost:9090`, dernière position envoyée à 21:13:17 et compteur global à 4 314 messages pendant les captures. Le compteur est global; il ne prouve pas à lui seul la réception de chaque bus.
- Les coordonnées des trois pairs ont changé entre les captures. Dans `BusFleetSimulator`, l’état GPS candidat d’un bus n’est commis que si la réponse TCP est positive; les changements affichés concordent donc avec des pas validés par la logique locale après réponse positive. Il s’agit d’une preuve dérivée du code et de l’état local, pas d’une capture brute des paquets ACK.
- Le journal UI contient au démarrage un événement TCP « reconnected » libellé « Telemetry acknowledged by server », puis « disconnected » avec « Telemetry send failed; retrying next tick », tous deux consignés sous BUS-101 à 21:01:10. Le gestionnaire produit ces lignes à partir de l’état de connexion TCP global observé au moment du callback; elles ne constituent pas un ACK individuel corrélé à chacun des six `busId`/`tripId`.
- Aucun journal TCP/serveur brut ouvert ne fournit la requête, le `tripId`, la réponse ou le rejet par bus. Le statut de connexion et le compteur ne sont pas présentés comme une preuve d’acceptation de chaque heartbeat.
- Aucun événement `COURSE_STARTED`, `COURSE_MISSED` ou `COURSE_ACKNOWLEDGED` n’est visible dans l’aperçu du journal pour la période observée. Comme les départs du 6 décembre sont futurs au moment des captures, l’absence de départ commercial est cohérente.

## Impact sur Control Center et Passenger

Control Center et Passenger peuvent refléter une position mise à jour d’un bus qui se repositionne, mais leurs libellés d’état « Active / In service » proviennent de `BusStatus` et ne distinguent pas le mouvement de repositionnement de la course commerciale. Il faut interpréter ces libellés avec l’état de plan du Simulator. Une ETA de course réelle ne doit pas être déduite du seul déplacement de repositionnement; l’ETA ne devient significative qu’avec des données valides pour la course active. Cette mission n’a pas redémarré les dashboards et ne prétend pas avoir comparé leurs DTO live bus par bus.

## Cause racine et action sûre

**Explication la mieux étayée pour l’état observé :** les impairs sont actuellement à leur origine en `WAITING` avant le départ de 06:00 le 6 décembre; les pairs se déplacent en `REPOSITIONING` vers l’origine avant le départ de 06:15. Les captures prouvent les phases et les positions courantes; les sources présentes expliquent la règle des index de départ et de repositionnement. Aucun bus pair n’est montré comme ayant commencé sa course commerciale.

**Réserve qui empêche de certifier la cause initiale :** dans le journal Simulator ouvert, BUS-101 et BUS-105 ont aussi un événement « Non-commercial repositioning » horodaté 21:01:10, à côté de leur événement « Waiting for scheduled course ». Les sources actuelles configurent ces deux bus à l’index 0 et ne devraient pas émettre ce repositionnement initial dans cet état. L’événement peut provenir d’un état antérieur dans le journal, d’une version/runtime différent, ou d’une autre séquence de configuration; l’interface et les journaux disponibles ne permettent pas de trancher. L’index runtime au lancement et le JAR réellement chargé n’ont pas pu être relevés. La cause des phases courantes est claire, mais la cause de l’historique complet du lancement reste incomplète.

**Correction nécessaire : aucune démontrée.** Ne pas avancer les horaires ni forcer les bus impairs à bouger avant l’heure prévue. Action sûre : laisser les horaires inchangés, puis observer le Simulator autour de 06:00 et 06:15 le 6 décembre (heure de Tunis), en recherchant `COURSE_STARTED`/`COURSE_MISSED` par course et des réponses TCP corrélées. Si un bus reste en `WAITING` après son heure ou qu’une course est manquée, conserver le journal de cet événement et l’ACK/rejet correspondant avant de proposer une correction. Relever aussi le JAR et la configuration effectivement utilisés par l’instance, sans contourner CIM; aucun redémarrage n’est demandé dans ce diagnostic.

## Respect des contraintes

Diagnostic en lecture seule. Aucun code, planning, date, course ou protocole modifié. Aucun bouton Start/Pause/Stop utilisé; aucun message TCP/JMS ou télémétrie injecté; aucun service partagé ou processus arrêté/redémarré; aucun accès CIM contourné. Aucun `mvn clean`, commit, push ou travail F6.
