# CITYMOVE — Rapport F4G

Date : 3 décembre 2026. Projet : D:\Projects\CityMove.

## Statut

**PASS AVEC RÉSERVES.** Les causes code des rejets de télémétrie d’attente et de l’affichage d’un parcours L2 partiel ont été corrigées avec des changements minimaux. Les tests ciblés, le probe CORBA lecture seule et le build sont concluants.

La validation opérationnelle complète n’est pas acquise : le Simulator vivant n’a pas été redémarré avec les classes corrigées, l’ETA live reste indisponible car les bus sont hors ligne, le test CORBA en processus isolé ne peut pas démarrer un second ORBD à cause du port interne 1049 préexistant, et le test JMS embarqué ne peut pas lier 61616 déjà utilisé.

Aucun format JSON TCP, IDL/CORBA, JMS, POM ou configuration n’a changé. Aucun mvn clean, aucune suppression, et aucune modification des autres interfaces. Aucun processus préexistant n’a été arrêté.

## Audit initial et diagnostics

| Élément | État constaté | Cause / conclusion | Correction |
|---|---|---|---|
| JSON Simulator | Sérialisation et séparateur newline compatibles avec TcpJsonCodec; le client attend une réponse avant le commit F2. | Aucune divergence de contrat observée. | Aucune modification du protocole. |
| Validation TCP | Le serveur valide mode, identités, ligne, station cible, segment, timestamp et progression du trip. | En attente, le Simulator remplaçait la cible initiale par la station d’origine alors que tripId et motionMode restent absents avant départ. La cible différait de celle du repository; celui-ci rejetait correctement cette progression non associée. | Conserver la prochaine station comme cible pendant l’attente; validations serveur inchangées. |
| Identifiants bus/ligne | BUS-101 à BUS-106 et L1 à L3 cohérents dans les tests et les données CORBA consultées. | Aucune incohérence démontrée. | Aucune. |
| Coordonnées | Stations définies par CityMoveNetworkDefinition; le Simulator utilise les coordonnées CORBA pour les profils réseau. | Aucun défaut de coordonnées démontré pour le rejet d’attente. | Aucune. |
| Timestamp | Epoch milliseconds, contrôle strict de fraîcheur côté repository. | Pas la cause du défaut établi. | Aucune. |
| Repository partagé | TcpTelemetryServer transmet à NetworkRepository.applyTelemetry(); CORBA interroge le même repository. | Contrôles cohérents et conservés. | Aucun changement de production serveur. |
| ETA et retard | ETA calculé côté serveur pour une course active précise et une vitesse valide; l’interface exige le même trip, bus, ligne et station. | Le probe live retourne ETA indisponible car les bus L2 sont HORS_LIGNE. Aucun retard live fiable. | Aucun ETA ni retard inventé. |
| Ligne L2 | Probe CORBA : ST-5, ST-10, ST-2, ST-6, ST-7. Les deux trips L2 ont cinq arrêts; Passenger CORBA retourne une arrivée exacte pour chacun. | Les données Seeder, DTO et serveur sont cohérents. Le rendu Passenger assemblait les arrêts disponibles en cache sans valider la continuité jusqu’au terminus; la capture F4F montrait ainsi une carte partielle (Port → Place République, deux arrêts). L’état exact du chargement asynchrone lors de la capture ne peut pas être reconstitué. | Le rendu écarte maintenant les suites discontinues ou sans terminus et affiche « loading/unavailable ». Les suffixes continus d’un trip actif restent admis. |

### Preuve du probe CORBA L2

Probe Nashorn/JDK 8 en lecture seule sur les services actifs via Naming Service localhost:1050 :

- Ligne L2 : ST-5, ST-10, ST-2, ST-6, ST-7.
- DEMO-L2-103 / BUS-103 : cinq arrêts; les cinq appels Passenger getScheduledArrivals retournent le trip, la station et l’heure prévus correspondants.
- DEMO-L2-104 / BUS-104 : idem, cinq arrêts.
- Les dix réponses retournent etaAvailable=false et le statut HORS_LIGNE.

Les horaires DEMO-* sont simulés et non officiels.

## Corrections apportées

