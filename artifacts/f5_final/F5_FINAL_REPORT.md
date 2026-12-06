# Rapport final — Mission F5 Final CityMove

**Date :** 4 décembre 2026, 19:37 WAT (UTC+01:00)  
**Projet :** `D:\Projects\CityMove`  
**Verdict : NON VALIDÉ**

## Résumé

Le serveur a écrit READY, puis signalé l’absence de télémétrie récente pour BUS-101 à BUS-106. Le code explique pourquoi cela peut se produire sans panne du processus Simulator : le moteur `BusFleetSimulator` n’est construit et démarré qu’après l’action `Start` de l’interface Simulator. La présence/bonne santé du processus dans le Launcher ne garantit pas le démarrage de ce moteur. Cette explication est cohérente avec le code et le journal mais n’a pas été confirmée par un contrôle live de l’état de l’interface.

L’action UI `Start` aurait émis des déplacements simulés et de la télémétrie. Elle est donc restée inexécutée selon les contraintes. Le réseau et CIM ont également refusé certaines sondes. Les preuves sont insuffisantes pour déclarer le fonctionnement intégré valide.

## Causes et corrections

- **Cause diagnostique des six bus sans télémétrie :** lancement de la fenêtre Simulator distinct du démarrage explicite de son moteur interne ; le moniteur serveur signale les bus après le délai d’inactivité. Le délai configuré est de 30 secondes. Le journal serveur rapporte READY à 19:01 WAT et les six alertes environ 31 secondes plus tard.
- **Piste non confirmée :** Simulator utilise `localhost:9090`, serveur journalise un bind sur `127.0.0.1`. Un éventuel choix IPv4/IPv6 n’a pas été vérifié.
- **Corrections métier :** aucune. Aucune preuve ne justifie un changement d’architecture/configuration, et l’auto-démarrage de simulation produirait des mouvements synthétiques interdits par la mission.
- **Fichiers modifiés pour cette mission :** aucun fichier source ou configuration. Ce rapport et l’appendice daté dans le rapport de stabilisation sont les seuls livrables rédactionnels de cette mission.

## Tests, JDK et packaging

- JDK vérifié : `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe` → Java `1.8.0_202`, build `1.8.0_202-b08`, 64-bit.
- Tests ciblés non réseau : commande Maven filtrant `CorbaServantsTest`, `PassengerEtaTest`, `PassengerScheduledArrivalsTest`, `SimulatorCommonAccessTest`, test d’initialisation des métriques et deux tests `ProcessSupervisorTest`. `BUILD SUCCESS`, 21 tests au total, 0 failure, 0 error dans le rapport consolidé (Server 17, Simulator 2, Launcher 2).
- Suite ciblée TCP/intégration : common 8 tests et server 17 tests ont passé ; `TcpTelemetryServerTest` a échoué pour 5 erreurs réseau `Permission denied: connect` parmi 7 cas. Aucun échec d’assertion. L’exécution s’est arrêtée avant les modules Simulator et Launcher de cette invocation ; elle n’a pas été contournée ni relancée avec privilèges élevés.
- Packaging : `mvn -pl citymove-server,citymove-simulator,citymove-launcher -am -DskipTests package` → `BUILD SUCCESS`, sept modules, sans `mvn clean`. Avertissements Shade sur quelques ressources recouvrantes, sans échec du package.
- Les résultats de tests sont ceux réellement consignés ; les cas d’intégration réseau ne sont pas réputés validés par les seuls tests unitaires.

## État intégré réellement observé

| Domaine | Observation pendant cette mission | Conclusion |
|---|---|---|
| Serveur | Journal `server-1796407271617.log`: READY CORBA/TCP/JMS à 19:01; absence de télémétrie pour six bus vers 19:01:42 | Démarrage journalisé, mais anomalie de télémétrie constatée |
| CORBA | `LiveCorbaProbe` vers `localhost:1050` refusé (`Permission denied: connect`) | Bindings, services, bus, lignes, stations, trajets et ETA non revalidés live |
| TCP/Simulator | Sonde TCP refusée par le sandbox dans `TcpTelemetryServerTest`; CIM indisponible; pas de deux échantillons/ACK live | Port 9090, connexion Simulator et télémétrie live non vérifiés |
| JMS/ActiveMQ | Aucun probe JMS courant; ancien probe de destinations à 12:03; journal ActiveMQ avec connexions interrompues jusqu’à 19:22 | Broker/destinations ne peuvent pas être déclarés sains sur ces éléments seuls |
| Interfaces | Inventaire passif : Overview/Administration, Simulator, Control Center, Passenger et Launcher présents; fenêtres Java visibles via chemin JDK8 | Présence des fenêtres confirmée, leur contenu et santé fonctionnelle non inspectés |
| Launcher | Fenêtre visible dans l’inventaire; aucune interaction effectuée | État fonctionnel et processus MANAGED/EXTERNAL non authentifiés |
| Ports et PID | CIM a refusé `Get-CimInstance Win32_Process` et `Get-NetTCPConnection` | État courant des ports 1049, 1050, 9090, 60042, 61616 et PID non vérifié |

