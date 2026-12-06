# F5N — Diagnostic ciblé TCP Simulator, Launcher et Passenger

**Projet :** `D:\Projects\CityMove`  
**Date/heure :** 2026-12-04 23:05:14 +01:00 (Africa/Lagos, UTC+01:00)

## Résumé exécutif

**Verdict global : `F5N DIAGNOSTIC INCOMPLET`.**

Les expirations TCP de F5M sont expliquées au niveau de l’environnement : le bind loopback sur un port éphémère fonctionne, mais la connexion cliente à ce même socket reçoit un refus Windows d’autorisation. Les cinq tests attendent tous une actualisation du dépôt et n’obtiennent aucun ACK; les traces de test n’exposent pas l’exception interne du simulateur. La cause est commune et fortement étayée par la sonde reproductible, mais l’exception n’a pas été enregistrée par chaque test individuel.

Les deux tests Launcher de cycle de vie échouent parce que l’identité du processus est refusée comme non vérifiée; les vérifications dépendent d’un inventaire PowerShell/CIM inaccessible dans ce contexte. Le faux négatif de la sonde de port a la même cause loopback confirmée. La protection de sécurité du Launcher refuse alors l’arrêt, conformément à son comportement prudent. L’inventaire CIM n’a pas permis de vérifier si les processus fixture `ChildMain` créés par les anciens tests ont terminé.

Le code Passenger, le JAR clients courant et le JAR clients de l’environnement F5F isolé ont été inspectés. Ils rendent les états connus sous forme de libellés et utilisent `Unavailable` pour un état nul/indisponible; aucun littéral ASCII `"-"` n’apparaît dans le chemin du statut. Le JAR réellement chargé par la fenêtre Passenger ne peut pas être identifié : la requête CIM read-only a été refusée. L’origine du tiret affiché reste donc non localisée.

Aucune correction de code/configuration n’a été appliquée. Les tests unitaires F5N ciblés passent; les vérifications nécessitant une connexion loopback ou une identité CIM restent bloquées. Le packaging Java 8 des sept projets réussit. Aucun service partagé n’a été touché.

## A. Cinq tests TCP Simulator

Les noms et points d’attente ci-dessous proviennent du test F5M et de ses rapports Surefire. Ils ne sont pas présentés comme une nouvelle exécution F5N. Les cinq tests ciblent tous un `TcpTelemetryServer` local avec port `0` (port éphémère), puis une `BusFleetSimulator` cliente vers `127.0.0.1`. Le serveur démarre et fournit son port; les échecs surviennent ensuite sur des conditions exigeant une télémétrie acceptée dans le dépôt.

| Test | Scénario et point exact d’échec F5M | Cause étayée / limite |
| --- | --- | --- |
| `acceleratedF5FModeStartsAndMovesAllSixScheduledBusesOverTcp` | Ligne 66 : attente 100 s de `allHaveFreshChangedPositions(repository, initial)`. | Le dépôt n’observe pas les six positions fraîches modifiées; le test n’atteint pas les assertions d’ACK/compteur. Port serveur éphémère, pas de conflit de port démontré. La connexion loopback cliente est refusée par les permissions de l’environnement. |
| `sendsPeriodicMovingTelemetryForAllSeededBuses` | Ligne 102 : attente 6 s de télémétrie mobile sur les six bus (et attente ultérieure de BUS-101). | Pas de télémétrie appliquée au dépôt; l’échec précède toute conclusion sur le calcul GPS. La politique de connexion loopback est la cause d’environnement étayée. |
| `assignedBusCanSendStationaryTelemetryWhileWaitingForItsFutureDeparture` | Ligne 151 : attente 3 s de progression de `lastUpdated` pour le heartbeat immobile de BUS-101. | Même un heartbeat sans mouvement n’atteint pas le dépôt; cela écarte l’hypothèse que les seules règles GPS ou horaires causent ce timeout. Connexion TCP cliente bloquée par la politique loopback. |
| `sendsDelayBreakdownRestartAndTelemetryPauseAndResume` | Ligne 176 : attente initiale 3 s de la première télémétrie, avant les transitions de statut. | Le test échoue avant les assertions retard/panne/reprise/silence; ces transitions n’ont donc pas été évaluées dans ce scénario. Même cause d’accès loopback. |
| `reconnectsAfterTheTcpServerRestartsOnItsPort` | Ligne 216 : attente initiale 3 s de télémétrie, avant la fermeture du premier serveur. | La phase de reconnexion n’est jamais atteinte. L’échec précède le redémarrage du serveur fixture; il ne démontre pas un défaut de reconnexion. Même cause d’accès loopback. |

