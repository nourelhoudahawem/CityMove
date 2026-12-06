# Rapport — F5 Stabilization 2 Quater

**Date :** 4 décembre 2026 (WAT, UTC+01:00)  
**Verdict : PASS AVEC RÉSERVES**  
**Portée :** contrôles en lecture seule de reprise. Aucun service n’a été redémarré, aucune fenêtre fermée, aucun processus tué, ActiveMQ n’a pas été touché, aucune source métier modifiée, F5F non lancée, aucun `mvn clean` exécuté.

## Résumé

Les éléments déjà enregistrés établissent que la reprise CORBA a fonctionné après redémarrage : ORBD annonce `127.0.0.1`, les trois bindings existent, et le probe a obtenu six bus. Les captures montrent une télémétrie récente, aucun ETA live injustifié pour BUS-103 à ST-10 et un ETA live pour BUS-104. JMS a été vérifié par connexion/fermeture et résolution des destinations, sans publier ni consommer de message.

Les contrôles actuels des PID et ports n’ont pas pu être terminés : la lecture CIM a été refusée, `tasklist` a retourné « nom d’utilisateur ou mot de passe incorrect » et le probe CORBA relancé a reçu `Permission denied: connect` vers `localhost:1050`. Ces refus n’ont pas été contournés. L’inventaire visuel actuel ne contient aucune des quatre fenêtres CityMove. De plus, un log ultérieur du serveur signale une nouvelle absence de télémétrie à 13:37 ; la continuité du flux après les captures antérieures n’est donc pas validée.

## Contrôles réellement exécutés

### 1. Preuves et cohérence

- Inventaire du dossier `artifacts/f5_stabilization_2quater` : sources et classes des probes, audit pré-redémarrage, snapshot, logs ORBD/serveur/interfaces/Launcher, captures CORBA et résultat JMS présents.
- Les artefacts existants ont été lus et leurs empreintes SHA-256 calculées. Les logs vides (stderr, sorties ORBD/Launcher et Simulator) sont bien présents comme fichiers de zéro octet ; ils ne constituent pas à eux seuls une preuve de démarrage ou d’état.
- Le snapshot pré-redémarrage et l’audit sont cohérents entre eux : état et timestamps pré-redémarrage distincts des observations postérieures. Aucun fichier de preuve préexistant n’a été écrasé.
- Les rapports Surefire Launcher déjà présents indiquent `LauncherSmokeTest` : 1 test, 0 échec/erreur ; `ProcessSupervisorTest` : 11 tests, 0 échec/erreur. Aucun test n’a été lancé pendant cette reprise.

### 2. Lecture CORBA à partir des probes existants

- `orbd-validation.txt` et `live-observation.txt` enregistrent Naming Service joignable, trois bindings (`CityMoveAdminService`, `CityMovePassengerService`, `CityMoveControlService`) et IOR Admin/Control/Passenger sur `127.0.0.1`.
- Le probe archivé appelle `listAllBuses()` et rapporte six bus. Les échantillons post-redémarrage affichent BUS-101..106 en service avec `lastUpdated` évoluant jusqu’à 12:17:39 WAT.
- `live-eta-validation.txt` (12:24:33 WAT) rapporte encore trois bindings, six bus et IOR en loopback. Pour ST-10, BUS-104 a un ETA live de 17 minutes et BUS-103 n’a pas d’ETA live ; les deux trajets planifiés sont explicitement `etaAvailable=false`.
- Le lancement read-only de la classe existante `LiveCorbaProbe` a été tenté durant cette reprise, mais la connexion socket vers `localhost:1050` a été refusée par l’environnement (`java.net.SocketException: Permission denied: connect`). Aucun résultat actuel n’a donc été obtenu avec cette tentative. Les résultats CORBA ci-dessus sont ceux des captures déjà produites, pas une validation en temps réel de cette reprise.

### 3. Ports et processus