Les PIDs historiques ne sont pas utilisés comme preuve de processus actifs actuels. Les journaux vides ne sont pas interprétés comme preuve de fonctionnement. Les probes réussis de 12:03–12:24 restent historiques.

## Opérations et limites

Aucun service/processus n’a été démarré, arrêté, redémarré ou tué. Aucune seconde instance n’a été lancée. Start All et Stop Managed Services n’ont pas été utilisés. Aucun message JMS n’a été publié/consommé et aucune télémétrie/alerte artificielle n’a été générée par l’agent. Aucun F5F ni commit Git n’a été lancé.

Les commandes de lecture CIM et la sonde socket CORBA ont été refusées ; aucune méthode de contournement ni élévation n’a été tentée. L’action Simulator `Start` et tout redémarrage nécessitent une autorisation explicite préalable, car ils changeraient l’état live (simulation ou services). Aucun changement nécessitant un redémarrage n’a été préparé.

## Décision

**NON VALIDÉ.** La télémétrie des six bus a été signalée absente et les validations live essentielles CORBA, TCP, JMS, ports/PID et interfaces ne sont pas établies. Les tests ciblés non réseau et le packaging passent, mais ne compensent pas ces limites. F5 n’est pas clôturée et F5F ne doit pas commencer.

## Complément de diagnostic BUS-101/103/105 — 4 décembre 2026, 19:59 WAT

### Anomalies et cause évaluée

Les trois captures CORBA archivées à 12:16:26, 12:16:46 et 12:17:03 dans `artifacts/f5_stabilization_2quater/live-observation.txt` montrent des coordonnées fixes pour BUS-101/103/105 (respectivement (120,520), (150,180), (220,620)) alors que leurs `lastUpdated` avancent à chaque sample. BUS-102/104/106 se déplacent dans les mêmes samples. Les bus impairs sont sur L1/L2/L3, `EN_SERVICE`, et leurs cibles sont ST-2/ST-10/ST-2.

Le code explique ce contraste comme un comportement d’attente/repositionnement planifié : DataSeeder place les impairs à l’origine et planifie leurs courses pour le lendemain à 06:00 ; les profils du Simulator ont `startIndex=0`. SimulatedBus garde alors leur position à l’origine en phase WAITING avant le départ. Les pairs commencent à un autre index (2/3) et se repositionnent vers l’origine planifiée ; ils peuvent donc avancer avant leur course. Le probe historique indique que BUS-103 n’a pas d’ETA live (arrivée planifiée uniquement), ce qui est cohérent avant le départ.

Ce diagnostic décrit les preuves historiques et le code, pas la valeur live actuelle. Aucun défaut propre à l’un des trois bus n’a été démontré ; aucune correction métier n’a été appliquée. Control Center et Passenger appellent des méthodes CORBA distinctes mais mappées sur le même NetworkRepository. Leurs modèles réinjectent les DTO reçus et déclenchent les rafraîchissements UI (environ 1,2 s Control Center, 2 s Passenger). Aucun filtrage particulier des bus impairs n’a été trouvé. Comme les deux vues live ne pouvaient pas être inspectées, l’endroit exact d’une divergence actuelle dans l’écran reste impossible à établir.

### Vérifications récentes

- Java 8 : `1.8.0_202-b08`, 64-bit, vérifié avec le chemin JDK explicite.
- Tests ciblés : `mvn -pl citymove-server,citymove-simulator,citymove-clients -am '-Dtest=PassengerEtaTest,PassengerScheduledArrivalsTest,CorbaServantsTest,SimulatedBusGpsTest,PassengerArrivalDisplayTest,PassengerScheduledArrivalDisplayTest,PassengerScheduledTripDisplayTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` → BUILD SUCCESS, 41 tests, 0 échec et 0 erreur (server 17, Simulator 12, clients 12). Tests non live, sans preuve de synchronisation des fenêtres actives.
- Packaging : `mvn -pl citymove-server,citymove-simulator,citymove-clients,citymove-launcher -am -DskipTests package` → BUILD SUCCESS, sept modules, sans `mvn clean`. Shade affiche des avertissements de recouvrement de ressources (LICENSE/NOTICE/MANIFEST/module-info) ; compilation CORBA interne et unchecked également signalés, sans échec.
- Aucun code/configuration/donnée métier modifié.

### Limite bloquant la validation live

L’utilisateur a autorisé `Start` dans l’instance Simulator existante. Sa fenêtre était minimisée. L’API de contrôle UI a refusé de lire son état et mentionne `activate_window`/`get_window`, qui ne sont pas exposées dans les outils documentés. Je n’ai pas contourné cette limite, restauré la fenêtre par un outil non documenté, ni cliqué aveuglément, car je dois d’abord exclure un moteur déjà actif. Aucun nouvel ACK ni échantillon live n’a donc été acquis ; les trois services CORBA, TCP, JMS, ETA/horaires, et l’affichage des six bus dans les deux interfaces restent non validés dans l’état actuel. Aucun service n’a été démarré/redémarré/arrêté ; aucun message JMS n’a été publié/consommé.

