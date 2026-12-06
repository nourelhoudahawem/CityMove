# F4I — Reprise et validation live de CityMove

**Date :** 3 décembre 2026, 23:17 – 23:36 (heure locale, Africa/Lagos / +01:00)  
**Projet :** `D:\Projects\CityMove`  
**Statut des phases F4I antérieures : PASS (historique)**  
**Décision F4I-V (3 décembre 2026) : NON VALIDÉE POUR CLÔTURE à ce relevé — le Simulator PID 16740 était introuvable et les télémétries étaient figées.**  
**Décision F4I-W (4 décembre 2026, 00:14 WAT) : PASS — Simulator PID 29292 actif dans le terminal interactif, sockets TCP ESTABLISHED capturés, CORBA disponible et télémétrie récente des six bus pendant l'observation de deux minutes.**

---

## 1. Cause exacte de l'erreur `Permission denied`

L'erreur précédente :

```text
java.net.SocketException: Permission denied: connect
```

ainsi que les symptômes associés (`Simulation stopped`, `TCP disconnected`, `Messages sent 0`, `CORBA unavailable`) provenaient exclusivement de l'**exécution dans le sandbox standard d'Antigravity** (`BypassSandbox: false`), qui isole la pile réseau Windows et bloque les connexions socket locales (loopback `127.0.0.1` / `localhost` vers les ports `1050` et `9090`).

Reproduction confirmée lors du diagnostic initial (Phase A/B) :
- Dans le sandbox, `netstat -ano` et `Get-Process` ne voyaient pas les processus hôtes et le probe CORBA `jjs` vers `localhost:1050` a échoué avec exactement `org.omg.CORBA.COMM_FAILURE` causé par `java.net.SocketException: Permission denied: connect` à `sun.nio.ch.Net.connect0`.
- Aucune erreur de code, de configuration (`AppConfig`), ni de port serveur n'était en cause : les classes compilées de `citymove-simulator` (`SimulatedBus.class` compilé le `03/12/2026 22:16:20`, `citymove-simulator-1.0.0-SNAPSHOT.jar` empaqueté le `03/12/2026 22:29:41`) intégraient déjà les corrections F4G.

---

## 2. Solution appliquée et lancement du Simulator

Aucune modification du code source, des contrats CORBA/IDL/TCP/JMS ou des POM n'a été effectuée.