- Les PID fournis comme références historiques sont ORBD `26892`, serveur intégré `12784` et ActiveMQ `23980`. Ils n’ont pas pu être confirmés comme PID actuels.
- `Get-NetTCPConnection` a échoué avec une indisponibilité d’accès CIM. La requête `tasklist` a été refusée par Windows avec le message d’identifiants incorrects. `netstat` n’a fourni aucune ligne exploitable dans cette tentative.
- Par conséquent, l’état actuel des ports 1049, 1050, 9090, 60042 et 61616, ainsi que l’identité actuelle des processus associés, reste **non vérifié**. Aucun processus n’a été arrêté ou redémarré.

### 4. TCP, Simulator, JMS et alertes

- Les captures post-redémarrage indiquent que Simulator (PID relevé dans les preuves à l’époque) a renvoyé de la télémétrie : les `lastUpdated` de six bus avancent entre les échantillons. Le serveur a également enregistré des alertes `REPRISE_SERVICE` après les `SIGNAL_PERDU` créées pendant la coupure de télémétrie de 12:10. Ces alertes historiques ne sont pas assimilées à une preuve de fonctionnement continu.
- Le log serveur montre de nouveaux avertissements « Aucune telemetrie recente » pour les six bus à 13:37:46. La télémétrie n’est donc pas confirmée après ce point par les artefacts consultés. Le socket TCP 9090 actuel n’a pas pu être vérifié.
- `jms-probe.txt` consigne une négociation OpenWire ActiveMQ 5.16.8 réussie, la résolution de la ConnectionFactory et des destinations Topic `CityMoveAlerts` / Queue `CityMoveIncidents`, puis la fermeture de la connexion. Le probe est explicitement read-only : aucun message envoyé ni consommé. Ce contrôle date de 12:03 WAT et ne vérifie pas la disponibilité JMS actuelle. ActiveMQ PID 23980 est resté hors de toute intervention.
- Aucun probe ne republiait d’alerte pendant cette reprise. Les alertes inscrites dans les journaux sont des traces antérieures, pas des alertes générées par le présent contrôle.

### 5. Quatre interfaces

- L’inventaire des fenêtres Windows ne liste que Chrome, ChatGPT/Codex et Edge. Les fenêtres Administration, Control Center, Passenger et Simulator sont absentes de l’inventaire observé.
- Leurs anciens logs stdout/stderr sont présents, mais plusieurs sont vides ; ceux de Control/Passenger contiennent surtout des traces de connexions JMS et fermeture. Cela ne permet pas de valider l’état visuel ou l’état fonctionnel actuel des quatre interfaces.
- Aucune fenêtre n’a été ouverte, fermée ou manipulée.

### 6. Launcher (sans Start All)

- Le Launcher n’apparaît pas parmi les fenêtres ouvertes ; ses fichiers `launcher-out.log` et `launcher-err.log` sont vides.
- Les résultats de tests Launcher préexistants sont disponibles comme indiqué plus haut, mais ils ne démontrent pas qu’une instance Launcher est actuellement ouverte ou que ses lignes reflètent l’état réel.
- `Start All` n’a pas été lancé.

### 7. Fichiers et résultats de mission

- Les preuves et résultats antérieurs de 2 ter/2 quater sont conservés ; aucune autre mission n’a été commencée.
- Le présent rapport est le seul nouveau fichier créé pour cette reprise.
- Contrôles non terminés : vérification live des PID/ports, lecture CORBA live durant cette reprise, inspection visuelle des quatre dashboards et validation actuelle du Launcher. Les refus Windows/sandbox et l’absence de fenêtres sont consignés ci-dessus.

## Verdict

**PASS AVEC RÉSERVES.** La reprise CORBA et la justesse des ETAs demandées sont étayées par les probes post-redémarrage déjà archivés. Le verdict reste avec réserves, car les PID/ports actuels n’ont pas été authentifiés, les interfaces ne sont pas visibles, le Launcher n’est pas ouvert, la lecture CORBA live a été bloquée pendant cette reprise et le serveur a ensuite journalisé une perte de télémétrie. Aucun de ces points n’est présenté comme validé.