1. **Simulator** : SimulatedBus.telemetry() conserve route.targetStation(segmentIndex) pendant WAITING et REPOSITIONING_ARRIVED. Aucun tripId commercial ni mode de déplacement n’est envoyé avant le départ. Les modes SCHEDULED_TRIP, REPOSITIONING et UNSCHEDULED et le commit après ACK restent inchangés.
2. **Passenger L2** : un utilitaire valide que les arrêts présentés forment une séquence contiguë jusqu’au terminus. Une liste partielle/non contiguë ne passe plus pour le parcours complet.
3. **Serveur** : aucune modification du code de production; les validations strictes restent intactes.

Formule de retard existante :

    estimatedArrival = now + etaMinutes × 60 000
    signedDelayMinutes = round((estimatedArrival − plannedArrival) / 60 000)

Le calcul est indisponible si tripId, busId, lineId ou stationId ne correspondent pas, si le bus est hors ligne/en panne, ou si l’ETA/vitesse n’est pas fiable.

## Fichiers modifiés ou créés

- citymove-simulator/src/main/java/com/citymove/simulator/SimulatedBus.java
- citymove-simulator/src/test/java/com/citymove/simulator/SimulatedBusGpsTest.java
- citymove-simulator/src/test/java/com/citymove/simulator/SixBusSimulatorTcpIntegrationTest.java
- citymove-server/src/test/java/com/citymove/server/repository/NetworkRepositoryTest.java
- citymove-server/src/test/java/com/citymove/server/corba/DemonstrationScheduleTest.java
- citymove-clients/src/main/java/com/citymove/clients/passenger/PassengerDashboardFrame.java
- citymove-clients/src/main/java/com/citymove/clients/passenger/PassengerScheduledTripDisplay.java (créé)
- citymove-clients/src/test/java/com/citymove/clients/passenger/PassengerScheduledTripDisplayTest.java (créé)
- artifacts/f4g/F4G_REPORT.md (créé)

Maven a aussi recompilé classes/JAR des modules Common, Server, UI, Simulator et Clients, et actualisé des rapports Surefire sous target. Le dossier n’a pas de métadonnées .git, donc aucun état Git fiable des changements antérieurs n’est disponible. Aucun autre fichier source n’a été intentionnellement édité.

## Tests et build

JDK : Oracle JDK 1.8.0_202. Maven 3.9.16. Dépôt : D:\MavenCache\repository.

| Commande/scénario | Résultat réel |
|---|---|
| mvn -pl citymove-server -Dtest=NetworkRepositoryTest,DemonstrationScheduleTest,PassengerScheduledArrivalsTest,PassengerEtaTest,CorbaServantsTest,CorbaGenerationTest,TcpTelemetryServerTest,NetworkEventServiceTest test (loopback autorisé) | **47 tests : 47 réussis, 0 échec, 0 erreur, 0 ignoré.** CORBA servants, planning L2, ETA, repository, serveur TCP local et test unitaire JMS. |
| mvn -pl citymove-simulator -Dtest=SimulatedBusGpsTest,BusFleetSimulatorRejectionTest,BusFleetSimulatorPauseTest,BusFleetSimulatorMetricsTest,SixBusSimulatorTcpIntegrationTest test (loopback autorisé) | **23 tests : 23 réussis.** Régression F2, attente, rejet/rollback, reprise réseau et TCP six bus libres. Le test ajouté reçoit un ACK réel pour un heartbeat immobile d’un bus affecté avec départ futur; le trip ne démarre pas avant l’heure prévue. |
| mvn -pl citymove-clients -Dtest=PassengerScheduledTripDisplayTest,PassengerScheduledArrivalDisplayTest,PassengerArrivalDisplayTest,PassengerScheduleCompatibilityTest,PassengerOfflineStartupTest,DelayCalculatorTest test | **24 tests : 24 réussis.** Affichage ETA/retard, compatibilité, hors ligne et suites d’arrêts complètes/partielles. |
| mvn -pl citymove-clients test | **43 tests : 42 réussis, 1 échec.** CorbaProcessIntegrationTest n’a pas démarré son ORBD de test. L’ORBD existant PID 14044 détient le port interne fixe 1049, en plus du Naming Service 1050. Les tests Swing restants ont réussi. |
| Probe CORBA lecture seule vers les services actifs | **PASS** pour lignes, courses, cinq arrêts L2 et horaires; ETA indisponible puisque statuts HORS_LIGNE. |
| mvn -pl citymove-server,citymove-clients,citymove-simulator -am -DskipTests package | **BUILD SUCCESS**, modules sélectionnés et dépendances compilés/packagés en Java 8. |

