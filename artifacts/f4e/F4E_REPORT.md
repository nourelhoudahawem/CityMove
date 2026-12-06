# F4E — Planning, arrivées Passenger et validation

**Projet :** `D:\Projects\CityMove`  
**Statut : PASS AVEC RÉSERVES**

## Résumé

Le seeder crée désormais six courses de démonstration cohérentes lors de l'initialisation d'un repository vide. Les opérations CORBA et le modèle de course existants suffisent; aucun contrat n'a été modifié. Passenger dispose d'une page Planning distincte, d'une vue d'ensemble synthétique et d'un horodatage de dernière actualisation. Les tests ciblés passent sous Oracle JDK 8.

La réserve est liée au serveur intégré déjà en cours d'exécution : son repository mémoire a été créé avant l'ajout du seeder de courses. Administration et Passenger y constatent donc encore zéro course. Le serveur préexistant n'a pas été arrêté ni redémarré; il faut le redémarrer une fois pour charger les six courses en mémoire.

## Diagnostic et source des données

- `CityMoveIntegratedServer` appelle `DataSeeder.seedIfEmpty(repository)` au démarrage.
- Avant F4E, `DataSeeder` créait les 12 stations, 3 lignes et 6 bus, mais aucun `ScheduledTrip`. C'est la raison démontrée du `listScheduledTrips()` vide.
- Le modèle `ScheduledTrip` conserve la ligne, le bus affecté, le départ et les instants de passage pour chaque station. `NetworkRepository` valide la ligne, le bus, l'ordre complet des stations et les chevauchements.
- Passenger charge les arrivées planifiées via `PassengerService.getScheduledArrivals(stationId)`. Ses ETA restent fournies par `getEstimatedArrivals`; le calcul d'avance/retard exige toujours une correspondance exacte de `tripId`, `busId`, `lineId` et `stationId`.
- `DemoSchedule` et `passenger-schedule.properties` restent inchangés. Le planning local n'est utilisé que si l'ancien serveur renvoie `BAD_OPERATION` pour l'opération de planning; le serveur actuel supporte cette opération et retourne une liste vide.

## Planning ajouté

À la création d'un repository vide, six trajets `DEMO-*` sont initialisés pour les six bus existants :

| Bus | Ligne | Course |
|---|---|---|
| BUS-101 | L1 | DEMO-L1-101 |
| BUS-102 | L1 | DEMO-L1-102 |
| BUS-103 | L2 | DEMO-L2-103 |
| BUS-104 | L2 | DEMO-L2-104 |
| BUS-105 | L3 | DEMO-L3-105 |
| BUS-106 | L3 | DEMO-L3-106 |