## Validation live après correction du Launcher — 4 décembre 2026

**Relevé local :** journaux jusqu’à 19:22 WAT (UTC+01:00). Cette section complète les réserves antérieures sans les remplacer. Les preuves de 12:03–12:24 mentionnées ailleurs dans ce rapport restent historiques et ne sont pas requalifiées en contrôles actuels.

### Inventaire des fenêtres et du Launcher

- L’inventaire CUA read-only a listé cinq fenêtres Java : `CityMove | Overview` (Administration), `CityMove | Bus Simulator`, `CityMove | Control Center`, `CityMove | Passenger` et `CityMove Launcher`. Il s’agit d’une preuve de présence des fenêtres, pas d’un contrôle de leur contenu ni de leur santé fonctionnelle.
- L’inventaire associe ces fenêtres à `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe`. Cela confirme le chemin Java des fenêtres inventoriées, mais ne fournit pas leur PID, ligne de commande, heure de création ni l’identité des JVM serveur/ORBD.
- L’utilisateur a indiqué que les sept composants apparaissaient MANAGED et verts après son clic sur Start All. Je n’ai pas relancé Start All. L’état détaillé du Launcher n’a pas pu être lu indépendamment : l’outil AX a refusé la lecture du Launcher et du Simulator car ces fenêtres sont minimisées ; l’API d’activation nécessaire n’est pas disponible dans l’interface documentée. Cette assertion utilisateur n’est donc pas traitée comme preuve de disponibilité.
- Les requêtes `Get-CimInstance Win32_Process` et `Get-NetTCPConnection` ont échoué car la ressource CIM n’est pas disponible pour le client. PID, heure de création, ligne de commande, exécutable des services, état des cinq ports demandés et absence de doublons restent non vérifiés. Aucun autre mécanisme n’a été utilisé pour contourner ce refus.

### Services, CORBA et ports

- Le journal de démarrage serveur créé à 19:01:11 WAT contient `READY CORBA host=localhost namingPort=1050 TCP port=9090 JMS=tcp://localhost:61616`. Cela atteste que le processus a écrit son message de préparation à cette heure, pas que les ports répondent encore maintenant.
- Les journaux ORBD et les stdout des quatre interfaces sont vides. Ils ne confirment ni bindings ni communications.
- Le probe CORBA existant `LiveCorbaProbe`, exécuté directement sans réécriture d’IOR, a échoué vers `localhost:1050` avec `java.net.SocketException: Permission denied: connect`. Aucun service CORBA n’a donc été résolu durant cette phase ; les IOR loopback, les trois services, `listAllBuses()`, lignes, stations et trajets restent à revalider live. Les captures CORBA de 12:24 restent des résultats antérieurs.
- La propriété `com.sun.CORBA.ORBServerHost=127.0.0.1` dans les processus ORBD et serveur n’a pas pu être contrôlée dans leurs lignes de commande. Le nouveau code et le JAR packagé imposent ces arguments aux démarrages futurs, mais cela ne prouve pas à lui seul que les processus déjà lancés proviennent du JAR corrigé.

### TCP, Simulator et télémétrie

- Le journal serveur du démarrage courant signale à 19:01:42.450–19:01:42.626 `Aucune telemetrie recente` pour BUS-101 à BUS-106. C’est une anomalie de télémétrie observée après le message READY.
- Le stdout Simulator associé au démarrage est vide. Aucun état `TCP connected`, simulation running, ACK, rejet ou coordonnées des bus n’a pu être lu.
- Les deux échantillons espacés de 60 secondes requis, avec `lastUpdated` et coordonnées, n’ont pas pu être obtenus. Aucun socket/port actuel n’a pu être inspecté. Le respect des horaires de départ des bus en attente n’est donc pas évaluable.

### Passenger, Administration et Control Center

