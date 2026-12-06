# F5A — Récupération et audit visuel CityMove

**Date du relevé live :** 4 décembre 2026, 09:11 WAT (UTC+01:00)  
**Projet :** `D:\Projects\CityMove`  
**Décision : PASS AVEC RÉSERVES** — services et interfaces rétablis, télémétrie reçue pour les six bus, audit visuel effectué. L’ETA `0 min` de BUS-103 en attente à son origine est reproduit et confirmé comme anomalie.

## 1. Diagnostic et récupération

Le relevé préliminaire de 08:39 constatait l’absence des services et des fenêtres; il est historique et supersédé par le contrôle live de 08:52–09:07. Au relevé live :

| Composant | PID | Identité et constat |
|---|---:|---|
| ActiveMQ | 23980 | Java 8, ActiveMQ 5.16.8; listener `61616` actif. Conservé. |
| ORBD | 208 | `orbd.exe`, JDK 8; listener `1050` actif. Conservé. |
| Serveur intégré | 20396 | Java 8; `CityMoveIntegratedServer localhost 1050 9090`; listener `127.0.0.1:9090`. Conservé. |
| Administration | 26876 | `AdminDashboard`, Java 8. |
| Control Center | 11204 | `ControlDashboard`, Java 8; client ActiveMQ connecté d’après la négociation OpenWire au démarrage. |
| Passenger | 23320 | `PassengerDashboard`, Java 8; connexion ActiveMQ observée au démarrage. |
| Simulator | **18492** | `SimulatorDashboard`, Java 8; fenêtre active et simulation démarrée. |

Les processus partagent le Windows Session ID 10. Les quatre interfaces ont été démarrées dans des sessions de terminal PowerShell interactives conservées ouvertes (sessions de terminal : Admin 96008, Simulator 70819, Control Center 39020, Passenger 86673). Java 8 : `C:\Program Files\Java\jdk1.8.0_202`; Maven 3.9.16. La version Maven confirme Java 1.8.0_202 après préparation de `JAVA_HOME` et `PATH`.

Commande de lancement des dashboards (module et classe adaptés à chaque interface) : `mvn -pl citymove-clients org.codehaus.mojo:exec-maven-plugin:3.5.0:java -Dexec.mainClass=com.citymove.simulator.SimulatorDashboard -Dexec.cleanupDaemonThreads=false`. Le serveur déjà actif n’a pas été redémarré. Aucun `mvn clean`, build, changement de source, configuration, POM ou IDL n’a été effectué. Le bouton Start du Simulator a été actionné après son lancement.

CORBA répond : appel réel à `CityMoveAdminService.listAllBuses/listAllLines/listAllStations` — 6 bus, 3 lignes, 12 stations. ActiveMQ est à l’écoute et les deux clients concernés ont négocié une connexion. L’interface Simulator affiche `TCP connected`, `Simulation running` et `Telemetry Transmitting` sur `localhost:9090`.

## 2. Télémétrie, ACK et évolution réelle

Trois instantanés CORBA du repository serveur, espacés de 20 secondes, ont été lus entre 09:07:16 et 09:07:56. Les six `lastUpdated` avancent à chaque instantané et suivent l’heure Windows en WAT à environ 0–1 seconde près. Le temps Java affiché par `Date` et les millisecondes epoch converties donnent la même heure locale; aucun décalage d’horloge notable n’est constaté.

| Bus | Position à 09:07:16 | Position à 09:07:56 | `lastUpdated` final | Constat |
|---|---:|---:|---|---|
| BUS-101 | (120, 520) | (120, 520) | 09:07:56 | Heartbeats renouvelés; coordonnées stables, attente. |
| BUS-102 | (742.13, 200.53) | (710.05, 217.00) | 09:07:55 | Coordonnées changées; mouvement métier réel. |
| BUS-103 | (150, 180) | (150, 180) | 09:07:55 | Heartbeats renouvelés; coordonnées stables, attente. |
| BUS-104 | (620.01, 446.57) | (591.50, 430.40) | 09:07:55 | Coordonnées changées; mouvement métier réel. |
| BUS-105 | (220, 620) | (220, 620) | 09:07:55 | Heartbeats renouvelés; coordonnées stables, attente. |
| BUS-106 | (535.66, 494.66) | (499.12, 509.17) | 09:07:55 | Coordonnées changées; mouvement métier réel. |