Prochaine étape nécessaire : l’utilisateur restaure la fenêtre Simulator déjà ouverte et confirme qu’elle est visible ; je contrôle d’abord si la simulation est arrêtée, puis utilise Start uniquement si cela ne crée pas de seconde simulation. Les autres services restent intacts.

**Verdict actuel : NON VALIDÉ.** Les preuves historiques/exécutions testées n’établissent pas l’intégration live actuelle ni la divergence UI demandée.

## Validation finale read-only — 4 décembre 2026, 20:10 WAT

### Observations live accessibles et limites

- **Processus/ports :** les commandes Windows ordinaires `Get-CimInstance Win32_Process` et `Get-NetTCPConnection` ont échoué avec « L’accès à une ressource CIM n’était pas disponible pour le client ». Aucun PID, exécutable, ligne de commande, port écouteur ou socket établi n’est authentifié par cette mission. Les identifiants numériques de `listWindows()` sont des handles de fenêtre, pas des PID.
- **Fenêtres :** l’inventaire en lecture seule liste Bus Simulator, Control Center, Passenger, Launcher et `CityMove | Scheduled Trips`, tous sous le chemin Java 8. L’AX de Control Center et Passenger a retourné « window is minimized ». L’AX du Simulator expose seulement la barre de titre et le bouton Restaurer ; la capture de bureau courante montre le navigateur/Codex au premier plan, pas le contenu du Simulator. Aucun contrôle n’a été cliqué ni aucune fenêtre activée. L’utilisateur indique que le compteur de messages Simulator augmente et que six bus sont visibles dans Control Center ; cette déclaration est consignée mais n’a pas pu être corroborée par les outils d’observation de cette session.
- **Journaux accessibles :** le journal serveur du lancement à 19:01 contient READY puis six avertissements d’absence de télémétrie à 19:01:42. Les journaux de démarrage Simulator, Control Center et Passenger sont vides ; cela ne prouve aucun fonctionnement courant. Le journal ActiveMQ s’arrête à 19:30 dans l’artefact observé et contient des échecs de connexions clients. Ces journaux ne reflètent pas nécessairement les fenêtres/services actuels.
- **CORBA :** le probe existant `LiveCorbaProbe` exécuté sous JDK 8 à 20:10:37 a échoué sur `localhost:1050` avec `java.net.SocketException: Permission denied: connect`. Aucun binding, bus ou ETA courant n’a été obtenu.
- **JMS :** le probe existant `ReadOnlyJmsProbe`, qui se connecte et résout le topic/queue sans démarrer de consommateur, a échoué sur `tcp://localhost:61616` avec `Permission denied: connect`. Aucun message n’a été consommé ou publié ; la résolution actuelle des destinations n’est pas vérifiée.
- **TCP/ACK :** aucune connexion TCP ni compteur ACK courant n’a pu être lu par API ; le journal Simulator courant n’apporte pas ces valeurs. Les sondes socket nécessaires sont bloquées par la même restriction d’accès. Aucun échantillon live espacé de 60 secondes n’a été pris dans cette phase.

### Tableau des six bus — dernière preuve archivée, pas état actuel

Les valeurs ci-dessous proviennent du dernier échantillon historique de `live-observation.txt` à 12:17:04.442–.444 WAT. Elles ne constituent pas la télémétrie de 20:10.

| Bus | Ligne | Coordonnées historiques | Statut historique | Cible historique | Dernier timestamp archivé | Évolution dans les 3 échantillons historiques | Course / ETA historiques |
|---|---|---:|---|---|---|---|---|
| BUS-101 | L1 | (120.0, 520.0) | EN_SERVICE | ST-2 | 12:17:04.442 | Fixe, timestamp avancé | DEMO-L1-101, départ 5 déc. 06:00 WAT ; ETA live non rapporté |
| BUS-102 | L1 | (552.46, 251.52) | EN_SERVICE | ST-3 | 12:17:04.469 | Coordonnées changeantes | DEMO-L1-102, départ 5 déc. 06:15 WAT ; ETA live à ST-3 observé à 12:24 (25 min) |
| BUS-103 | L2 | (150.0, 180.0) | EN_SERVICE | ST-10 | 12:17:04.442 | Fixe, timestamp avancé | DEMO-L2-103, départ 5 déc. 06:00 WAT ; arrivée planifiée à ST-10, `etaAvailable=false` |
| BUS-104 | L2 | (639.04, 504.32) | EN_SERVICE | ST-7 | 12:17:04.442 | Coordonnées changeantes | DEMO-L2-104, départ 5 déc. 06:15 WAT ; ETA live observé à ST-10 (17 min) à 12:24 |
| BUS-105 | L3 | (220.0, 620.0) | EN_SERVICE | ST-2 | 12:17:04.442 | Fixe, timestamp avancé | DEMO-L3-105, départ 5 déc. 06:00 WAT ; pas d’ETA live archivé |
| BUS-106 | L3 | (789.00, 355.29) | EN_SERVICE | ST-12 | 12:17:04.444 | Coordonnées changeantes | DEMO-L3-106, départ 5 déc. 06:15 WAT ; pas d’ETA live archivé dans ces sondes |