- Les quatre fenêtres sont présentes dans l’inventaire par leur titre, mais l’inspection du contenu (six bus, lignes, stations, trajets, arrêts/tooltips, carte, ETA, alertes) n’a pas été possible via l’accès UI disponible. Les fenêtres minimisées n’ont pas été restaurées ni manipulées.
- Aucun nouvel ETA n’a été observé. Les valeurs BUS-103 sans ETA live et BUS-104 avec ETA à ST-10 proviennent du probe historique de 12:24 et ne valident pas l’écran actuel.
- Aucune capture d’écran actuelle n’a été produite. Les images existantes dans `artifacts/f4d`, `artifacts/f4e`, `artifacts/f4f` et `artifacts/phase2b-visual` datent des étapes précédentes (3 décembre ou avant) et ne sont pas utilisées comme preuves live de cette phase.

### JMS, ActiveMQ et événements

- Le probe JMS de 12:03 (connexion/fermeture, résolution de `CityMoveAlerts` et `CityMoveIncidents`, sans publication/consommation) est ancien ; aucun probe JMS live n’a pu être effectué sans contourner le refus d’accès réseau/CIM.
- Le journal ActiveMQ du démarrage courant a reçu des écritures jusqu’à 19:22:10 WAT et contient des avertissements de connexions de transport interrompues (`Software caused connection abort: recv failed`) sur des ports clients locaux. Ces lignes ne démontrent ni une indisponibilité complète du broker ni une résolution actuelle des destinations ; elles demandent une corrélation côté processus/UI qui n’a pas été possible.
- Aucun faux message ni aucune fausse alerte n’a été publié ou consommé pendant cette phase. Les alertes antérieures restent historiques.

### Contrôles impossibles et clôture

- Blocages rencontrés : indisponibilité CIM pour l’inventaire des processus et ports ; refus socket du probe CORBA ; AX inaccessible pour les fenêtres minimisées. Conformément aux règles, aucune permission supplémentaire ni voie de contournement n’a été utilisée.
- Les nouveaux éléments conservés sont les journaux créés par le Launcher sous `artifacts/f5d_f5e/logs` ; le journal serveur `server-1796407271617.log` contient READY puis les six avertissements de télémétrie, le journal Simulator `simulator-1796407281418.log` est vide, et le journal ActiveMQ `activemq-1796407238457.log` contient les interruptions OpenWire. Pas de nouveau probe réussi ni de capture d’écran.
- Aucun service ou processus n’a été redémarré, arrêté ou fermé par cette validation. Start All et Stop Managed Services n’ont pas été utilisés.

**Verdict de phase finale : PASS AVEC RÉSERVES. F5 N’EST PAS CLÔTURÉE et F5F ne doit pas commencer.** Les fenêtres sont présentes et le serveur a journalisé READY, mais la télémétrie a été signalée absente pour les six bus et les contrôles critiques live CORBA, ports/PID, Simulator, Passenger, JMS et état du Launcher n’ont pas pu être achevés. Une validation ultérieure devra pouvoir lire ces interfaces et sockets avec les autorisations normales, sans redémarrer les sept composants actifs.

## Mission F5 Final — diagnostic intégré, 4 décembre 2026, 19:37 WAT

Cette section ajoute le diagnostic de la mission F5 Final. Elle préserve les preuves et réserves précédentes. Les résultats des probes live de 12:03–12:24 sont historiques et ne sont pas présentés comme des observations courantes.

### Cause des avertissements de télémétrie