Les traces Surefire indiquent `AssertionFailedError` depuis l’helper `await()` (ligne 271), avec le message générique « Les six bus n'ont pas transmis de télémétrie mobile », y compris pour certains scénarios d’un seul bus. Elles ne contiennent pas `fleet.getLastTcpError()` ni une exception TCP par test; le point précis au niveau du test est donc l’absence d’actualisation/ACK, et non une stack trace de `Socket.connect()`.

### Sonde réseau locale F5N

Sonde isolée exécutée avec `TcpListener(IPAddress.Loopback, 0)` puis `TcpClient.Connect()` vers son propre port attribué :

- bind `127.0.0.1:54288` : réussi;
- connexion cliente : refusée avec `System.Management.Automation.MethodInvocationException`, message Windows : **« Une tentative d’accès à un socket de manière interdite par ses autorisations d’accès a été tentée. [::ffff:127.0.0.1]:54288 »**.

Le listener et le client de la sonde ont été disposés dans le bloc `finally`. Aucun port partagé (61616, 1049, 1050 ou 9090) ni aucun service CityMove n’a été sollicité. Ce résultat reproduit exactement le type d’opération utilisée par `TcpTelemetryClient` et `ProcessSupervisor.isPortOpen()` et explique les échecs d’attente observés. Il n’identifie pas une erreur protocolaire ou métier.

## B. Trois tests Launcher

### Résultats et causes

| Test | Résultat F5M | Diagnostic F5N |
| --- | --- | --- |
| `ownedChildCanBeObservedAndStoppedWithoutTouchingExternalProcesses` | attendu `EXITED_NATURALLY`, reçu `REFUSED_UNVERIFIED` (ligne 372). | Le chemin de sécurité du Launcher appelle `verifyManaged()` et refuse l’arrêt sans identité vérifiée. L’inventaire source utilise PowerShell avec `Get-CimInstance Win32_Process` et `Get-NetTCPConnection`. Une sonde CIM read-only F5N, filtrée sur `java.exe`/Passenger, a échoué avec `Microsoft.Management.Infrastructure.CimException` : **« L’accès à une ressource CIM n’était pas disponible pour le client. »** La cause compatible avec les preuves est l’indisponibilité CIM/identité, pas un arrêt forcé ou une panne de la logique de protection. |
| `processDestroyFallbackIsDistinguishedFromNaturalExit` | attendu `TERMINATED_BY_DESTROY`, reçu `REFUSED_UNVERIFIED` (ligne 396). | Même refus d’identité non vérifiable. L’issue du processus fixture n’est pas affirmée. La protection doit refuser de tuer un PID dont l’identité n’est pas vérifiée. |
| `portProbeDetectsOpenAndClosedPorts` | attendu `true` pour le listener ouvert, reçu `false` (ligne 323). | Le test lie un `ServerSocket` sur `127.0.0.1` et demande à `ProcessSupervisor.isPortOpen()` de s’y connecter. Le bind fonctionne, mais la sonde cliente loopback F5N reçoit le refus d’autorisation ci-dessus. Aucun conflit de port n’est démontré. |

Les deux tests de cycle de vie lancent des `ChildMain` fixtures à partir du code de test. Leur `finally` tente d’appeler `stopOwnedProcess`, lequel doit refuser lorsque l’inspection de processus ne confirme pas le jeton/identité. La règle F5N interdit de les arrêter manuellement. Une requête CIM read-only après les anciens tests reste refusée : présence/absence et état final de ces fixtures **non vérifiés**. Aucun `taskkill`, arrêt global Java, arrêt manuel ou contournement n’a été utilisé.

### Tests Launcher sûrs relancés en F5N

Dix méthodes ciblées `ProcessSupervisorTest` ont été relancées sous JDK 8 et passent (10/10) : commandes Java 8/MANAGED, garde JVM incompatible, rollback simulé, ordre de dépendances, anti-doublons EXTERNAL, vérification d’identité simulée, composants attendus et traitement d’exécutable absent. La sélection inclut `portConflictBlocksFixtureLaunchAndExternalFixtureSurvivesStopAndClose`, qui lie un `ServerSocket` sur un port éphémère et lance temporairement un `ChildMain` de test; le test passe et son propre `finally` envoie la commande d’arrêt au fixture puis utilise le fallback prévu si nécessaire. Ce nettoyage est exécuté par le harness du test; aucun ChildMain n’a été arrêté manuellement en dehors du test. Les trois méthodes qui testent le vrai connect loopback ou la vérification réelle d’identité des ChildMain n’ont pas été relancées : le loopback est refusé et l’état des fixtures précédentes n’est pas vérifiable. Aucun résultat F5M ancien n’est compté comme succès F5N.