L’hypothèse principale, soutenue par le code, est que les bus impairs sont déjà à l’origine planifiée (index 0) et attendent l’heure de départ ; les pairs commencent plus loin sur leur ligne et se repositionnent, d’où leur mouvement avant départ. Leurs timestamps historiques se rafraîchissent, ce qui n’évoquait pas alors une télémétrie complètement bloquée. Cette hypothèse n’établit pas leur état présent et ne permet pas de qualifier aujourd’hui la fraîcheur des données.

### Comparaison applicative et cohérence

Le code Control Center lit `getFleetSnapshot()` et interroge les ETA Passenger à partir des stations cibles ; son modèle de table est remplacé et notifie Swing à chaque polling (~1,2 s). Passenger lit chaque ligne via `getBusesForLine()`, puis met à jour ses DTO et cartes (~2 s). Les deux vues proviennent des servants CORBA qui mappent le même dépôt serveur ; aucun filtrage par identifiant BUS-101/103/105 n’a été trouvé dans ces chemins. Les services sont distincts, et la cohérence courante ne peut pas être confirmée sans lire les deux interfaces et le serveur à la même période. Les fenêtres étant minimisées pour l’API de lecture, la comparaison visuelle courante n’a pas eu lieu.

### Tests et packaging

Les tests ciblés exécutés le 4 décembre sous `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe` (Java 1.8.0_202-b08, 64-bit) ont réussi : 41 tests, 0 failure, 0 error, portant sur servants/ETA, horaires planifiés, progression GPS Simulator et rendu d’arrivée Passenger. La commande et le résultat détaillés figurent dans l’appendice précédent de ce rapport. Le packaging sans `clean` des sept modules (`citymove-server`, `citymove-simulator`, `citymove-clients`, `citymove-launcher` et dépendances du réacteur) a produit `BUILD SUCCESS`; les avertissements Shade de ressources recouvrantes n’ont pas empêché le build.

### Anomalies, hypothèses et décision

- **Anomalie observée dans les artefacts précédents :** les coordonnées des trois bus impairs ne bougeaient pas durant trois captures, alors que les timestamps continuaient à avancer et que les bus pairs changeaient de coordonnées.
- **Cause probable, pas anomalie confirmée :** attente normale des courses futures à l’origine vs repositionnement des pairs. Le comportement est cohérent avec `DataSeeder`, `BusRoute` et `SimulatedBus`.
- **Anomalie live actuelle :** aucune déterminée ; les valeurs live ne sont pas accessibles.
- **Corrections :** aucune. Aucun source, configuration, donnée métier ou processus n’a été modifié.
- **Étape encore nécessaire :** l’utilisateur a proposé d’afficher Control Center et Passenger dans la session UI. Après confirmation que les fenêtres sont au premier plan, je pourrai lire leurs contenus sans utiliser leurs contrôles. L’action Start du Simulator n’est pas nécessaire selon l’état rapporté (Stop/Pause présents et compteur croissant) et n’a pas été utilisée.

**Verdict à 20:10 WAT : NON VALIDÉ.** Les éléments historiques indiquent une simulation fonctionnelle à 12:17, mais processus/ports, ACK et télémétrie actuels, CORBA, JMS et cohérence live des deux interfaces restent non vérifiés ou bloqués par les refus d’accès. Ne pas clôturer F5 et ne pas commencer F5F sur cette base.

## Observation visuelle read-only des interfaces — 4 décembre 2026, 20:25 WAT

L’accès visuel a été réessayé après que l’utilisateur a indiqué avoir affiché les fenêtres. Aucun contrôle, bouton, ligne, onglet ou menu métier n’a été cliqué. Les screenshots natifs ont permis de voir Passenger au premier plan et Control Center derrière, partiellement recouvert. Le titre/handle de fenêtre ne fournit pas le PID.

### Passenger

- L’en-tête indique `Live data` et `Updated 20:24` ; la page Home indique 3 lignes, 6 bus actifs, 0 bus retardé. C’est l’état agrégé affiché par l’interface, pas une lecture indépendante du serveur.
- La carte de réseau montre les six marqueurs identifiés BUS-101 à BUS-106. Elle montre BUS-101 près de Gare Centrale, BUS-103 près de Port Commercial et BUS-105 près de Parc Urbain, positions cohérentes visuellement avec leurs stations d’origine attendues. La carte ne donne pas les `lastUpdated` individuels et les labels se chevauchent, donc elle ne suffit pas à mesurer l’évolution précise de chaque position.
- La ligne 1 étant celle déjà sélectionnée (aucun changement d’onglet ou de filtre effectué), la liste visible montre BUS-101 et BUS-102, tous deux `In service`, prochaine station Place République, ETA `—`. Le panneau des arrêts indique `No bus expected` et `Arrival estimate unavailable` ; les prochaines arrivées sont également `—`. Cela ne signifie pas que les six autres n’existent pas : cette liste est filtrée par ligne.
- La fenêtre ne montre pas dans son état visible les lignes 2 et 3 en détail ; je n’ai pas changé la ligne sélectionnée.

### Control Center