**Interprétation des preuves :** l’ACK TCP affiché dans le journal du Simulator confirme la réponse acceptée au démarrage (BUS-101). Les `lastUpdated` reçus via CORBA qui se renouvellent ensuite pour les six bus prouvent la réception et l’enregistrement continus de trames, y compris pour les bus immobiles. Le compteur Simulator indiquait 1 710 messages à 09:02. `TCP connected` est l’état du client; le listener 9090 appartient au PID 20396. Un échantillonnage Windows lent du PID 18492 n’a pas capturé de socket `ESTABLISHED` simultanée (9 lectures), compatible avec les échanges courts suivis d’un ACK; ce contrôle de socket instantané reste donc limité. Aucun rejet n’apparaît dans le journal d’événements consulté, qui ne conserve toutefois que les entrées récentes de démarrage.

Un heartbeat accepté signifie ici un timestamp serveur renouvelé. Une connexion TCP active décrit l’état de transport affiché par le client. Une position modifiée exige des coordonnées différentes entre échantillons. Un mouvement métier est retenu seulement pour BUS-102/104/106, dont les coordonnées changent réellement; les compteurs de messages et heartbeats seuls ne démontrent pas un déplacement.

BUS-101 (`DEMO-L1-101`), BUS-103 (`DEMO-L2-103`) et BUS-105 (`DEMO-L3-105`) affichent `WAITING` dans le Simulator et restent aux coordonnées de leurs stations d’origine. Les horaires consultés affichent désormais leurs départs le 5 décembre à 06:00 WAT, donc après l’observation du 4 décembre à 09:07. Leur immobilité est normale avant départ. Le statut CORBA est `EN_SERVICE` et la vitesse configurée est non nulle; le DTO ne transporte pas le mode interne `WAITING`.

## 3. Interfaces, planning, carte et alertes

Les quatre fenêtres Administration, Control Center, Passenger et Simulator Dashboard ont été ouvertes et capturées. Administration affiche serveur connecté, 6 bus actifs, 3 lignes et 12 stations. Control Center affiche le serveur connecté, 6 actifs, 0 retardé/panne/hors ligne, la carte et le panneau `ALERTS & INCIDENTS via JMS` avec 24 ouverts. Passenger affiche les données live, les cartes de ligne, le planning, les stations et la carte. Les consoles Control Center et Passenger ont établi leurs connexions ActiveMQ; le panneau JMS de Control Center montre des événements `Service restored`.

Au relevé vers 09:01, les courses BUS-103 et BUS-104 à Port Commercial sont planifiées le 5 décembre à 06:00 et 06:15; Passenger indique 1261 et 1276 minutes avant ces départs. `ETA unavailable` / `Delay unavailable` pour ces courses planifiées est cohérent puisque la course n’a pas commencé. BUS-104, en progression, affiche une ETA live d’environ 12 minutes vers Port Commercial et 17 minutes dans l’appel CORBA échantillonné plus tard à 09:01:19; l’écart d’une minute est compatible avec l’actualisation et l’arrondi. Les cartes planifiées précisent les horaires, sans date explicite dans chaque carte : le contexte du lendemain doit être vérifié par le planning.

### Anomalie confirmée — priorité P2 : ETA BUS-103 à 0 min en `WAITING`

Le cas historique est reproduit. Sur Passenger (ligne 2 et station Port Commercial / ST-5), BUS-103 affiche `0 min` et une arrivée estimée imminente alors qu’il est encore à l’origine, coordonnées `(150,180)`, en `WAITING`, et que son prochain départ commercial est le lendemain à 06:00. Le tableau distingue l’horaire planifié de l’ETA live, mais le bandeau `Next arrival` conserve l’ambiguïté. Les données disponibles ne justifient pas de présenter cette valeur comme une arrivée imminente.

