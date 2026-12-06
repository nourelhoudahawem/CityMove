# F5W — Validation intégrée finale de CityMove

**Date :** 5 décembre 2026, 20:31 (+01:00)  
**Verdict : PASS AVEC RÉSERVES**

## Synthèse

Les interfaces ouvertes sont connectées au serveur et les six courses sont chargées dans le Simulator. Les trois bus signalés (101, 103, 105) sont en attente de leurs départs du prochain jour de service, calculés à 06:00 Africa/Tunis; les trois autres sont prévus à 06:15. Le Simulator transmet de vraies télémétries TCP; Passenger n’invente pas d’ETA en l’absence d’un départ actif. Aucun code de l’application n’a été modifié pendant F5V/F5W.

La validation n’est pas complète par bus pour le runtime partagé : tous les ACK et coordonnées/timestamps individuels n’ont pas été capturés, le JAR réellement chargé par le Simulator ne peut pas être associé au processus, et le statut runtime ActiveMQ ainsi que les deux dernières lignes du Launcher n’ont pas été vérifiés directement. Les validations isolées CORBA/TCP/JMS réussissent et ne ciblent aucun service partagé.

## Vérifications runtime par technologie

| Technologie | Observation réelle | Tests isolés | Résultat |
| --- | --- | --- | --- |
| CORBA | Administration affiche Server connected, 6 bus, 3 lignes, 12 stations. Control Center est connecté et affiche 3 lignes/6 bus. Passenger affiche des données live. Le Launcher signalait ORBD et serveur RUNNING · MANAGED; le serveur indique TCP 9090 à l’écoute et AdminService répond. | CorbaProcessIntegrationTest : 1/1; vérifie ORBD, appels distants et opérations de courses sur un serveur temporaire. IntegratedServerProcessTest : 2/2, 0 échec, 0 ignoré. | Fonctionnement live confirmé pour les appels UI observés; essais interprocessus isolés réussis. |
| TCP | Le Simulator affiche TCP connected, Telemetry Transmitting, localhost:9090; compteur global 17 552 à 20:21:13 puis en hausse. Les journaux montrent un ACK serveur pour BUS-101 et BUS-104. L’ACK de chacun des six bus n’a pas été capturé. | TcpTelemetryServerTest : 7/7 après autorisation d’accès loopback hors sandbox. L’intégration isolée Simulator : 2/2. | TCP réel confirmé; corrélation individuelle incomplète. |
| JMS / ActiveMQ | Control Center affichait six événements réels Service restored récents. Aucun message de test n’a été envoyé au broker partagé. Le statut processus/port ActiveMQ n’a pas pu être relevé directement dans la partie visible du Launcher. | IntegratedServerProcessTest : 2/2 sur un broker mémoire de test et port éphémère. Le test JMS du full run a rapporté ses assertions avant un crash natif de la JVM forkée. | Émission/réception JMS confirmée sur le test isolé; santé actuelle du broker partagé non entièrement vérifiée. |

## Vérifications des interfaces

| Interface | Résultat observé |
| --- | --- |
| Launcher | Fenêtre ouverte, actualisation des états à 20:19. ORBD, Integrated Server, Simulator, Administration et Control Center apparaissaient RUNNING · MANAGED. Le code configure sept composants; Passenger et ActiveMQ n’étaient pas visibles dans la portion consultée. Start All et les boutons d’arrêt n’ont pas été utilisés. |
| Admin Dashboard | Connexion serveur active; 6 bus répartis sur 3 lignes, 12 stations; BUS-101/102 sur L1, BUS-103/104 sur L2, BUS-105/106 sur L3. La liste des heures de départ n’a pas été lue directement dans la vue Scheduled Trips durant cette session. |
| Control Center | Connexion serveur active, 3 lignes/6 bus; six notifications Service restored récentes visibles. La vue Fleet et ses six coordonnées n’ont pas été relevées une à une. |
| Passenger Dashboard | Live data, actualisé à 20:18; 3 lignes, 6 bus actifs, 0 bus en retard. Next arrival et ETA étaient indisponibles (—), sans ETA inventée pour les courses en attente. La position individuelle des six bus n’a pas été relevée dans cette vue. |
| Simulator | Six bus sélectionnés et six courses chargées à 19:22:19; simulation active, TCP connecté, télémétrie émise. BUS-106 était focalisé : WAITING, position (220.0, 620.0). Les événements du journal montraient les six tripId attendus et des transitions d’attente. |

## Résultat par bus dans l’instance ouverte

Le Simulator et les événements visibles établissent les associations des courses et l’état WAITING. La date du 6 décembre est le prochain jour de service calculé par DataSeeder à partir du 5 décembre après 06:00; l’heure exacte n’a pas été relue dans Admin en runtime. La dernière heure de position affichée par le Simulator est globale, pas par bus.

| Bus | Course | Départ attendu, heure locale | État observé | Position / dernier timestamp individuel | ACK individuel capturé |
| --- | --- | --- | --- | --- | --- |
| BUS-101 | DEMO-L1-101 | 2026-12-06 06:00 | WAITING | Non relevés; télémétrie globale récente | Oui |
| BUS-102 | DEMO-L1-102 | 2026-12-06 06:15 | WAITING | Non relevés; télémétrie globale récente | Non |
| BUS-103 | DEMO-L2-103 | 2026-12-06 06:00 | WAITING | Non relevés; télémétrie globale récente | Non |
| BUS-104 | DEMO-L2-104 | 2026-12-06 06:15 | WAITING | Non relevés; télémétrie globale récente | Oui |
| BUS-105 | DEMO-L3-105 | 2026-12-06 06:00 | WAITING | Non relevés; télémétrie globale récente | Non |
| BUS-106 | DEMO-L3-106 | 2026-12-06 06:15 | WAITING; bus focalisé | (220.0, 620.0); dernière heure individuelle non affichée | Non |