- Le bus sélectionné est BUS-101, étiquette `Active`, ligne 1, position affichée `(120.0, 520.0)`, vitesse `30 km/h`, prochaine station `Place Republique`, ETA `—`.
- Les compteurs visibles `BROKEN DOWN` et `OFFLINE` valent chacun 0. Les autres bus sont visibles sur la carte/la table, mais la fenêtre Passenger recouvre une partie du tableau et les détails ligne par ligne ne sont pas tous lisibles dans la capture.
- Le volet `Alerts & incidents` affiche plusieurs entrées ouvertes, dont des événements BUS-103/BUS-104/BUS-105 de transition `EN_SERVICE -> HORS_LIGNE`, étiquetés environ `44m ago`. Ce sont des événements/incidents historiques affichés dans la liste ; ils ne prouvent pas à eux seuls un statut hors ligne courant. Le compteur OFFLINE visible à zéro et l’agrégat Passenger à six actifs suggèrent plutôt une récupération, mais sans vue complète ou réponse CORBA courante ceci reste une interprétation.

### Tableau des bus — ce qui est établi à l’écran

| Bus | Preuve visuelle courante | ETA visible | Timestamp individuel | Interprétation de départ |
|---|---|---|---|---|
| BUS-101 | Passenger : `In service`, L1, prochaine Place République. Control : `Active`, (120.0,520.0), 30 km/h, même station cible | `—` dans les deux vues visibles | Non affiché | Position à l’origine L1 ; course de démonstration antérieurement planifiée à 06:00 le 5 déc. ; attente normale très plausible à 20:24 le 4 déc. |
| BUS-102 | Passenger : `In service`, L1, prochaine Place République ; marqueur sur la carte | `—` | Non affiché | Course antérieurement planifiée à 06:15 le 5 déc. ; le mouvement historique correspond au repositionnement |
| BUS-103 | Identifiant/marker visible sur la carte près de Port Commercial ; alerte de transition offline historique dans Control Center | Pas affiché dans ligne 1 ; ancienne lecture historique : pas d’ETA live, horaire planifié | Non affiché | Origine L2 et départ futur à 06:00 précédemment établis ; attente normale probable, statut courant individuel non confirmé |
| BUS-104 | Identifiant/marker visible sur la carte ; alerte de transition offline historique dans Control Center | Pas affiché, ligne 2 non sélectionnée | Non affiché | Départ futur à 06:15 précédemment établi ; aucune mesure live individuelle actuelle |
| BUS-105 | Identifiant/marker visible sur la carte près de Parc Urbain ; alerte de transition offline historique dans Control Center | Pas affiché, ligne 3 non sélectionnée | Non affiché | Origine L3 et départ futur à 06:00 précédemment établis ; attente normale probable, statut courant individuel non confirmé |
| BUS-106 | Identifiant/marker visible sur la carte | Pas affiché, ligne 3 non sélectionnée | Non affiché | Départ futur à 06:15 précédemment établi ; aucune mesure live individuelle actuelle |

Les horaires du tableau proviennent du dernier probe CORBA réussi archivé avant cette observation, pas d’une lecture courante. Au moment de l’écran (~20:24 WAT le 4 décembre), les départs du lendemain restent futurs. Le rapprochement des positions des trois bus impairs avec les origines, les ETA absents et les départs futurs supporte l’hypothèse d’attente normale ; il ne prouve pas leurs timestamps/cadence actuels ni l’absence de blocage logiciel.

### Sondes système pendant cette reprise

- Les requêtes `Get-CimInstance Win32_Process` et `Get-NetTCPConnection` exécutées à 20:09:39 WAT ont été refusées : ressource CIM indisponible pour le client. Aucun PID, chemin/commande JVM, listener ou socket établi n’a été obtenu ; les handles des fenêtres ne sont pas des PID.
- Le probe CORBA read-only `LiveCorbaProbe` a échoué à 20:10:37 sur `localhost:1050` avec `SocketException: Permission denied: connect`.
- Le probe JMS `ReadOnlyJmsProbe` a échoué sur `tcp://localhost:61616` avec `SocketException: Permission denied: connect`, avant toute résolution de destinations. Il ne crée pas de consommateur et aucun message métier n’a été consommé ou publié.
- En conséquence, aucun échantillon serveur récent, évolution coordonnées/timestamps, ACK TCP, valeur CORBA courante, ETA live actuel ou résolution JMS actuelle n’est vérifié. Le journal serveur accessible reste ancien (READY et six avertissements de 19:01), le journal Simulator est vide, et le journal ActiveMQ accessible porte des écritures jusqu’à 19:30 ; ces logs ne démontrent pas l’état live de 20:25.

### Verdict révisé

Aucun contrôle n’a été actionné et aucun fichier source/configuration/donnée métier n’a été modifié. Les vues actuelles apportent une preuve visuelle partielle : six identifiants sur la carte Passenger, agrégat `6 active`, et données détaillées concordantes pour BUS-101 entre Passenger et Control Center. L’hypothèse d’attente planifiée des BUS-101/103/105 est cohérente avec leurs positions visibles et les anciennes courses futures. Les autres détails individuels, les timestamps, ACK/TCP, CORBA/JMS courants et l’identité des processus restent inaccessibles à cause des restrictions de capture/CIM/socket.