- **Solution :** Exécution du Simulator hors sandbox (`BypassSandbox: true` via tâche daemon `task-83`) avec sélection explicite d'Oracle JDK 8 et Maven 3.9.16 (le shell système pointait par défaut vers JDK 17 dans `JAVA_HOME`).
- **Java utilisé :** `C:\Program Files\Java\jdk1.8.0_202` (`java version "1.8.0_202"`, Java HotSpot 64-Bit Server VM 25.202-b08).
- **Maven :** `D:\Apache\Maven\apache-maven-3.9.16` (avec `MAVEN_OPTS=-Dmaven.repo.local=D:\MavenCache\repository -Djava.io.tmpdir=D:\Temp`).
- **Module et classe Main :** `citymove-simulator`, `com.citymove.simulator.SimulatorDashboard`.
- **Commande exacte de lancement :**

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk1.8.0_202'
$env:Path = 'C:\Program Files\Java\jdk1.8.0_202\bin;D:\Apache\Maven\apache-maven-3.9.16\bin;' + $env:Path
Set-Location 'D:\Projects\CityMove'
mvn -pl citymove-simulator org.codehaus.mojo:exec-maven-plugin:3.5.0:java "-Dexec.mainClass=com.citymove.simulator.SimulatorDashboard" "-Dexec.cleanupDaemonThreads=false"
```

- **PID du Simulator :** `16740` (`java.exe`, session `8`, fenêtre `HWND 526516`, titre `CityMove | Bus Simulator`, unique instance Simulator active).

---

## 3. État des services partagés et applications clientes

Aucun des trois services partagés n'a été arrêté ni redémarré.

| Composant | PID | Rôle / Commande vérifiée | Ports / État |
|---|---:|---|---|
| ActiveMQ 5.16.8 | 23836 | `activemq.jar start` (JDK 8) | Actif, écoute sur `0.0.0.0:61616` et `[::]:61616` ; connexions établies vers `3672`, `21712`, `15580`, `24424` |
| ORBD | 14044 | `orbd.exe -ORBInitialHost localhost -ORBInitialPort 1050` | Actif, écoute sur `0.0.0.0:1050` et `[::]:1050` ; connexions établies vers `3672`, `21712`, `26784` |
| CityMoveIntegratedServer | 3672 | `com.citymove.server.CityMoveIntegratedServer localhost 1050 9090` | Actif, écoute TCP sur `127.0.0.1:9090` ; connecté à ORBD (`1050`) et ActiveMQ (`61616`) |
| Administration | 26784 | `com.citymove.clients.admin.AdminDashboard` | Actif, connecté à ORBD (`1050`) |
| Control Center | 21712 | `com.citymove.clients.control.ControlDashboard` | Actif, connecté à ORBD (`1050`) et ActiveMQ (`61616`) |
| Passenger (x2 préexistants) | 15580, 24424 | `com.citymove.clients.passenger.PassengerDashboard` | Actifs, connectés à ActiveMQ (`61616`) |
| Simulator | 16740 | `com.citymove.simulator.SimulatorDashboard` | Actif, lancé en F4I (unique instance) |

---

## 4. Connexions CORBA et TCP

- **Connexion CORBA (`localhost:1050`) :** Validée au démarrage du Simulator (`loadBackendLines()`), avec chargement des 3 lignes (`L1`, `L2`, `L3`), des 12 stations, des 6 bus et des 6 courses planifiées (`DEMO-L1-101`, `DEMO-L1-102`, `DEMO-L2-103`, `DEMO-L2-104`, `DEMO-L3-105`, `DEMO-L3-106`) sans message `CORBA unavailable`.
- **Connexion TCP (`localhost:9090`) :** Validée après démarrage de la simulation depuis l'interface Simulator : badge `Simulation running` / `TCP connected`, `TCP status: Connected`, `Telemetry: Transmitting`, `Server: localhost:9090`, `Messages sent: 516` à `23:31:50` (capture `simulator_live.png`).

---

## 5. Résultats live des six bus et évolution des positions

Baseline avant lancement (probe CORBA à `23:22:11`) : tous les bus étaient `HORS_LIGNE` avec des horodatages datant de `21:36:17` ou `21:44:04`.

Relevés live après démarrage du Simulator (probes CORBA à `23:30:52`, `23:31:17` et `23:34:21`) :

| Bus | Ligne | État | Station / Cible | Position initiale (23:22:11) | Position intermédiaire (23:30:52) | Position finale relevée (23:34:21) | Dernière télémétrie | Évolution & comportement |
|---|---|---|---|---|---|---|---|---|
| `BUS-101` | L1 | `EN_SERVICE` | Origine `ST-1` → cible `ST-2` | `(120.00, 520.00)` | `(120.00, 520.00)` | `(120.00, 520.00)` | `23:34:21.586` | Heartbeat stationnaire en phase `WAITING` (départ `DEMO-L1-101` le 04/12 à 06:00) ; correction F4G validée |
| `BUS-102` | L1 | `EN_SERVICE` | Cible `ST-3` → `ST-4` | `(513.91, 269.51)` | `(493.71, 278.93)` | `(669.05, 203.65)` | `23:34:21.586` | En `REPOSITIONING` vers `ST-1` ; a traversé `ST-3` puis ciblé `ST-4` (départ `DEMO-L1-102` à 06:15) |
| `BUS-103` | L2 | `EN_SERVICE` | Origine `ST-5` → cible `ST-10` | `(150.00, 180.00)` | `(150.00, 180.00)` | `(150.00, 180.00)` | `23:34:21.586` | Heartbeat stationnaire en phase `WAITING` (départ `DEMO-L2-103` le 04/12 à 06:00) ; correction F4G validée |
| `BUS-104` | L2 | `EN_SERVICE` | Cible `ST-7` | `(602.11, 492.96)` | `(582.77, 487.01)` | `(749.70, 538.37)` | `23:34:21.586` | En `REPOSITIONING` vers `ST-5` ; progression continue vers `ST-7` (départ `DEMO-L2-104` à 06:15) |
| `BUS-105` | L3 | `EN_SERVICE` | Origine `ST-9` → cible `ST-2` | `(220.00, 620.00)` | `(220.00, 620.00)` | `(220.00, 620.00)` | `23:34:21.586` | Heartbeat stationnaire en phase `WAITING` (départ `DEMO-L3-105` le 04/12 à 06:00) ; correction F4G validée |
| `BUS-106` | L3 | `EN_SERVICE` | Cible `ST-12` → `ST-9` | `(742.73, 357.49)` | `(718.33, 358.65)` | `(875.32, 359.80)` | `23:34:21.586` | En `REPOSITIONING` vers `ST-9` ; a atteint `ST-12` puis ciblé `ST-9` (départ `DEMO-L3-106` à 06:15) |

### Messages acceptés / rejetés

- **Messages acceptés :** `516` messages ACK enregistrés côté Simulator à `23:31:50` (capture `simulator_live.png`), et progression continue des horodatages serveur sur les 6 bus jusqu'à `23:34:21.586` (~1 400+ trames estimées à 1 trame/s/bus sur ~4 min).
- **Messages rejetés :** **0** (`EVENT LOG` du Simulator sans aucune entrée `Telemetry rejected` ni `TCP disconnected`).
- **Contrôle spécifique L2 :**
  - Les deux courses `DEMO-L2-103` (`BUS-103`, 06:00) et `DEMO-L2-104` (`BUS-104`, 06:15) comportent chacune les 5 arrêts dans l'ordre exact : `ST-5 (Port Commercial) → ST-10 (Marche Central) → ST-2 (Place Republique) → ST-6 (Hopital Habib) → ST-7 (Stade Municipal)`.
  - `BUS-103` reste en `WAITING` à `Port Commercial` (`ST-5`) avec `target=ST-10` accepté par le serveur ; `BUS-104` progresse réellement sur L2 (`ST-6 → ST-7`).

---

## 6. Résultats Passenger, ETA, Administration et Control Center

### Passenger (`PID 24424`)
- Indicateur `Live data` (`Updated 23:33`), `ACTIVE BUSES: 6`, `DELAYED BUSES: 0`.
- **Positions et carte réseau (`passenger_home.png`, `passenger_map.png`) :** les 6 bus apparaissent en vert (`On time` / `In service`), `BUS-103` à `Port Commercial` et `BUS-104` en mouvement entre `Hopital Habib` et `Stade Municipal`.
- **Planning L2 (`passenger_planning_l2.png`) :** `DEMO-L2-103` (`06:00 – 06:20`) et `DEMO-L2-104` (`06:15 – 06:35`) affichent chacune les 5 stations complètes dans l'ordre.
- **ETA et temps restant calculables (`getEstimatedArrivals`, `passenger_home.png`, `passenger_stations_l2.png`) :**
  - Pour L2 au relevé `23:33` (`passenger_home.png`), `STATIONS - LINE 2` affiche : `Port Commercial 0 min`, `Marche Central 4 min`, `Place Republique 7 min`, `Hopital Habib 11 min`, `Stade Municipal 3 min`.
  - Dans l'onglet `Stations` (`Port Commercial`, `passenger_stations_l2.png`), les estimations temps réel non planifiées affichent `BUS-103 : 0 min (23:33)` et `BUS-104 : 18 min (23:51)` ; au fil des probes CORBA (`23:30:52 → 23:34:21`), l'ETA de `BUS-102` à `ST-1` a diminué de `23` à `19 min`, celle de `BUS-104` à `ST-2` de `29` à `25 min`, et celle de `BUS-106` à `ST-2` de `20` à `16 min`.
- **ETA et retard sur les arrivées planifiées (`getScheduledArrivals`, `passenger_stations_l2.png`) :**
  - Le temps restant jusqu'à l'heure prévue (`SCHED. LEFT`) est calculé : `387 min` pour `DEMO-L2-103` (`06:00`) et `402 min` pour `DEMO-L2-104` (`06:15`), avec statut `In service`.
  - L'ETA planifiée (`etaAvailable=false`) et le retard (`Delay unavailable`) restent indisponibles à juste titre. **Donnée manquante identifiée :** aucun `tripId` commercial n'est actif (`findActiveScheduledTripProgress(busId)` vide dans `PassengerServiceServant.getScheduledArrivals`) car les départs planifiés ont lieu le `2026-12-04` à `06:00` / `06:15` (les bus sont actuellement en `WAITING` ou `REPOSITIONING` sans `tripId`).

### Administration (`PID 26784`) et Control Center (`PID 21712`)
- **Administration (`admin_live.png`) :** après clic sur `Refresh`, affiche `TOTAL BUSES 6`, `LINES 3`, `STATIONS 12`, `Server connected`, et les 6 bus (`BUS-101` à `BUS-106`) au statut `Active`.
- **Control Center (`control_live.png`) :** affiche `TOTAL FLEET 6`, `ACTIVE 6`, `DELAYED 0`, `BROKEN DOWN 0`, `OFFLINE 0`, les positions temps réel sur la carte réseau, et le tableau `FLEET OVERVIEW` avec vitesses, prochaines stations et ETA actualisées.

---

## 7. Résultats JMS

- Lors de la reprise réelle de télémétrie par les 6 bus à `23:30:24.461..479`, le serveur a détecté la transition métier réelle `HORS_LIGNE -> EN_SERVICE` (`REPRISE_SERVICE`) pour `BUS-101` à `BUS-106`.
- Le nombre d'alertes et d'incidents CORBA est passé de `12` à `18` (`+6` événements `REPRISE_SERVICE`, sans aucune injection artificielle).
- **Preuve de production et réception JMS :**
  - **Control Center (`control_live.png`) :** le panneau `ALERTS & INCIDENTS · via JMS` affiche les événements `Service restored` reçus en direct (`Etat du bus BUS-105 : HORS_LIGNE -> EN_SERVICE`, `BUS-106`, `BUS-104`, etc., `Open (24)` au total avec les alertes/incidents cumulés).
  - **Passenger (`passenger_home.png`) :** le panneau `PUBLIC ALERTS` affiche les alertes publiques reçues via le Topic JMS (`Service restored · Service has been restored on Ligne 3 : Parc - Aeroport.`).

---

## 8. Tests ciblés exécutés

Le build et les 103 tests F4H étant déjà validés et aucun fichier source n'ayant été modifié, seuls trois tests ciblés non conflictuels (un par module, sans collision sur les ports `1049` et `61616`) ont été exécutés avec Oracle JDK 8 :

| Module | Commande | Résultat | Remarque |
|---|---|---|---|
| `citymove-clients` | `mvn -pl citymove-clients -Dtest=PassengerScheduledTripDisplayTest test` | **3/3 réussis** (0,148 s) | Exécuté dans le sandbox |
| `citymove-simulator` | `mvn -pl citymove-simulator -Dtest=SixBusSimulatorTcpIntegrationTest test` | **4/4 réussis** (1,867 s) | Échec en sandbox (`Permission denied` sur loopback), puis 4/4 réussis hors sandbox (`BypassSandbox: true`) |
| `citymove-server` | `mvn -pl citymove-server -Dtest=TcpTelemetryServerTest test` | **7/7 réussis** (0,251 s) | Exécuté hors sandbox (`BypassSandbox: true`) |

Tests volontairement non relancés : `CorbaProcessIntegrationTest` / `PhaseAF3IntegratedScenarioTest` (port interne ORBD `1049` occupé par PID `14044`) et `JmsIntegrationTest` (port `61616` occupé par ActiveMQ PID `23836`).

---

## 9. Captures réelles (`D:\Projects\CityMove\artifacts\f4i\`)

Toutes les captures ont été réalisées après restauration/affichage réel des fenêtres Swing :

- `simulator_live.png` — Simulator (`Simulation running`, `TCP connected`, `Messages sent 516`, 6 bus `Active`, `EVENT LOG` sans rejet)
- `control_live.png` — Control Center (`ACTIVE 6`, carte live, `FLEET OVERVIEW`, `ALERTS & INCIDENTS · via JMS` avec `Service restored`)
- `admin_live.png` — Administration Overview rafraîchi (`TOTAL BUSES 6`, 6 bus `Active`, 3 lignes, 12 stations)
- `passenger_home.png` — Passenger Home (`Live data`, 6 bus actifs, carte L2, ETA par station, `PUBLIC ALERTS` JMS `Service restored`)
- `passenger_planning_l2.png` — Passenger Planning L2 (`DEMO-L2-103` et `DEMO-L2-104`, 5 arrêts complets chacun)
- `passenger_map.png` — Passenger Network Map centré L2 (`BUS-103` à `Port Commercial`, `BUS-104` en progression entre `Hopital Habib` et `Stade Municipal`)
- `passenger_stations_l2.png` — Passenger Stations L2 (`Port Commercial`, `SCHED. LEFT 387/402 min`, ETA live `0 min / 18 min`, `ETA/Delay unavailable` cohérent avant départ planifié)

*(Des captures intermédiaires d'étapes `admin_overview.png`, `passenger_live.png`, `passenger_stations.png` sont également présentes dans le dossier.)*

---

## 10. Fichiers modifiés et réserves restantes

- **Fichiers applicatifs modifiés :** **aucun** (aucune modification de code Java, IDL, XML ou configuration).
- **Fichier créé :** `D:\Projects\CityMove\artifacts\f4i\F4I_REPORT.md` et les captures sous `D:\Projects\CityMove\artifacts\f4i\`.
- **Réserves techniques / périmètre :**
  1. Au moment du rapport initial, le Simulator (`PID 16740`) était signalé via la tâche daemon hors sandbox (`task-83`) d'Antigravity sur le desktop Windows `WinSta0\exebox-6WONW7QM76W4J5KPO3AJZJLXBU` (avec log console dans le suivi de tâche Antigravity), tandis que les clients préexistants tournaient sur `WinSta0\Default`. Le contrôle F4I-V n'a pas pu confirmer ce processus ou ce desktop comme actifs.
  2. Lors de l'observation initiale, les courses planifiées débutant le `2026-12-04` à `06:00` et `06:15`; les bus `BUS-101`, `BUS-103` et `BUS-105` étaient stationnaires en phase `WAITING` à leur station d'origine. F4I-V confirme que le départ reste futur, mais pas la phase interne, que les DTO CORBA n'exposent pas. Le calcul d'ETA/retard en course commerciale active (`tripId` non nul) reste indisponible avant un départ actif.
  3. Les tests d'intégration démarrant un second ORBD (`1049`) ou un broker ActiveMQ embarqué (`61616`) restent non exécutés tant que les services partagés `14044` et `23836` sont actifs.

---

## 11. F4I-V — Vérification finale avant clôture (3 décembre 2026, 23:51–23:56 WAT / UTC+01:00)

Cette section est le contrôle final demandé après le PASS initial. Elle ne relance aucune phase antérieure. Les résultats « live » des sections précédentes décrivent l'état observé jusqu'à 23:34:21 et ne doivent pas être interprétés comme l'état actuel.

### Horloges et horodatages effectivement servis

- Relevé Windows : `2026-12-03 23:56:53.225 +01:00`.
- Relevé avec le JDK 8 historique : `Thu Dec 03 23:56:53 WAT 2026`, epoch `1796338613855`, fuseau Java `Africa/Luanda` (WAT, UTC+01:00). Windows (`Africa/Lagos`, UTC+01:00) et Java sont alignés à la seconde ; aucun décalage d'horloge significatif n'est observé. Le shell de travail utilise séparément Temurin Java 17, ce qui n'est pas le runtime du Simulator historique.
- Le service CORBA actuel a réellement renvoyé `BusDTO.lastUpdated` de `1796338081647` ou `1796338081652`, soit `2026-12-03 23:48:01 WAT`. Les écarts de 5 ms entre les bus sont cohérents avec une même salve de télémétrie. Ces horodatages sont les timestamps de télémétrie acceptée recopiés dans le bus par `NetworkRepository.applyTelemetry`; ce ne sont pas des horodatages de lecture CORBA ni une preuve de mouvement continu.
- À 23:56:53, ces données ont environ 8 min 52 s. Au premier relevé d'observation à 23:54:20, elles avaient environ 6 min 19 s. Elles sont postérieures aux probes consignées à 23:34:21 dans la section 5, donc chronologiquement cohérentes, mais aucun nouvel horodatage n'est apparu pendant le contrôle.

### Observation continue des six bus et distinction des signaux

Une interrogation CORBA en lecture seule a été maintenue pendant 90 secondes, avec quatre échantillons espacés de 30 secondes (23:54:20, 23:54:50, 23:55:20 et 23:55:50). Chaque échantillon a retourné les mêmes coordonnées, vitesse déclarée, cible et `lastUpdated` pour les six bus :

| Bus | Position stable pendant les 90 s | Vitesse déclarée (donnée figée) | Cible | `lastUpdated` servi | Constat pendant F4I-V |
|---|---:|---:|---|---|---|
| BUS-101 | `(120.00, 520.00)` | 30 km/h | ST-2 | 23:48:01.652 | aucune position/télémétrie nouvelle |
| BUS-102 | `(371.66, 390.77)` | 33 km/h | ST-1 | 23:48:01.647 | aucune position/télémétrie nouvelle |
| BUS-103 | `(150.00, 180.00)` | 36 km/h | ST-10 | 23:48:01.647 | aucune position/télémétrie nouvelle |
| BUS-104 | `(290.70, 259.80)` | 30 km/h | ST-5 | 23:48:01.647 | aucune position/télémétrie nouvelle |
| BUS-105 | `(220.00, 620.00)` | 33 km/h | ST-2 | 23:48:01.652 | aucune position/télémétrie nouvelle |
| BUS-106 | `(220.00, 620.00)` | 36 km/h | ST-2 | 23:48:01.647 | aucune position/télémétrie nouvelle |

Les quatre indicateurs ne sont pas interchangeables :

1. **Heartbeat / télémétrie acceptée :** le dernier `lastUpdated` identique et récent par rapport au contrôle montre qu'une télémétrie par bus a été acceptée vers 23:48:01 (le serveur ne met ce champ à jour qu'après acceptation). Aucun heartbeat plus récent n'a été reçu pendant les 90 secondes. Les ACK `516` de 23:31:50 dans la capture historique sont une preuve passée, pas un compteur actuel.
2. **Connexion TCP active :** le serveur continue d'écouter sur `127.0.0.1:9090`, mais aucun client n'était établi sur 9090 aux relevés Windows de 23:52:22 et 23:52:55. Un listener actif n'implique pas une connexion client active.
3. **Position réellement modifiée :** aucune des six positions n'a changé entre les quatre échantillons ; les timestamps sont eux aussi restés inchangés.
4. **Déplacement métier réel :** non démontré pour aucun bus durant cette observation. Les vitesses 30–36 km/h sont des champs de la dernière télémétrie, figés depuis 23:48:01 ; elles ne prouvent pas que les véhicules se déplacent actuellement.

Par conséquent, l'affirmation antérieure selon laquelle BUS-102, BUS-104 et BUS-106 « continuent à évoluer » n'est pas confirmée au contrôle F4I-V : aucun ne bouge dans les données actuelles observées. Pour BUS-106, la coordonnée servie est même `(220,620)`, identique à celle de BUS-105, et non la position en évolution mentionnée dans le relevé historique.

### WAITING, horaires planifiés et ETA

- Les horaires consultés dans le service CORBA fixent les premiers départs au **4 décembre 2026 à 06:00** pour `DEMO-L1-101`, `DEMO-L2-103` et `DEMO-L3-105`, et à **06:15** pour les courses BUS-102/104/106. Au relevé de 23:56:53 le 3 décembre, les départs de 06:00 et 06:15 sont encore respectivement à environ **364 min** et **379 min** selon l'arrondi supérieur employé par l'affichage.
- BUS-101, BUS-103 et BUS-105 sont sur les coordonnées de leurs stations d'origine consignées précédemment et leurs départs planifiés ne sont pas encore échus. Leur immobilité en `WAITING` est donc normale au regard du planning. Les DTO CORBA exposent le statut et la cible mais pas le mode de mouvement interne (`WAITING`), donc ce libellé de phase reste étayé par le rapport antérieur et non revalidé indépendamment dans F4I-V.
- Les appels actuels `getEstimatedArrivals` aux stations pertinentes n'ont retourné aucune ETA temps réel. Les horaires renvoyés pour les courses attribuées ont `etaAvailable=false`; l'heure planifiée reste disponible. L'interface doit donc afficher « ETA unavailable »/« Delay unavailable » tout en calculant le temps jusqu'à l'heure planifiée. Les ETA live et les comptes de minutes vus sur les captures antérieures ne sont pas confirmés par les données actuelles.
- Le countdown de 364/379 min est cohérent avec les heures planifiées et l'horloge actuelle, sous réserve de l'arrondi à la minute supérieure. Cela ne rend pas une ETA d'arrivée temps réel disponible.

### Simulator et services

- `Get-Process` et `Win32_Process` n'ont trouvé aucun processus PID `16740` à 23:52:22, 23:52:55 et 23:56:53. L'inventaire Java ne contenait aucun processus dont la commande lance `SimulatorDashboard`. Il n'y avait aucune connexion TCP de ce PID. **Le Simulator PID 16740 ne fonctionne donc plus au moment du contrôle.**
- Le rapport historique identifie son runtime comme `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe` et son desktop comme `WinSta0\exebox-6WONW7QM76W4J5KPO3AJZJLXBU`. Comme le processus n'existe plus, son environnement et son desktop d'exécution ne peuvent pas être confirmés comme actifs ; ces détails restent des informations historiques du rapport précédent.
- Les services partagés sont restés actifs : ORBD PID 14044 écoute sur 1050, ActiveMQ PID 23836 écoute sur 61616, et le serveur intégré PID 3672 écoute sur 9090. Aucun n'a été arrêté ni redémarré.

### Réserves et décision finale

- L'observation demandée est achevée, mais elle démontre l'arrêt de la télémétrie et l'absence du Simulator attendu. Elle ne permet pas de valider la continuité de mouvement ni les ETA précédemment affichées.
- **Décision F4I-V : clôture suspendue / vérification non PASS.** Le PASS historique des phases antérieures reste consigné, mais il ne s'applique pas à l'état live vérifié ici.
- Aucun code, configuration, horaire ou service n'a été modifié. Aucune phase F5 n'a été commencée. Le seul fichier modifié par ce contrôle est ce rapport.

---

## 12. F4I-W — Démarrage persistant du Simulator (4 décembre 2026, 00:02–00:14 WAT / UTC+01:00)

### Services, classes compilées et lancement

- Avant lancement, Windows confirmait les services partagés : ActiveMQ **PID 23836** (`activemq.jar`, JDK 8), ORBD **PID 14044** (JDK 8) et serveur intégré **PID 3672** (`CityMoveIntegratedServer`, JDK 8). Le serveur écoute sur `127.0.0.1:9090`, ORBD sur 1050, ActiveMQ sur 61616. Aucun de ces processus n'a été arrêté ni redémarré.
- Aucun processus JVM dont la ligne de commande lançait `com.citymove.simulator.SimulatorDashboard` n'était actif avant le démarrage. Une première commande de garde a produit un faux positif parce que son propre processus PowerShell contenait le nom `SimulatorDashboard` dans sa ligne de commande; elle s'est arrêtée avant tout lancement. Le contrôle corrigé a filtré `java.exe`/`javaw.exe`, n'a trouvé aucune JVM Simulator, puis a démarré une seule instance. Il ne s'agit pas d'un arrêt du Simulator.
- Classes F4G déjà compilées et réutilisées sans rebuild : `SimulatorDashboard.class` et `SimulatedBus.class` présents sous `citymove-simulator/target/classes`, horodatés le 3 décembre à 22:16:20; JAR `citymove-simulator-1.0.0-SNAPSHOT.jar` présent, horodaté à 22:29:41. Aucun objectif `compile`, build ou test n'a été lancé pendant F4I-W.
- **Commande de lancement :**

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk1.8.0_202'
$env:Path = 'C:\Program Files\Java\jdk1.8.0_202\bin;D:\Apache\Maven\apache-maven-3.9.16\bin;' + $env:Path
Set-Location 'D:\Projects\CityMove'
& 'D:\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd' -pl citymove-simulator org.codehaus.mojo:exec-maven-plugin:3.5.0:java `
  '-Dexec.mainClass=com.citymove.simulator.SimulatorDashboard' `
  '-Dexec.cleanupDaemonThreads=false'
```