- Le journal `artifacts/f5d_f5e/logs/server-1796407271617.log` contient le message `READY CORBA host=localhost namingPort=1050 TCP port=9090 JMS=tcp://localhost:61616`, puis, à 19:01:42.450–19:01:42.626 WAT, des avertissements `Aucune telemetrie recente` pour BUS-101 à BUS-106.
- La lecture du code du Simulator montre que la création et le démarrage de `BusFleetSimulator` sont effectués par le gestionnaire de l’action UI `Start` (`startSimulation()` puis `launchSimulation(...)`). La construction/l’ouverture de la fenêtre et le démarrage du processus Simulator ne lancent donc pas, à eux seuls, l’émission TCP.
- Le moniteur serveur utilise un délai de télémétrie de 30 secondes et vérifie périodiquement les bus. Le message READY précède l’expiration de ce délai ; l’absence des six bus est cohérente avec un Simulator ouvert sans action interne Start. C’est une explication causale cohérente entre le code et le journal, pas une preuve directe de l’état UI interne au moment des avertissements.
- Le Launcher qualifie la santé d’une application notamment à partir de l’identité/vie du processus géré. Un processus Simulator présent/vert ne prouve donc pas que son moteur de simulation interne est démarré. Le journal Simulator associé à ce lancement est vide ; un journal vide n’est pas une preuve d’activité.
- Le Simulator adresse TCP `localhost:9090`, tandis que le serveur journalise son bind TCP sur `127.0.0.1`. Un éventuel choix IPv4/IPv6 de `localhost` reste une piste secondaire non démontrée, car les sondes réseau sont refusées. Aucune modification de cette configuration n’est justifiée par les éléments accessibles.
- Je n’ai pas appuyé sur `Start` dans le Simulator : cela lancerait des déplacements simulés et produirait de nouvelles télémétries, action interdite dans le cadre de cette mission. Aucun correctif source métier n’a été appliqué.

### Vérifications et résultats réellement obtenus

- **JDK** : `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe -version` a retourné Java `1.8.0_202`, build `1.8.0_202-b08`, 64-bit.
- **Tests ciblés sans échanges réseau** : commande Maven `mvn -pl citymove-server,citymove-simulator,citymove-launcher -am '-Dtest=CorbaServantsTest,PassengerEtaTest,PassengerScheduledArrivalsTest,SimulatorCommonAccessTest,BusFleetSimulatorMetricsTest#metricsStartAtZeroAndUiHasAnExplicitInitialTimeState,ProcessSupervisorTest#generatedCorbaAndClientCommandsUsePinnedJava8AndManagedToken+incompatibleLauncherRuntimeIsRejectedBeforeStartAllOrIndividualStart' '-Dsurefire.failIfNoSpecifiedTests=false' test` terminée avec `BUILD SUCCESS`. Résultat consolidé : 21 tests, 0 échec, 0 erreur. Server 17/17 ; Simulator 2/2 ; Launcher 2/2. Ces tests valident les scénarios sélectionnés, pas toutes les intégrations live.
- **Suite ciblée incluant TCP** : la commande `mvn -pl citymove-server,citymove-simulator,citymove-launcher -am '-Dtest=TcpTelemetryServerTest,CorbaServantsTest,PassengerEtaTest,PassengerScheduledArrivalsTest,SixBusSimulatorTcpIntegrationTest,BusFleetSimulatorIntegrationTest,BusFleetSimulatorPauseTest,BusFleetSimulatorMetricsTest,BusFleetSimulatorRejectionTest,SimulatorCommonAccessTest,SimulatorSwingSmokeTest,ProcessSupervisorTest,LauncherSmokeTest,TcpJsonCodecTest,JmsMessageCodecTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` a réussi les modules précédents (common 8 tests, server 17 tests), mais `TcpTelemetryServerTest` a rencontré 5 erreurs de connexion `java.net.SocketException: Permission denied: connect` sur 7 cas. Aucun échec d’assertion ; la suite s’est arrêtée à ce module, donc les modules Simulator et Launcher de cette invocation n’ont pas été atteints. La commande n’a pas été relancée hors sandbox ni contournée.
- **Packaging** : `mvn -pl citymove-server,citymove-simulator,citymove-launcher -am -DskipTests package` s’est terminé par `BUILD SUCCESS` pour les sept modules du réacteur, sans `clean`. Des avertissements Shade de ressources dupliquées (licences/manifests/module-info) ont été signalés ; ils n’ont pas empêché le packaging.
- **CORBA live** : le probe existant `LiveCorbaProbe` vers `localhost:1050` a échoué avec `java.net.SocketException: Permission denied: connect`. Aucun binding, `listAllBuses()`, trip ou ETA n’a été lu en live pendant cette phase. Les résultats de 12:24 restent historiques.
- **Processus et ports** : `Get-CimInstance Win32_Process` et `Get-NetTCPConnection` ont été refusés car la ressource CIM n’était pas disponible pour le client. Les PID, lignes de commande et ports actuels 1049, 1050, 9090, 60042 et 61616 n’ont pas été authentifiés. Les PID rapportés dans les phases précédentes ne sont pas traités comme état courant.
- **Interfaces** : l’inventaire read-only des fenêtres a listé `CityMove | Overview`, `CityMove | Bus Simulator`, `CityMove | Control Center`, `CityMove | Passenger` et `CityMove Launcher`. Les titres et chemins d’exécutable Java 8 des fenêtres étaient visibles. Le contenu et la santé métier des interfaces n’ont pas été lus ; aucune fenêtre n’a été activée, fermée ou manipulée.
- **JMS/ActiveMQ** : aucune connexion/destination JMS actuelle n’a pu être testée sans sonde réseau. Le probe de résolution `CityMoveAlerts`/`CityMoveIncidents` à 12:03 est ancien. Le journal ActiveMQ comporte des interruptions de connexions clients jusqu’à 19:22:10, insuffisantes pour conclure sur la santé courante du broker. Aucun message métier n’a été publié ni consommé.

