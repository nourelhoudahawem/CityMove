# F5U — Correction Admin et démarrage sécurisé du Simulator

**Projet :** `D:\Projects\CityMove`  
**Date :** 5 décembre 2026  
**Verdict : `PASS AVEC RÉSERVES`

## 1. Défaut initial

`SimulatorDashboardFrame` chargeait lignes et courses une fois au démarrage. Après un échec CORBA, `scheduleOperationsAvailable` restait faux; aucune nouvelle tentative automatique n’était faite et `startSimulation()` démarrait auparavant la flotte avec `emptyMap()`. L’interface ne distinguait pas une erreur de disponibilité d’un planning Admin réellement vide.

## 2. Correction implémentée

- Remplacement de l’ancien booléen d’état de disponibilité par `ScheduleLoadState`, qui distingue `LOADING`, `UNAVAILABLE`, `EMPTY` et `LOADED`, mémorise le nombre de courses, l’heure du chargement et la raison d’échec, et verrouille les demandes concurrentes.
- Chargement initial Admin maintenu; en cas d’échec, état d’indisponibilité explicite, bouton de retry et nouvelle tentative automatique temporisée (15 secondes). L’état Swing est actualisé depuis les callbacks `SwingWorker` sur l’EDT.
- Avant chaque démarrage planifié, lecture Admin fraîche obligatoire. Une réponse vide, une course invalide ou l’absence de course pour un bus sélectionné bloque le lancement. Les courses du résultat sont validées contre les itinéraires des bus avant de créer la flotte.
- Ajout d’un choix explicite « Local simulation without Admin schedule », décoché par défaut, pour conserver le parcours local sans planning. L’interface annonce clairement ce mode; il ne représente pas une course planifiée.
- Les règles de départ et le délai `START_GRACE_MILLIS = 5 000` restent inchangés. Aucun IDL, contrat CORBA, protocole TCP/JMS, horaire, module Server/Clients ou mécanisme Launcher n’a été modifié.

## 3. Fichiers modifiés

- `citymove-simulator/src/main/java/com/citymove/simulator/SimulatorDashboardFrame.java`
- `citymove-simulator/src/main/java/com/citymove/simulator/ScheduleLoadState.java` (nouveau)
- `citymove-simulator/src/test/java/com/citymove/simulator/ScheduleLoadStateTest.java` (nouveau)
- `citymove-simulator/src/test/java/com/citymove/simulator/SimulatorSwingSmokeTest.java`

Le smoke test utilise un port CORBA aléatoire réservé puis libéré et le mode local explicite. Son fixture TCP est en mémoire et isolée; aucune connexion aux services partagés n’est configurée.

## 4. Tests

### Simulator

- `ScheduleLoadStateTest` : 9 réussis. Couvre chargement initial, indisponibilité puis reprise, premier échec puis succès, planning vide, échec avant démarrage, affectation des six bus, refus de démarrer sans courses, absence de requêtes concurrentes et tolérance de départ inchangée.
- `SimulatedBusGpsTest` : 12 réussis, incluant la règle existante `COURSE_MISSED` après la fenêtre conservée de cinq secondes.
- `SimulatorSwingSmokeTest` : 3 cas; 2 réussis, le test `simulatorButtonsControlARealTcpFleet` est sauté lorsque Windows refuse la connexion à la fixture loopback isolée.
- Passe ciblée finale : 24 tests reportés, 0 échec, 1 skip (23 exécutés avec succès).

### Server et Clients

- Server — tests planning `DemonstrationScheduleTest` et `PassengerScheduledArrivalsTest` : 8 réussis.
- Clients — tests d’affichage et compatibilité du planning Passenger/Admin : 15 réussis.
- Une tentative de suite Server complète a reporté 20 tests réussis, puis Surefire a terminé en erreur car la JVM forkée s’est arrêtée anormalement après le test JMS isolé. Les tests planning ciblés ont ensuite passé seuls. Cette anomalie de processus reste une réserve; elle ne signale pas d’échec d’assertion dans les 20 résultats rapportés.
- Aucun test ne contacte intentionnellement l’instance partagée. Le refus Windows sur connexion loopback n’a pas été contourné.

## 5. Packaging Java 8 / Maven

Java `1.8.0_202` et Maven `3.9.16`. Commande finale : `mvn package -DskipTests` (après exécution séparée des tests; aucun `mvn clean`). Build réussi pour les sept entrées du reactor : parent POM et six modules applicatifs. JAR produits et vérifiés :

- `citymove-common/target/citymove-common-1.0.0-SNAPSHOT.jar`
- `citymove-server/target/citymove-server-1.0.0-SNAPSHOT.jar`
- `citymove-ui/target/citymove-ui-1.0.0-SNAPSHOT.jar`
- `citymove-simulator/target/citymove-simulator-1.0.0-SNAPSHOT.jar`
- `citymove-clients/target/citymove-clients-1.0.0-SNAPSHOT.jar`
- `citymove-launcher/target/citymove-launcher-1.0.0-SNAPSHOT.jar` (JAR assemblé/shadé)

## 6. Limites et validation runtime

Cette mission valide la correction logicielle; elle ne valide pas les six bus réels. Aucun Simulator partagé n’a été démarré ou redémarré, aucun service partagé touché, aucune télémétrie ni message JMS publié. Les ACK TCP, le chargement réel de six courses Admin, les positions Passenger/Control Center et la transition runtime WAITING → ACTIVE restent à vérifier dans une étape runtime autorisée. Le cas Swing loopback est bloqué par Windows et a été sauté, pas contourné.

Pour la validation runtime, lancer/observer le Simulator selon la gestion Launcher existante, confirmer les six courseId dans son état « Planning chargé », démarrer une seule fois, puis relever les transitions, coordonnées et ACK réels pour chaque bus. Ne pas inférer ces résultats des tests isolés.

## 7. Verdict

Le démarrage sans planning n’est plus implicite : Admin est réessayé, le planning est relu avant chaque démarrage planifié, et un planning vide ou incomplet bloque la flotte. Le mode local sans horaire exige maintenant une sélection explicite. Les tests ciblés et le packaging Java 8 réussissent, avec le test loopback sauté sous restriction Windows et une anomalie de fermeture Surefire sur une exécution Server complète.

**Verdict final : `PASS AVEC RÉSERVES`.**