La cause apparente est cohérente avec l’implémentation consultée : `PassengerServiceServant.isEligible()` filtre le statut `EN_SERVICE/EN_RETARD`, la vitesse positive et la ligne (lignes 187–192), sans tenir compte du mode `WAITING` ou de la course active. `estimateMinutes()` envoie ensuite position, cible et station à `NetworkGeometry.remainingDistance()` (lignes 194–212); depuis la station d’origine, cette géométrie fournit 0 pour l’origine. Ceci est une explication fondée sur le code et l’état live, non une correction appliquée. Aucune anomalie n’a été corrigée.

## 4. Audit visuel et comparaison F4I

À 1139×714, le thème bleu marine/turquoise, les couleurs des lignes, la typographie sans empattement et les badges verts restent cohérents avec F4I. Les quatre navigations sont cohérentes. À cette taille, Administration tronque les listes d’arrêts, Control Center répartit flotte et incidents dans des panneaux défilants, et Simulator présente un journal dense. Les tableaux Passenger restent lisibles mais compacts. Les cartes montrent BUS-103 à Port Commercial et BUS-104 sur son trajet.

Les captures F4I historiques du 3 décembre étaient en 1920×1080. Elles montraient déjà BUS-103 à 0 min à Port Commercial, avec `SCHED. LEFT 387 min`; la capture F5A indique 1261 min jusqu’au départ du lendemain et reproduit le même 0 live. La différence du temps restant s’explique par le passage au lendemain et l’heure du relevé. Les états de flotte, couleurs, cartes, barre de navigation et panneaux d’alerte restent semblables. Captures historiques : [Passenger Stations F4I](../f4i/passenger_stations_l2.png), [Simulator F4I](../f4i/simulator_live.png), [Administration F4I](../f4i/admin_live.png), [Control Center F4I](../f4i/control_live.png).

### Captures fraîches F5A

- Administration : [admin_f5a.jpg](admin_f5a.jpg) (capture initiale avant démarrage : [admin_f5a_initial.jpg](admin_f5a_initial.jpg)).
- Control Center et alertes JMS : [control_f5a.jpg](control_f5a.jpg) (carte/fleet initiale : [control_f5a_initial.jpg](control_f5a_initial.jpg)).
- Simulator actif : [simulator_final_f5a.jpg](simulator_final_f5a.jpg); vue BUS-103 `WAITING` à (150,180), TCP connecté et télémétrie en émission : [simulator_bus103_f5a.jpg](simulator_bus103_f5a.jpg); journal ACK/attente : [simulator_event_log_f5a.jpg](simulator_event_log_f5a.jpg).
- Passenger accueil : [passenger_home_f5a.jpg](passenger_home_f5a.jpg); BUS-103 ligne 2 : [passenger_line2_f5a.jpg](passenger_line2_f5a.jpg); planning : [passenger_planning_l2_f5a.jpg](passenger_planning_l2_f5a.jpg); ETA/stations : [passenger_stations_l2_f5a.jpg](passenger_stations_l2_f5a.jpg); carte : [passenger_map_f5a.jpg](passenger_map_f5a.jpg).

## 5. Résultats, réserves et décision

Les tests ciblés précédemment exécutés et consignés dans F4I restent les seuls résultats de tests disponibles : `PassengerScheduledTripDisplayTest` 3/3, `SixBusSimulatorTcpIntegrationTest` 4/4, `TcpTelemetryServerTest` 7/7. Aucun test et aucun build n’ont été relancés pour F5A.

Réserves : le socket `ESTABLISHED` éphémère n’a pas été observé directement pendant les 9 requêtes Windows; l’ACK initial et les six mises à jour serveur constituent les preuves de flux TCP accepté. Les journaux ne fournissent pas un historique exhaustif des rejets pendant toute l’observation. Les captures sont plus petites que celles de F4I. Le détail des alertes JMS a été inspecté dans Control Center, pas le contenu de chaque message dans chaque écran.

**Décision finale : PASS AVEC RÉSERVES.** L’environnement est opérationnel, les quatre interfaces sont disponibles et la télémétrie réelle des six bus est récente; le mouvement est confirmé pour BUS-102/104/106. L’anomalie BUS-103 `0 min` en attente est confirmée et doit être soumise à approbation avant tout changement. Aucun code/configuration n’a été modifié; aucun service n’a été arrêté; F5B n’a pas commencé. Le rapport est livré pour approbation utilisateur.