### Modifications, limites et sécurité

Aucun code, configuration de service, donnée métier, source, IDL, protocole ou interface n’a été modifié. Seuls les rapports de mission sont complétés. Aucun composant ni processus n’a été démarré, arrêté, redémarré ou tué ; Start All et Stop Managed Services n’ont pas été utilisés. Aucun F5F ni commit Git n’a été lancé.

Les contrôles live restants (ports/PID et doublons, services CORBA, six bus/lignes/stations/trajets, deux échantillons Simulator espacés de 60 s avec ACK, ETA live, résolution JMS actuelle et inspection fonctionnelle des interfaces/Launcher) restent impossibles à attester avec les permissions disponibles. Ils n’ont pas été contournés. Pour valider la télémétrie, une action explicite `Start` dans le Simulator est nécessaire et générerait des mouvements/télémétries ; demander l’autorisation explicite avant cette opération ou tout redémarrage futur. Aucun redémarrage n’est demandé ou effectué ici.

**Verdict F5 Final : NON VALIDÉ.** L’absence de télémétrie des six bus est rapportée par le serveur, et les contrôles live essentiels CORBA/TCP/JMS ne peuvent pas être vérifiés. Les tests unitaires ciblés et le packaging réussis ne remplacent pas ces preuves d’intégration.

## Complément — mission BUS-101/103/105 — 4 décembre 2026, 19:59 WAT

### Comparaison bus impairs/pairs et diagnostic du code

Les preuves CORBA archivées de 12:16:26, 12:16:46 et 12:17:03 (fichier `live-observation.txt`) montrent, sur les trois échantillons espacés d’environ 20 secondes, BUS-101 à (120,520), BUS-103 à (150,180), BUS-105 à (220,620), avec des timestamps actualisés à chaque échantillon. Les BUS-102/104/106 ont des coordonnées changeantes sur ces mêmes échantillons. Les trois bus concernés étaient `EN_SERVICE`, sur L1/L2/L3, avec respectivement ST-2/ST-10/ST-2 comme station cible. Cette preuve ancienne établit un contraste de mouvement alors observé, mais pas un état live actuel.