- **Processus Simulator : PID 29292**, `java.exe` depuis `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe`, création 4 décembre à 00:02:55.911, session Windows interactive 8. Maven 3.9.16 démarre la classe via `exec:java`. Le processus est resté attaché au terminal PowerShell avec TTY (session de terminal Codex 43265) et sa fenêtre Swing `CityMove | Bus Simulator` était visible. Le terminal/session n'a pas été fermé.
- CORBA répondait à `localhost:1050`; le probe Java 8 a résolu `CityMovePassengerService` et lu les six bus. L'interface du Simulator affichait les six bus et `TCP connected` après Start.

### TCP établi et télémétrie reçue

- Le serveur intégré PID 3672 est resté en écoute sur 9090. Pendant l'observation socket Windows du **00:08:22.552 au 00:10:22.658** (120,1 s; 1 026 appels `netstat`), deux lignes `ESTABLISHED` ont été capturées et attribuées au processus Simulator :

```text
00:09:44.718 TCP 127.0.0.1:54833  127.0.0.1:9090 ESTABLISHED 29292
00:09:44.729 TCP 127.0.0.1:54834  127.0.0.1:9090 ESTABLISHED 29292
```

- La connexion TCP applicative est **courte par conception** : `TcpTelemetryClient.send()` ouvre une socket par trame et la ferme après lecture de la réponse du serveur. Ainsi, `TCP connected` signifie que la télémétrie vient d'être acceptée et peut rester affiché, alors qu'une photographie Windows prise entre deux trames peut ne montrer aucun socket. F4I-W a capturé explicitement l'état ESTABLISHED demandé; il ne prétend pas que la socket reste ouverte en permanence.
- La fenêtre affichait `Simulation running`, `TCP connected`, `Telemetry: Transmitting`, `Last position sent 00:13:50` et un compteur passé de **900** à **1854**, **2456**, puis **3522** messages entre captures. Le compteur UI seul n'est pas traité comme preuve d'acceptation serveur : `TcpTelemetryServer.process()` renvoie ACK seulement lorsque `NetworkRepository.applyTelemetry()` accepte la trame. La preuve de réception/acceptation retenue ici est le renouvellement de `BusDTO.lastUpdated` pour chacun des six bus sur CORBA.

