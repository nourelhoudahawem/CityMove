# CityMove — Rapport F4F

Date de validation : 3 décembre 2026 (heure locale affichée par les applications : Africa/Tunis).

## Résultat global

**PASS AVEC RÉSERVES.** Le serveur intégré a redémarré et Administration, Passenger et Control Center ont récupéré les données CORBA réelles. Passenger reçoit le planning partagé, mais les ETA et retards sont indisponibles en l'absence de télémétrie acceptée. Le Simulator se connecte au TCP, mais les télémétries observées sont rejetées. La progression du mouvement et la cohérence après télémétrie ne sont donc pas validées.

Aucun fichier de production, configuration, contrat CORBA/TCP/JMS ou test n'a été modifié dans cette mission. Aucun `mvn clean` n'a été exécuté. Le présent rapport et les captures sont des artefacts de validation.

## Environnement et redémarrage

- JDK utilisé : Oracle JDK 8 `C:\Program Files\Java\jdk1.8.0_202` ; Maven a indiqué Oracle 1.8.0_202.
- Maven : `D:\Apache\Maven\apache-maven-3.9.16` ; dépôt local du projet `D:\MavenCache\repository`.
- ActiveMQ préexistant PID 23836 et ORBD préexistant PID 14044 ont été préservés.
- Le serveur intégré préexistant PID 26840 a été identifié par sa commande, arrêté, puis relancé seul après libération de 9090. La sortie a indiqué `READY CORBA host=localhost namingPort=1050 TCP port=9090 JMS=tcp://localhost:61616`; le nouveau PID observé était 3672.
- Le redémarrage a permis aux clients relancés de se reconnecter. Le serveur intégré utilise le repository partagé annoncé par l'architecture.