L’explication du comportement attendu est cohérente entre les sources : `DataSeeder` place les trois bus impairs à l’origine (ST-1, ST-5, ST-9) et leur affecte des courses de démonstration à 06:00 le prochain jour de service ; `BusRoute.seededRoutes()` leur donne `startIndex=0`. `SimulatedBus.advanceScheduled()` les maintient en attente avant l’heure de départ. Les pairs commencent à un index différent (2 ou 3) et l’algorithme les repositionne vers l’origine planifiée, ce qui explique que leurs coordonnées puissent bouger alors que leur course est aussi future. Les anciennes traces Passenger montrent pour BUS-103 uniquement un horaire planifié (`etaAvailable=false`) et aucun ETA live, comportement attendu avant son départ. Les preuves n’établissent pas trois défauts métier distincts ; aucune correction de données ou de code n’est donc appliquée.

Control Center lit `ControlService.getFleetSnapshot()` et calcule les ETA via Passenger CORBA à partir du même dépôt ; son modèle remplace les lignes et appelle `fireTableDataChanged()` à chaque rafraîchissement (~1,2 s). Passenger lit `getBusesForLine()` pour toutes les lignes et rafraîchit (~2 s), puis reconstruit ses cartes/listes depuis les DTO. Les deux parcours de lecture utilisent les mêmes bus serveur ; aucun filtre statique BUS-101/103/105 n’a été identifié dans ces chemins. Les servants conservent l’identifiant, la ligne, les coordonnées, vitesse, statut, station cible et lastUpdated dans le mapping DTO. Le traitement Passenger distingue les ETA live des arrivées planifiées et affiche l’absence d’ETA plutôt que de fabriquer une estimation. Sans état live identique observé dans les deux fenêtres, le lieu exact d’une éventuelle divergence UI n’est pas déterminé.

### Tests et packaging Java 8

JDK vérifié dans cette exécution : Java 1.8.0_202, build 1.8.0_202-b08, 64-bit. La commande de tests ciblés `mvn -pl citymove-server,citymove-simulator,citymove-clients -am '-Dtest=PassengerEtaTest,PassengerScheduledArrivalsTest,CorbaServantsTest,SimulatedBusGpsTest,PassengerArrivalDisplayTest,PassengerScheduledArrivalDisplayTest,PassengerScheduledTripDisplayTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` a produit `BUILD SUCCESS` : server 17/17, Simulator 12/12, clients 12/12, total 41, aucun échec/erreur. Ces tests sont des tests ciblés (modèles ETA/horaires, utilitaires GPS et présentation) ; ils ne vérifient pas les fenêtres live ni la synchronisation des six bus en production.

Le packaging `mvn -pl citymove-server,citymove-simulator,citymove-clients,citymove-launcher -am -DskipTests package` a produit `BUILD SUCCESS` pour les sept modules sans `clean`. Shade a signalé les ressources recouvrantes usuelles (LICENSE, NOTICE, manifests et module-info) ; le JAR a été assemblé. Les avertissements d’API CORBA interne et d’opérations unchecked sont des avertissements de compilation existants, sans échec.

### Action live autorisée mais bloquée

L’utilisateur a explicitement autorisé l’action `Start` dans l’instance Simulator déjà ouverte. Au moment du contrôle, la fenêtre `CityMove | Bus Simulator` est minimisée. L’API UI disponible refuse l’observation et recommande `activate_window`/`get_window`, méthodes absentes de la documentation/outillage accessible. Je ne l’ai donc ni restaurée par un mécanisme non documenté ni démarrée à l’aveugle (le moteur pourrait déjà fonctionner). Aucun ACK ou nouvel échantillon live n’a été recueilli. Il faut que l’utilisateur restaure la fenêtre existante et me confirme qu’elle est visible ; je vérifierai d’abord son état avant tout clic Start.

Les contrôles CORBA/TCP/JMS live, les valeurs courantes des six bus dans les deux interfaces, les ETA/horaires actuels et le parcours exact de divergence restent non établis. Aucune commande de démarrage/arrêt/redémarrage d’un service n’a été exécutée ; aucune publication/consommation JMS ni action de gestion métier n’a eu lieu. Aucune source n’a été modifiée.

**Verdict intermédiaire de cette mission : NON VALIDÉ tant que la validation live autorisée ne peut pas être menée.**