### Observation continue de deux minutes

Le service CORBA a été interrogé à cinq instants espacés de 30 s, de **00:06:18 à 00:08:18**. Les coordonnées de début et de fin, les cibles et les horodatages servis étaient :

| Bus | Position à 00:06:18 | Position à 00:08:18 | Cible début → fin | `lastUpdated` début → fin | Résultat |
|---|---:|---:|---|---|---|
| BUS-101 | `(120.00, 520.00)` | `(120.00, 520.00)` | ST-2 → ST-2 | 00:06:18.314 → 00:08:18.834 | Stationnaire; WAITING à l'origine |
| BUS-102 | `(587.72, 235.06)` | `(689.75, 196.75)` | ST-3 → ST-4 | 00:06:18.310 → 00:08:18.644 | Coordonnées modifiées; déplacement/repositionnement observé |
| BUS-103 | `(150.00, 180.00)` | `(150.00, 180.00)` | ST-10 → ST-10 | 00:06:18.310 → 00:08:18.644 | Stationnaire; attente de sa course planifiée |
| BUS-104 | `(672.88, 514.73)` | `(768.67, 544.21)` | ST-7 → ST-7 | 00:06:18.310 → 00:08:18.644 | Coordonnées modifiées; déplacement/repositionnement observé |
| BUS-105 | `(220.00, 620.00)` | `(220.00, 620.00)` | ST-2 → ST-2 | 00:06:18.310 → 00:08:18.644 | Stationnaire; WAITING à l'origine |
| BUS-106 | `(831.42, 353.27)` | `(852.97, 368.67)` | ST-12 → ST-9 | 00:06:18.314 → 00:08:18.834 | Coordonnées modifiées; cible changée après progression sur la ligne |