## C. Diagnostic Passenger et JAR

### Chaîne source observée

```text
Bus/BusState dans le dépôt serveur
  → CorbaDtoMapper.toDto(Bus) : BusStatus enum (null BusState → HORS_LIGNE)
  → PassengerServiceServant.getBusesForLine(lineId)
  → CORBA BusDTO.status
  → PassengerDashboardFrame.refreshBuses() / busById
  → availableBuses() / passengerStatus(bus.status)
  → StatusBadge reçoit et peint exactement le libellé
  → texte visible
```

Pour la grille d’arrivées planifiées :

```text
PassengerServiceServant.getScheduledArrivals(stationId)
  → CorbaDtoMapper ScheduledArrivalDTO(statusAvailable, status)
  → CORBA
  → PassengerDashboardFrame ajoute Row.status dans la colonne STATUS
  → PassengerScheduledArrivalDisplay.create()
  → PassengerArrivalDisplay.status(status)
  → arrivalTableRow() construit un JLabel sans renderer de remplacement
  → texte visible
```

### Valeurs de statut et chaînes de remplacement

- L’IDL définit `BusStatus` comme un enum avec `EN_SERVICE`, `EN_RETARD`, `EN_PANNE`, `HORS_LIGNE`; `BusDTO.status` et `ScheduledArrivalDTO.status` sont des enums, pas des chaînes libres.
- Le mapper serveur convertit un `BusState` nul en `HORS_LIGNE`. Pour une arrivée dont le statut n’est pas disponible, `statusAvailable=false`; Passenger rend `Unavailable`.
- Les états connus deviennent `In service`, `Delayed`, `Breakdown` et `Out of service`. Une valeur nulle ou non reconnue devient `Unavailable`/`Out of service` selon le chemin; aucune branche n’émet `-`.
- `StatusBadge` refuse un texte nul/vide et peint le texte reçu. Le tableau `STATUS` en arrivées place directement `Row.status` dans un `JLabel`.
- Une recherche exacte du littéral ASCII `"-"` dans le package Passenger source n’a rien trouvé. Les tirets em (`—`) répertoriés sont des espaces réservés dans ETA, temps planifié, station, ligne, identifiant ou sélecteur vide; ils ne sont pas dans la conversion de statut.

### Source, JARs présents et chemins documentés

- JAR clients courant construit en F5N : `citymove-clients/target/citymove-clients-1.0.0-SNAPSHOT.jar`, 223 120 octets, 04-12-2026 23:01:37 +01:00, SHA-256 `3CE02D4DE1FE8C6D06B8D9E3D9A3435514642122AECBAE0449261519ED67DE29`.
- JAR Launcher ombré courant : `citymove-launcher/target/citymove-launcher-1.0.0-SNAPSHOT.jar`, 4 791 329 octets, 04-12-2026 23:01:41 +01:00, SHA-256 `4E32FB4FAC4B431C04D7B2B3C8F6F510F7F6AD3BE8AC93A96F7AE098779768CA`. Il contient `PassengerDashboard`, `PassengerDashboardFrame`, `PassengerArrivalDisplay` et `PassengerScheduledArrivalDisplay`.
- JAR clients de l’environnement isolé F5F : `artifacts/f5f/isolated/project/citymove-clients/target/citymove-clients-1.0.0-SNAPSHOT.jar`, 223 120 octets, 04-12-2026 21:45:58 +01:00, SHA-256 `FF10806D0615CC8561398E7315AB5D7F371118270A7FCBF3D518AB6E5DBBEC9B`.
- `javap -c -p` sur le JAR clients F5N et le JAR isolé F5F montre les mêmes catégories de libellés d’état (`Unavailable`, `In service`, `Delayed`, `Breakdown`, `Out of service`). Le JAR isolé est distinct par empreinte; aucun des deux n’a le tiret comme libellé de statut dans le formatteur inspecté.
- Le `README.md` documente le lancement Passenger direct par Maven Exec Plugin depuis `citymove-clients`. Le Launcher construit aussi un enfant avec `-cp runtimeClasspath()` et la classe principale Passenger; ce classpath est dérivé du classpath de la JVM Launcher. Le POM Launcher produit un JAR ombré qui contient les clients.