Commande de lancement utilisée :

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk1.8.0_202'
$env:PATH="$env:JAVA_HOME\bin;D:\Apache\Maven\apache-maven-3.9.16\bin;$env:PATH"
$env:MAVEN_OPTS='-Dmaven.repo.local=D:\MavenCache\repository -Djava.io.tmpdir=D:\Temp'
mvn -pl citymove-server org.codehaus.mojo:exec-maven-plugin:3.5.0:java '-Dexec.mainClass=com.citymove.server.CityMoveIntegratedServer' '-Dexec.args=localhost 1050 9090'
```

## Vérifications

| Domaine | Résultat | Preuve / limite |
|---|---|---|
| Administration/CORBA | PASS | Refresh après redémarrage : 6 bus, 3 lignes, 12 stations et 6 courses de démonstration reçus. Les opérations de consultation affichées ont été actualisées depuis le serveur. |
| Courses partagées | PASS AVEC RÉSERVE | Toutes les courses portent les identifiants `DEMO-*`; les horaires sont clairement simulés. L1 et L3 apparaissent cohérentes. La présentation Passenger de L2 observée semble n'afficher que deux arrêts (06:00–06:10), alors que `DataSeeder` fabrique un arrêt par station de ligne, toutes les 5 minutes, et la ligne L2 comprend cinq stations (durée attendue 20 minutes). La cause n'a pas été déterminée par une trace CORBA brute pendant cette validation : divergence à investiguer, sans correction appliquée. |
| Passenger/CORBA et ETA | PASS AVEC RÉSERVE | Trois lignes et courses de démonstration visibles. La capture de station indique ETA et arrivée estimée indisponibles, état `Out of service`, retard indisponible. Il n'y avait pas de télémétrie fraîche acceptée, donc aucun ETA/retard réel ne pouvait être confirmé. Aucun retard n'a été inventé. |
| Control Center | PASS AVEC RÉSERVE | Nouvelle session après redémarrage : connexion CORBA rétablie, 6 bus visibles, tous hors ligne faute de télémétrie fraîche, et alertes `via JMS` visibles. Les alertes de perte de signal/hors ligne sont cohérentes avec l'inactivité. PANNE, RETARD et REPRISE_SERVICE n'ont pas été déclenchés volontairement dans cette mission. |
| Simulator/TCP | FAIL pour l'acceptation de télémétrie | Connexion au port TCP 9090 établie au clic Start. Le journal de l'interface a ensuite montré des rejets répétés `Télémétrie obsolète ou relation ligne/station invalide` (compteur observé : 156). La simulation a été arrêtée depuis l'interface. Aucune progression acceptée n'a été démontrée ; les ETA et l'actualisation des positions ne peuvent donc pas être validés. |
| JMS | PARTIAL | Broker ActiveMQ préexistant disponible et Control Center connecté à sa source d'alertes ; des alertes hors ligne/perte de signal sont affichées. Pas de scénario métier contrôlé déclenchant PANNE, RETARD ou reprise de service, et aucun test indépendant de publication/réception n'a été lancé. La validation JMS complète n'est pas revendiquée. |
| Tests automatisés ciblés | PASS | `mvn -pl citymove-server '-Dtest=DemonstrationScheduleTest,NetworkRepositoryTest,PassengerScheduledArrivalsTest,PassengerEtaTest,CorbaServantsTest' test` — BUILD SUCCESS, 37 tests, 0 échec, 0 erreur, 0 ignoré. Exécutés avec Oracle JDK 8 ; sans démarrer de broker ou de second serveur par la commande de test. |

Les tests ont vérifié le modèle/repository et les servants concernés, mais ne remplacent pas l'acceptation TCP en conditions intégrées.

## Diagnostic Simulator (sans modification)

L'interface fraîchement lancée s'est connectée à TCP 9090 mais a reçu des rejets métier. La lecture du code indique que la télémétrie d'un bus planifié en attente émet `tripId` et `motionMode` nuls, alors que le serveur exige une combinaison explicite et cohérente pour un bus affecté. Cela constitue une piste directement liée au code, mais le journal côté client ne donne qu'un motif générique et les champs exacts du JSON transmis n'ont pas été capturés dans cette mission. La condition de rejet précise reste donc **à confirmer par une trace décodée ou instrumentation de diagnostic autorisée**. Aucune correction n'a été faite.

## Captures réelles

Captures d'écrans des applications en exécution, inspectées visuellement. Les données de planning proviennent du serveur; les courses `DEMO-*` sont simulées et non officielles.

| Capture | Dimensions |
|---|---:|
| [administration-six-trips.jpg](administration-six-trips.jpg) | 1139 × 714 |
| [control-center-after-restart.jpg](control-center-after-restart.jpg) | 1139 × 714 |
| [passenger-arrivals-and-eta.jpg](passenger-arrivals-and-eta.jpg) | 1139 × 714 |
| [passenger-overview-after-restart.jpg](passenger-overview-after-restart.jpg) | 1139 × 714 |
| [passenger-planning-line1.jpg](passenger-planning-line1.jpg) | 1536 × 816 |
| [passenger-planning-line2.jpg](passenger-planning-line2.jpg) | 1536 × 816 |
| [passenger-planning-line3.jpg](passenger-planning-line3.jpg) | 1536 × 816 |
| [passenger-station-arrivals.jpg](passenger-station-arrivals.jpg) | 1536 × 816 |
| [simulator-after-restart.jpg](simulator-after-restart.jpg) | 1139 × 714 |
| [simulator-telemetry-rejected.jpg](simulator-telemetry-rejected.jpg) | 1139 × 714 |

Les captures montrent les écrans disponibles; une capture Simulator ne prouve pas que ses télémétries ont été acceptées.

## Processus et limites de vérification finale

Dernier état de processus observé pendant les opérations : ActiveMQ PID 23836, ORBD PID 14044, serveur intégré PID 3672, Administration PID 26784, Passenger PID 24424 (une ancienne instance PID 15580 a été laissée intacte), Control Center PID 21712 et Simulator PID 9860. La simulation a été arrêtée par le bouton Stop; les interfaces sont restées ouvertes. L'ancien Control Center PID 23160 et l'ancien Simulator PID 9688 ont été remplacés après vérification de leur identité; le serveur PID 26840 est celui remplacé au redémarrage autorisé.

Un contrôle de processus/ports supplémentaire en fin de rédaction n'a pas pu être établi : l'accès Windows CIM a échoué (« ressource CIM non disponible »), et `tasklist` a retourné une erreur d'authentification dans l'environnement d'exécution. `git status` n'est pas disponible car ce dossier d'exécution ne contient pas de répertoire `.git`. Les dimensions des captures et leur présence ont, elles, été vérifiées. Ainsi, les PID/ports ci-dessus sont le dernier état observé durant la mission, pas une garantie d'état au moment où ce rapport est remis.

## Recommandation

Ne pas déclarer la validation intégrée complète. Avant démonstration, investiguer en lecture contrôlée le rejet du premier message Simulator (incluant les valeurs `motionMode`, `tripId`, bus, ligne et station cible), puis refaire le scénario TCP afin de constater au moins une télémétrie acceptée, la progression des stations et le rafraîchissement des ETA. Vérifier également l'incohérence apparente de durée/arrêts Passenger L2. Cette mission s'arrête ici, sans commencer F5.