**Verdict à 20:25 WAT : NON VALIDÉ.** Ces preuves partielles ne suffisent pas à certifier les six bus et l’intégration serveur/Control Center/Passenger. F5 ne peut pas être déclarée terminée et F5F reste non démarrée.

## Campagne F5 finale — observations live read-only, 4 décembre 2026, 20:35 WAT

Cette section est l’évaluation la plus récente et remplace les verdicts intermédiaires antérieurs de ce rapport. Les anciennes preuves restent historiques et inchangées. Aucune action métier n’a été utilisée : pas de Start/Stop/Pause, pas de Start All, aucun redémarrage, aucune publication/consommation JMS et aucune modification de sources/configuration/données.

### Simulator et TCP

- Capture UI du Simulator : `Simulation running`, `TCP connected`, `Telemetry Transmitting`, serveur `localhost:9090`, `6 of 6 selected`; les six lignes sont `Active`. Les boutons Start/Resume sont désactivés et Pause/Stop affichés actifs ; aucun de ces boutons n’a été utilisé.
- Le dernier timestamp global `Last position sent` lu à l’écran était `20:33:09` WAT, avec `Messages sent: 16 587`. Captures successives : 15 453 à 20:30:14, 15 651 à 20:30:32, 15 717 à 20:30:43, 15 843 à 20:31:04, 16 287 à 20:32:19, 16 521 à 20:32:58 et 16 587 à 20:33:09. Le premier intervalle 20:29:58–20:30:14 affichait encore 15 453 ; les captures suivantes montrent une progression soutenue. Dans `BusFleetSimulator`, le compteur est incrémenté après réponse TCP positive du serveur (`response.isSuccess()`), ce qui rend cette progression une preuve d’ACK positifs, et non seulement de tentatives d’envoi.
- Le journal d’événements du Simulator affiche `Telemetry acknowledged by server` et, pour les bus planifiés, `Waiting for scheduled course` avec la précision `En attente de l’heure de départ prévue; aucune avance de l’horloge.`
- Le panel de mouvement du bus focalisé BUS-102 affichait (capture autour de 20:32 WAT) position `(120.0,520.0)`, prochaine station Place République, progression `0%`, phase `WAITING`; son compteur de messages commun continuait d’avancer. Cela montre qu’un bus peut être à l’arrêt en phase WAITING tout en émettant des télémétries acquittées. Le champ vitesse correspond alors à la vitesse nominale/configurée, pas à une preuve de déplacement.
- Le compteur et `Last position sent` sont globaux à la flotte. L’écran n’expose pas le timestamp serveur distinct de chaque bus ; la dernière télémétrie reçue par bus ne peut donc pas être datée individuellement ici.

### Control Center et Passenger

Captures read-only vers 20:31–20:33 WAT. Pour voir les fenêtres, seule l’action de fenêtre `Raise` et le défilement de la table/journal ont été employés ; aucun contrôle métier, sélection de bus, ligne ou station n’a été changé.

- Control Center : `Server connected`; flotte 6, Active 6, Delayed 0, Broken Down 0, Offline 0. Tableau des six bus :

| Bus | Ligne | Statut Control Center | Vitesse affichée | Prochaine station affichée | ETA affiché | Position/timestamp individuel dans cette vue |
|---|---|---|---:|---|---|---|
| BUS-101 | L1 | Active | 30 km/h | Place République | — | Pas de coordonnées/timestamp de ligne ; carte seulement |
| BUS-102 | L1 | Active | 33 km/h | Place République | — | Pas de coordonnées/timestamp de ligne ; carte seulement |
| BUS-103 | L2 | Active | 36 km/h | Marché Central | — | Pas de coordonnées/timestamp de ligne ; carte seulement |
| BUS-104 | L2 | Active | 30 km/h | Marché Central | — | Pas de coordonnées/timestamp de ligne ; carte seulement |
| BUS-105 | L3 | Active | 33 km/h | Place République | — | Pas de coordonnées/timestamp de ligne ; carte seulement |
| BUS-106 | L3 | Active | 36 km/h | Place République | — | Pas de coordonnées/timestamp de ligne ; carte seulement |

- Passenger : badge `Live data`, mise à jour UI `20:31`, 3 lignes, Active buses 6, Delayed buses 0. La carte expose les six identifiants BUS-101 à BUS-106. La ligne 1 déjà sélectionnée (aucun changement de filtre) affiche BUS-101 et BUS-102 `In service`, prochaine station Place République, ETA `—`; le panneau dit `No bus expected` et `Arrival estimate unavailable`. Les lignes 2/3 ne sont pas sélectionnées et leurs fiches Passenger n’ont donc pas été comparées individuellement.
- BUS-101 concorde entre les captures Control Center précédentes (position (120.0,520.0), 30 km/h, Place République, Active, ETA —) et Passenger (In service, Place République, ETA —). Le screenshot de Control Center a également affiché pour BUS-101 la position `(120.0,520.0)` ; c’est la seule coordonnée numérique lue en détail dans ces vues pendant cette campagne.
- Les vues ont des dates/rafraîchissements d’écran différents de quelques instants. Leur état agrégé concorde (six actifs, zéro retard/panne/hors ligne). Le détail ETA des lignes 2/3 n’est pas visible dans Passenger sans changer le filtre, action volontairement omise.