Tous les bus ne sont donc pas validés individuellement de bout en bout dans l’instance partagée. Le test isolé IntegratedServerProcessTest couvre en revanche les six courses planifiées au travers de TCP, CORBA et JMS.

## Tests et incidents d’environnement

JDK utilisé : C:/Program Files/Java/jdk1.8.0_202; Maven : D:/Apache/Maven/apache-maven-3.9.16. Aucun mvn clean n’a été exécuté.

- ScheduleLoadStateTest + SimulatedBusGpsTest : 21 réussis, 0 échec, 0 ignoré.
- Server ciblés (DemonstrationScheduleTest, PassengerEtaTest, PassengerScheduledArrivalsTest, TcpTelemetryServerTest) : 23 réussis au total après réexécution du test TCP hors sandbox. L’essai TCP initial dans le sandbox avait 5 erreurs SocketException: Permission denied: connect; la réexécution autorisée a passé 7/7.
- Clients ciblés (courses, compatibilité Passenger, ETA/retard, affichage, Control) : 29 réussis, 0 échec, 0 ignoré.
- CorbaProcessIntegrationTest : 1 réussi, 0 échec/ignoré.
- IntegratedServerProcessTest : 2 réussis, 0 échec/ignoré; broker de test sur port éphémère.
- Launcher : LauncherSmokeTest 1 réussi. ProcessSupervisorTest : 10 réussis, 3 échecs, 0 ignoré. Deux attentes d’arrêt d’enfants gérés ont reçu REFUSED_UNVERIFIED; le probe de port n’a pas pu confirmer un port ouvert. Cela concorde avec le refus CIM/inspection d’identité Windows et n’a pas été contourné.
- Premier mvn package avec tests : le reactor a été interrompu après le module Server. Maven a affiché 20 tests Server sans assertion en échec, puis la JVM forkée a crashé dans du code natif (EXCEPTION_INVALID_HANDLE, ntdll.dll) sur le thread ActiveMQ Transport Server pendant l’arrêt du broker de test. Le dump est citymove-server/target/surefire-reports/2026-12-05T20-23-17_674-jvmRun1.dumpstream; rapport JVM citymove-server/hs_err_pid3308.log. Les modules suivants n’ont pas été testés par cette invocation.
- mvn -pl citymove-ui,citymove-clients,citymove-simulator,citymove-launcher test sans -am a rencontré une dépendance locale périmée (AppConfig.corbaInitialHost/Port absents du JAR Common installé). La compilation reactor correcte et le packaging complet ci-dessous ont compilé les sources ensemble sans cette erreur.
- mvn package -DskipTests : reactor complet, 7/7 entrées SUCCESS. Les tests n’étaient pas relancés par cette commande; leurs résultats sont listés séparément ci-dessus.

### JAR présents après packaging

| Module | Taille | SHA-256 |
| --- | ---: | --- |
| citymove-common | 130 675 octets | 75C98299ECE0F191D3EF9092075562A5F45C4940E31B38D9D3A7A8FB017B5197 |
| citymove-server | 81 738 octets | 8A24CD3D06A5B21D61CBEA5B1915ED886FA902831C06B9AD7E42F95D61F48981 |
| citymove-ui | 68 434 octets | A117F98B7A3C45590141E3986E6815767B8459FB5F516E01E27D03391171BCBF |
| citymove-clients | 223 120 octets | 0F86D4F45E32E7027D3CB823443558166A5A73D0A4DD589AEB1A28D716F45741 |
| citymove-simulator | 87 990 octets | 79D459520D3320090259ECCA8F1F027851AB3DE98238CDFDF0D5F833430FFA44 |
| citymove-launcher (assemblé) | 4 796 575 octets | BAFFA25E0A410BAE7464057F0B497A27BB2071CF2700DD7A45159ED4ED9B494F |

Le Shade Plugin a signalé des ressources et classes dupliquées ainsi que des module-info.class dans des dépendances; le packaging a néanmoins réussi. Le JAR Simulator garde son horodatage antérieur (19:12:15); le JAR assemblé Launcher a été écrit à 20:26:18. Aucun de ces horodatages ne prouve le JAR chargé par le Simulator déjà ouvert.

## Actions et limites

Aucun Start All, aucun arrêt/redémarrage de composant partagé, aucune modification d’horaire, aucune télémétrie artificielle, aucun faux événement JMS, aucune modification IDL/protocole/architecture, aucun commit/push et aucun travail F6. Le processus Simulator est marqué MANAGED par Launcher, mais Windows a refusé l’inventaire CIM; son exécutable est visible comme Java 8, tandis que son chemin de JAR et sa ligne de commande active restent invérifiables. Les captures d’écran des fenêtres n’ont pas été archivées comme fichiers dans artifacts/f5w.

Avant une démonstration complète, il reste à relire les six départs actuels depuis Admin, à capturer coordonnées/timestamps et ACK par bus dans Simulator/Control, à confirmer le statut ActiveMQ et les sept lignes Launcher, puis à observer la progression après les départs futurs. Tant que les bus attendent, Passenger ne doit pas afficher une ETA temps réel.

**Verdict F5W : PASS AVEC RÉSERVES.**