La fenêtre active n’a pas pu être associée à l’un de ces JARs ou à un classpath connu. Le test CIM read-only filtrant les processus Passenger a été refusé; les traces de lancement consultées ne fournissent pas de ligne de commande d’un PID actif. Les commandes documentées et artefacts disponibles ne prouvent pas lequel est réellement chargé.

**Première étape où le tiret apparaît : non déterminée.** Aucun littéral ni formatteur de statut observé ne le crée dans le source/JAR vérifiés. L’écart peut être dans un binaire/processus différent ou une autre valeur effectivement rendue, mais ce sont des hypothèses non prouvées. Aucune correction n’est justifiée.

## E. Validations F5N et packaging

### Tests frais exécutés avec Maven 3.9.16 sous JDK 8

La commande de tests sans accès réseau/processus a ciblé `SimulatedBusGpsTest`, `PassengerArrivalDisplayTest`, `PassengerScheduledArrivalDisplayTest`, `PassengerScheduledArrivalsTest` et `PassengerEtaTest` :

- Simulator GPS : 12 réussis, 0 échec, 0 erreur, 0 ignoré.
- Passenger display : 9 réussis, 0 échec, 0 erreur, 0 ignoré.
- Serveur Passenger/ETA : 15 réussis, 0 échec, 0 erreur, 0 ignoré.

Puis les dix méthodes Launcher sûres indiquées plus haut : 10 réussies, 0 échec, 0 erreur, 0 ignoré.

**Total frais F5N : 46 tests réussis, 0 échec, 0 erreur, 0 ignoré**, répartis sur deux exécutions. Les cinq tests TCP en échec F5M et les trois méthodes Launcher bloquées n’ont pas été relancés, pour éviter de répéter des opérations que les permissions démontrées empêchent et de créer d’autres fixtures dont l’état ne peut être contrôlé.

### Packaging frais

Commande exécutée sous JDK 8 : `mvn.cmd -B -DskipTests package`. Résultat : `BUILD SUCCESS`, code retour 0, les sept projets du réacteur marqués `SUCCESS` : parent POM, Common, Server, Shared Swing UI, Clients, Simulator et Launcher. Le JAR Launcher ombré a été remplacé par la sortie fraîche; le plugin Shade a signalé des ressources/manifests/module-info chevauchants sans échec. Aucun `mvn clean` n’a été lancé. Les tests étaient volontairement ignorés pour cette phase de packaging.

Le processus PowerShell F5N a pointé localement `JAVA_HOME`/`PATH` vers `C:\Program Files\Java\jdk1.8.0_202`; aucune variable système n’a été changée. Les sorties Maven indiquent la compilation `target 1.8`. Le préambule `Accès refusé.` reste visible avant les logs Maven, mais l’invocation se poursuit et le packaging retourne 0; son origine interne reste non attribuée.

## Corrections, sécurité et prochaines étapes

- **Corrections de code/configuration :** aucune; les protections de sécurité du Launcher n’ont pas été affaiblies.
- **Services partagés :** aucun service, broker, Simulator, serveur ou fenêtre CityMove démarré, arrêté, redémarré ou modifié.
- **TCP/JMS partagés :** aucun port partagé contacté; aucun message JMS ni télémétrie envoyé.
- **ChildMain :** aucun arrêt manuel; état des éventuelles fixtures précédentes non vérifiable à cause du refus CIM.
- **Fichiers métier, POM, IDL, planning :** non modifiés.
- **Artefacts build :** classes, rapports Surefire et JARs sous `target` mis à jour par les tests/packaging F5N; JAR clients et Launcher ont les empreintes ci-dessus.
- **`mvn clean`, mode accéléré partagé, commit, push, F6 :** non utilisés.

Prochaines preuves requises : exécuter ces tests dans une session où la connexion loopback éphémère est autorisée et où CIM fournit l’identité de processus sans élévation; associer la fenêtre Passenger à son chemin/classpath avec une source déjà autorisée, puis relever le statut reçu et le texte transmis à la cellule. Tant que ces accès ne sont pas disponibles, ne pas modifier le formatteur Passenger ni les protections de processus.