Le départ de service est placé au prochain 06:00 dans `Africa/Tunis` (aujourd'hui si cette heure est encore à venir, sinon le lendemain). Le second bus de chaque ligne part 15 minutes plus tard. Le parcours reprend toute la séquence ordonnée de stations définie pour la ligne; les passages sont espacés de cinq minutes et le premier passage correspond au départ. Le sens est défini par cette séquence, car le modèle ne possède pas de champ `direction` séparé. Ces horaires sont simulés, non officiels. Les `tripId` commencent par `DEMO-` et Passenger l'indique explicitement.

## Changements réalisés

- `citymove-server/src/main/java/com/citymove/server/repository/DataSeeder.java` : création des six courses de démonstration au prochain service quotidien.
- `citymove-server/src/test/java/com/citymove/server/repository/NetworkRepositoryTest.java` : vérification que le seed crée six trajets affectés, cohérents avec leurs lignes et bus, et qu'un second seed ne les duplique pas.
- `citymove-server/src/test/java/com/citymove/server/corba/DemonstrationScheduleTest.java` : vérification des six courses par `AdminService.listScheduledTrips()`, des trois lignes, des six bus uniques, du prochain départ à 06:00 Tunis et de la visibilité de chaque course à son origine via Passenger.
- `citymove-clients/src/main/java/com/citymove/clients/passenger/PassengerDashboardFrame.java` : onglet Planning alimenté par les courses CORBA, parcours et heures par station, indication `DEMO-*`, cartes d'aperçu alimentées par les lignes/bus/ETA/statuts réels, et heure de dernière actualisation.
- `citymove-clients/src/main/java/com/citymove/clients/common/NetworkMapPanel.java` : sur la carte Passenger uniquement, les étiquettes des bus dont les marqueurs se recouvrent sont déportées avec un trait de repère; les marqueurs isolés gardent leur affichage précédent. Le rendu Control Center n'est pas changé.
- `citymove-clients/src/test/java/com/citymove/clients/ui/SwingDashboardSmokeTest.java` : test de navigation vers Planning; les accès existants restent couverts.

Aucun changement n'a été apporté à l'IDL, aux DTO, aux POM, à CORBA, TCP, JMS, Administration, Control Center ou Simulator. Aucun stockage externe n'a été ajouté.

## Affichage Passenger

- L'accueil sépare les indicateurs lignes, bus actifs, prochaine arrivée et bus dont le statut est `EN_RETARD`.
- Les ETA et heures estimées proviennent du service Passenger et sont actualisées automatiquement. Un ETA absent reste affiché comme indisponible.
- La table des arrivées garde distincts l'heure prévue, le temps restant planifié, l'ETA, l'heure estimée, le statut opérationnel et le retard.
- Le retard reste indisponible lorsqu'aucune course planifiée n'est associable de façon exacte; il n'est jamais déduit du seul statut `EN_RETARD`.
- Dans le repository du serveur encore actif pendant cette validation, le nombre réel de courses est zéro. La page Planning et la section d'arrivées planifiées affichent donc honnêtement l'état vide; elles ne montrent ni exemple ni horaires fabriqués.

## Tests et compilation

Oracle JDK `1.8.0_202` et Maven `3.9.16` ont été vérifiés. Aucun `mvn clean` n'a été exécuté.

| Module / suite | Résultat final |
|---|---:|
| Server : `DemonstrationScheduleTest`, `NetworkRepositoryTest`, `PassengerEtaTest`, `PassengerScheduledArrivalsTest`, `CorbaServantsTest` | 37 tests, 0 échec, 0 erreur, 0 ignoré |
| Clients : `NetworkMapPanelTest`, `SwingDashboardSmokeTest`, `ControlDashboardFrameTest`, `PassengerScheduleCompatibilityTest`, `PassengerArrivalDisplayTest`, `PassengerScheduledArrivalDisplayTest`, `DelayCalculatorTest`, `PassengerOfflineStartupTest`, `DemoScheduleTest` | 37 tests, 0 échec, 0 erreur, 0 ignoré |
| Simulator : `BusFleetSimulatorRejectionTest`, `SimulatedBusGpsTest`, `BusFleetSimulatorPauseTest` | 15 tests, 0 échec, 0 erreur, 0 ignoré |
| **Total des suites ciblées** | **89 tests, 0 échec, 0 erreur, 0 ignoré** |

Le premier essai des 15 tests Simulator dans le sandbox a échoué sur trois tests TCP avec `Permission denied: connect`; le rerun avec accès aux sockets locales autorisé a réussi 15/15. Aucun service CityMove n'a été démarré par ces tests.

Commande de build finale :

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk1.8.0_202'
$env:PATH = "$env:JAVA_HOME\bin;D:\Apache\Maven\apache-maven-3.9.16\bin;$env:PATH"
mvn -pl citymove-server,citymove-clients -am -DskipTests package
```

Résultat : `BUILD SUCCESS` pour Parent, Common, Server, UI et Clients. Les tests Simulator ont été lancés séparément.

## Vérifications opérationnelles

- Administration connectée : 6 bus, 3 lignes, 12 stations; la page des courses affiche actuellement `No scheduled trips yet`.
- Control Center connecté : flotte de 6 bus et états/alertes affichés.
- Passenger mis à jour (PID 24424) connecté : les cartes affichent les nombres reçus du serveur; l'accueil montre les ETA réelles et l'actualisation, l'écran arrivées sépare ETA/heure estimée/statut/retard, et Planning affiche l'absence réelle de courses. Aucun retard planifié n'est calculable avec zéro course.
- Simulator préexistant connecté à TCP `localhost:9090`, simulation active et télémétries acquittées.
- ActiveMQ est déjà actif; Passenger a pu se connecter au consommateur JMS. Aucun événement métier n'a été provoqué artificiellement pendant F4E. Control Center affichait les alertes existantes.
- Ports vérifiés à la fin : 1050 → PID 14044, 61616 → PID 23836, 9090 → PID 26840. Ces trois processus n'ont pas été arrêtés ni redémarrés.
- PID 24424 est la nouvelle instance Passenger lancée pour valider les sources F4E; l'ancienne instance Passenger PID 15580, les autres processus d'interface et le Simulator sont restés en place. Les processus de service sont restés aux PID 23836 (ActiveMQ), 14044 (ORBD) et 26840 (serveur intégré), avec les ports 61616, 1050 et 9090 à l'écoute.

## Captures réelles

Les huit captures ci-dessous proviennent des fenêtres CityMove exécutées et inspectées; chacune mesure 1139 × 714 pixels. Les captures Passenger ont été actualisées après le changement final de disposition des libellés de la carte.

- [Administration — réseau et six bus](administration-live.jpg)
- [Administration — courses présentes dans le serveur actif (liste vide)](administration-live-schedule-empty.jpg)
- [Control Center — flotte et alertes](control-center-live.jpg)
- [Passenger — vue d'ensemble avec cartes live](passenger-overview-live.jpg)
- [Passenger — arrivées live et ETA, planning serveur vide](passenger-arrivals-live.jpg)
- [Passenger — station sélectionnée, prochains bus et ETA](passenger-stations-live.jpg)
- [Passenger — page Planning, liste serveur vide](passenger-planning-server-empty.jpg)
- [Simulator — télémétrie TCP active](simulator-live.jpg)

## Limites et suite nécessaire

Le serveur est un processus à repository mémoire. La nouvelle graine de planning ne peut pas modifier le repository qui existait déjà lors de son démarrage. Les six courses seront consultables par Administration, Passenger et Simulator après un redémarrage contrôlé de l'instance intégrée et un nouveau chargement du seeder. Ce redémarrage n'a pas été effectué, car le serveur PID 26840 est préexistant et l'autorisation de l'arrêter n'a pas été donnée.

Le retard/avance sur données live ne peut pas être démontré sur les courses du serveur actuellement actif. Le calcul pur de retard (+, 0, −) et l'indisponibilité en cas d'association manquante sont couverts par les tests clients existants.