### BUS-101, BUS-103 et BUS-105 : attente planifiée ou blocage

- Le journal Simulator montre explicitement BUS-101 en `Waiting for scheduled course` pour `DEMO-L1-101`, BUS-103 pour `DEMO-L2-103`, BUS-105 pour `DEMO-L3-105`, avec message qu’aucune avance d’horloge n’est effectuée avant le départ planifié.
- Les départs archivés par le probe CORBA du 4 décembre à 12:17 sont le 5 décembre à 06:00 WAT pour les trois courses impaires ; les pairs BUS-102/104/106 ont 06:15 WAT. Le Simulator montre aussi pour les pairs les phases/événements de repositionnement non commercial puis `Waiting for scheduled course` pour les cours DEMO correspondants.
- Vers 20:31 le 4 décembre, les départs du 5 décembre restent futurs. Les positions des bus impairs sur la carte Passenger correspondent à leurs stations d’origine (Gare Centrale pour 101, Port Commercial pour 103, Parc Urbain pour 105). Control Center indique Active, prochaine station cohérente et ETA `—`; l’ETA Passenger de ligne 1 est également `—` et `No bus expected`.
- **Diagnostic étayé :** BUS-101/103/105 sont en attente normale de leur heure de départ, pas simplement déclarés actifs parce que leur identifiant est visible. L’événement de scheduler explicite, la date de départ future, le point d’origine sur carte et l’ETA absent concordent. Les messages continuent d’être acquittés au niveau de la flotte.
- Les dernières positions/timestamps serveur distincts de chacun des six bus ne sont pas visibles dans les écrans et le probe CORBA live est bloqué. Il ne faut pas extrapoler une cadence par bus du seul compteur global d’ACK.

### Administration, Launcher, processus, ports, CORBA et JMS

- L’inventaire de fenêtres contient `CityMove Launcher` et `CityMove | Scheduled Trips` (fenêtre possiblement associée au module Administration), mais les requêtes UI ont répondu `window is minimized` pour Launcher et Scheduled Trips. Les fenêtres n’ont pas été restaurées par un moyen non documenté ; les commandes MANAGED/EXTERNAL du Launcher et les données Administration ne sont donc pas inspectées dans cette campagne.
- Les identifiants de l’inventaire sont des handles de fenêtre, pas des PID. Les commandes Windows normales `Get-CimInstance Win32_Process` et `Get-NetTCPConnection` à 20:34:20 WAT ont échoué avec `L’accès à une ressource CIM n’était pas disponible pour le client.` PID, exécutable/commande des services, écouteurs 1049/1050/9090/61616 et connexions établies restent non vérifiés. Aucun ancien PID n’est utilisé comme preuve actuelle.
- Probe CORBA `LiveCorbaProbe` à 20:34:20 WAT : échec `java.net.SocketException: Permission denied: connect` sur `localhost:1050`. Le badge connecté et les appels affichés dans Control Center/Passenger démontrent une utilisation fonctionnelle de leurs voies applicatives à l’écran, mais ne remplacent pas la résolution indépendante du Naming Service et des trois bindings.
- Probe JMS strictement read-only `ReadOnlyJmsProbe` à 20:34:20 WAT : échec `java.net.SocketException: Permission denied: connect` sur `tcp://localhost:61616`, avant la résolution JNDI. Aucun message n’a été publié/consommé. Les alertes visibles dans Control Center et les alertes publiques Passenger sont des éléments d’interface, pas une preuve de résolution actuelle du topic et de la queue.
- Le journal de démarrage serveur reste celui de 19:01 : READY puis avertissements de télémétrie pour les six bus à 19:01:42. Le journal Simulator du Launcher est vide. Le journal ActiveMQ accessible porte des avertissements de connexions fermées et sa dernière écriture lors du contrôle était à 20:09 ; ces journaux ne fournissent pas une vue live serveur à 20:34. La progression du compteur Simulator et le message `Telemetry acknowledged by server` fournissent en revanche une preuve UI directe de réponses positives sur le flux TCP courant.

### Tests, packaging et changements

Les tests ciblés tracés plus tôt ce 4 décembre sous JDK `1.8.0_202-b08` ont réussi : 41 tests, 0 failure, 0 error, couvrant servants/ETA, horaires planifiés, progression GPS et rendu Passenger. Le packaging des sept modules avec `mvn -pl citymove-server,citymove-simulator,citymove-clients,citymove-launcher -am -DskipTests package` avait produit `BUILD SUCCESS` sans `mvn clean`; avertissements Shade de ressources superposées sans échec. Aucun test/package supplémentaire n’a été nécessaire car aucun fichier source n’a changé depuis.