- **Heartbeats acceptés :** le `lastUpdated` a avancé pour chacun des six bus entre les échantillons; à 00:11:19–00:11:20, les six horodatages CORBA étaient encore récents (statut DTO `0 = EN_SERVICE`). Comme `NetworkRepository.applyTelemetry()` ne met le timestamp à jour qu'après acceptation, les six ont continué à recevoir des télémétries acceptées.
- **Phases observées dans l'interface :** BUS-101, BUS-103 et BUS-105 affichent `WAITING`; BUS-102, BUS-104 et BUS-106 affichent `REPOSITIONING`.
- **Changement de coordonnées / mouvement métier :** BUS-102, BUS-104 et BUS-106 ont changé de coordonnées à plusieurs échantillons, donc leur mouvement est confirmé par les données métier. BUS-101, BUS-103 et BUS-105 ont gardé leurs coordonnées d'origine, mais leurs horodatages se renouvelaient : heartbeat accepté sans mouvement. La fenêtre du 4 décembre à 00:06–00:08 précède toujours les départs planifiés à 06:00/06:15; leur immobilité reste cohérente avec `WAITING`/l'attente du départ.
- Aucun rejet TCP ou arrêt de l'instance n'a été observé. Les relevés finaux à 00:11:18 et 00:14:18 confirment encore PID 29292, session 8, ainsi que les trois listeners partagés. La capture d'interface à 00:13:50 gardait `Simulation running` / `TCP connected` et le compteur continuait de monter.

### Décision F4I-W

**PASS.** Une instance unique du Simulator est restée active dans le terminal Windows interactif persistant sous Java 8; CORBA répondait, les sockets TCP ESTABLISHED ont été capturés, et les six bus ont transmis des télémétries acceptées pendant l'observation continue de deux minutes. Les positions de BUS-102/104/106 ont réellement évolué, tandis que BUS-101/103/105 sont restés normalement en attente avant leurs départs planifiés. Aucun code, horaire, position ou service partagé n'a été modifié. F5 n'a pas été commencé.

---