Une première exécution non élevée a reçu SocketException: Permission denied sur des connexions loopback; les suites TCP ciblées ont ensuite réussi avec accès loopback autorisé. JmsIntegrationTest embarque un broker sur 61616 et a échoué à l’initialisation avec Address already in use car le broker préexistant PID 23836 détenait déjà le port. Aucun second broker n’a été lancé ni arrêté.

PhaseAF3IntegratedScenarioTest a échoué avant le lancement du serveur : ORBD n’a pas répondu. Le lancement de diagnostic ORBD a confirmé un BindException sur 0.0.0.0:1049, port occupé par l’ORBD existant PID 14044. Le processus temporaire s’est terminé; aucun serveur CityMove de test n’est resté actif.

## Validation live et métriques

Listeners vérifiés en fin de mission :

- ORBD PID 14044 — ports 1049 et 1050.
- ActiveMQ PID 23836 — port 61616.
- CityMoveIntegratedServer PID 3672 — port TCP 9090, connexions CORBA/JMS établies.
- Control Center PID 21712; Passenger PID 24424 et ancien Passenger PID 15580; Administration PID 26784.
- Simulator préexistant PID 9860, fenêtre « CityMove | Bus Simulator » : Simulation stopped, TCP connected, ancien journal de rejets visible.

Aucun de ces processus n’a été arrêté. Le Simulator préexistant n’a pas été redémarré : il avait déjà chargé l’ancienne classe en mémoire, et le contrôle UI est devenu inaccessible après minimisation/interruption d’entrée utilisateur. Aucun flux concurrent n’a été lancé pour les mêmes bus.

- Télémétries acceptées en tests : ACK vérifié pour le heartbeat Simulator d’attente; le test six bus libres vérifie les mises à jour de position/timestamp pour les six bus.
- Quantité exacte de trames dans les boucles d’intégration : non instrumentée; aucune valeur globale n’est inventée.
- Télémétries live après correction : aucune envoyée.
- Rejets live après correction : aucun observé. Le compteur 156 visible dans l’ancienne fenêtre appartient à F4F et n’est pas compté en F4G.
- JMS : connexions au broker existant; aucun événement métier PANNE/RETARD/REPRISE_SERVICE déclenché. Validation événementielle complète non testée.

## Captures

Aucune nouvelle capture n’a été enregistrée dans artifacts/f4g. Une observation UI temporaire a confirmé que le Simulator était arrêté, TCP connecté et affichait des rejets antérieurs; la fenêtre est ensuite devenue minimisée et l’outil d’automatisation a refusé son accès après reprise d’entrée utilisateur. Les images F4F restent dans artifacts/f4f et ne sont pas présentées comme preuves visuelles F4G.

## Limites et prochaine validation

1. Pour une preuve live, remplacer uniquement le Simulator PID 9860 après fermeture contrôlée de cette instance, puis lancer les classes reconstruites. Préserver ORBD, ActiveMQ, serveur, Passenger, Administration et Control Center.
2. Les courses de démonstration sont prévues le 4 décembre 2026 à 06:00, Africa/Tunis. Respecter les départs; ne pas déplacer les horaires.
3. Refaire l’observation des positions et ETA après ACK TCP; calculer le retard seulement pour un trip exact et une ETA active fiable.
4. Réexécuter le test CORBA en processus séparé quand aucun ORBD ne détient 1049. Réexécuter le test JMS embarqué uniquement si 61616 est libre, sans arrêter le broker existant.
5. Capturer Passenger après chargement complet L2 pour confirmer visuellement les cinq arrêts et ETA indisponible hors ligne.

Le critère « six bus transmettent en live, positions acceptées, ETA/retards validés » n’est pas satisfait. Statut final : **PASS AVEC RÉSERVES**.