Aucun code, POM, IDL, configuration ou donnée métier n’a été modifié. Aucun service/processus n’a été démarré, redémarré, arrêté ou tué. Aucun message JMS métier n’a été publié/consommé. F5F, F6 et commit Git n’ont pas été lancés.

### Décision finale

**PASS AVEC RÉSERVES.** Le trajet fonctionnel Simulator → TCP/ACK → vues CORBA Control Center/Passenger est démontré en live : compteur ACK croissant, `TCP connected`, six bus actifs visibles, données concordantes et attente planifiée explicitement journalisée pour BUS-101/103/105. Cela soutient le fonctionnement opérationnel de la flotte dans cette session.

La certification complète de stabilité reste réservée : identité/PID et ports non authentifiés (CIM refusé), probe indépendant des trois bindings CORBA refusé, JNDI JMS non résolu (connexion refusée), écrans Administration/Launcher minimisés, et timestamps/positions serveur par bus non disponibles. Ces points ne sont pas convertis en validations positives. F5 est classée PASS AVEC RÉSERVES, pas VALIDÉE sans réserve ; F5F ne doit pas commencer automatiquement.

## Décision de clôture F5 — 2026-12-04 20:41:06 WAT

### Décision

**PASS AVEC RÉSERVES.** Cette décision clôture documentairement la mission F5 dans la catégorie demandée ; elle ne transforme pas le résultat en VALIDÉ sans réserve et ne démarre aucune mission suivante.

### Preuves confirmées

- Le Bus Simulator était en état « Simulation running », « TCP connected » et « Telemetry Transmitting » vers localhost:9090.
- Son compteur global de messages acquittés a progressé de 15 453 à 16 587 entre les observations live ; l’interface affichait un « Last position sent » récent et le journal contenait « Telemetry acknowledged by server ». Selon le code déjà inspecté, le compteur croît après une réponse TCP positive.
- Les six bus BUS-101 à BUS-106 étaient visibles dans Control Center, tous Active, avec compteurs 6 actifs et 0 retardé, panne ou hors ligne. Passenger affichait Live data, six bus actifs et les six identifiants sur sa carte.
- Les données détaillées visibles pour BUS-101 concordaient entre Control Center et Passenger (en service/actif, Place République, ETA absent). Les ETA restaient absents pour les départs futurs.
- Le journal du Simulator indiquait explicitement l’attente d’une course planifiée pour BUS-101, BUS-103 et BUS-105 ; l’attente normale est cohérente avec les heures de départ du lendemain et leurs positions à l’origine. Aucun défaut fonctionnel de ces trois bus n’a été démontré.
- Les tests ciblés exécutés sous JDK 8 ont réussi (41 tests, 0 échec/erreur) et le packaging des sept modules a réussi sans mvn clean, selon les résultats antérieurs consignés dans ce rapport.

### Réserves et nature des limites

Les réserves ci-dessous sont des **limites de vérification d’accès**, pas des défauts fonctionnels démontrés :

- Windows a refusé l’accès CIM (« L’accès à une ressource CIM n’était pas disponible pour le client ») ; PID, commandes/exécutables et ports 1049/1050/9090/61616 n’ont pas été authentifiés indépendamment.
- Les sondes indépendantes CORBA sur localhost:1050 et JMS sur tcp://localhost:61616 ont reçu « Permission denied: connect ». Les trois bindings CORBA et la résolution JNDI actuelle de CityMoveAlerts/CityMoveIncidents restent donc non vérifiés par sonde directe. Aucun message JMS n’a été publié ni consommé.
- Les fenêtres Administration (CityMove | Scheduled Trips) et Launcher étaient minimisées pour l’API de lecture ; leurs vues et l’état MANAGED/EXTERNAL n’ont pas été inspectés.
- Les timestamps et coordonnées serveur individuels des six bus n’étaient pas lisibles dans les vues ; la preuve de progression TCP est globale à la flotte. Les vues Passenger des lignes 2 et 3 n’ont pas été sélectionnées.

Aucune anomalie fonctionnelle live supplémentaire n’a été confirmée. L’absence de vérification indépendante ne doit pas être convertie en succès implicite.

### Conditions à conserver pour F5F

- Garder le verdict F5 comme PASS AVEC RÉSERVES et reprendre ces réserves explicitement dans toute évaluation F5F.
- Ne pas considérer les sondes CORBA/JMS ou l’inventaire processus/ports comme validés ; ne pas citer les anciens PID comme preuve courante.
- Si une validation indépendante est requise, la faire uniquement lorsque les accès Windows/CIM et sockets normaux sont disponibles ; ne pas contourner une restriction.
- Les données par bus et les ETA Passenger des lignes 2 et 3 restent à observer si l’accès direct est possible sans action métier.
- Les tests Java 8 (41 tests) et le packaging sept modules sont des résultats confirmés antérieurs et n’ont pas été relancés lors de cette clôture documentaire.
- F5F n’est pas commencée. Ne pas démarrer automatiquement d’autres missions.

Cette clôture est documentaire uniquement : aucun code, POM, IDL, configuration ou donnée métier n’a été modifié ; aucun processus ou service n’a été démarré, arrêté ou redémarré ; aucun Start All ni commit Git n’a été exécuté.
