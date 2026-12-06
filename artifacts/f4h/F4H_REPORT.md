# F4H — Validation live de CityMove

**Date du relevé :** 3 décembre 2026, environ 22:50 (Africa/Lagos)  
**Projet :** `D:\Projects\CityMove`  
**Statut : PASS AVEC RÉSERVES**

## A. Environnement et processus

Oracle JDK 8 a été sélectionné explicitement (`C:\Program Files\Java\jdk1.8.0_202`, 1.8.0_202). Maven 3.9.16 a été utilisé depuis `D:\Apache\Maven\apache-maven-3.9.16`. Aucun `mvn clean` n’a été exécuté.

| Composant | PID observé | État / preuve |
|---|---:|---|
| ActiveMQ 5.16.8 | 23836 | Actif, écoute sur 61616 et 8161 |
| ORBD | 14044 | Actif, écoute sur 1049 et 1050 |
| CityMoveIntegratedServer | 3672 | Actif, écoute TCP sur 9090 |
| Administration | 26784 | Processus présent |
| Control Center | 21712 | Processus présent |
| Passenger | 15580, 24424 | Deux processus Passenger présents avant les vérifications ; aucun nouveau n’a été lancé |
| Simulator | 9860 | Processus présent ; aucune connexion TCP à 9090 observée |

Aucun de ces processus n’a été démarré, arrêté ou redémarré par cette validation. Les fenêtres Java CityMove apparaissaient minimisées dans l’outil de capture. Aucun doublon d’application n’a été lancé.

## B. Build et sources F4G

Commande exécutée avec `JAVA_HOME` Oracle JDK 8 :

```powershell
mvn -pl citymove-server,citymove-clients,citymove-simulator -am -DskipTests package
```

Résultat : **BUILD SUCCESS**, six modules du reactor compilés/packagés. Les sources F4G vérifiées comprennent la conservation de la station cible pendant l’attente et l’émission `SCHEDULED_TRIP` lorsque le trajet commercial est actif dans `SimulatedBus.telemetry()`, ainsi que le garde de continuité de parcours dans `PassengerScheduledTripDisplay`. La définition CORBA des courses reflète L2 avec cinq stations ; le probe live a également retrouvé cinq arrêts sur chacune des deux courses L2.

## C. Tests automatisés ciblés

Toutes les commandes ont utilisé Oracle JDK 8 et Maven 3.9.16. Aucun test JMS embarqué ni test d’intégration démarrant un ORBD/serveur concurrent n’a été lancé.

| Module | Tests sélectionnés | Résultat |
|---|---|---|
| Server | `NetworkRepositoryTest`, `DemonstrationScheduleTest`, `PassengerScheduledArrivalsTest`, `PassengerEtaTest`, `CorbaServantsTest`, `CorbaGenerationTest`, `TcpTelemetryServerTest`, `NetworkEventServiceTest` | **47 exécutés, 47 réussis, 0 échec/erreur/ignoré** |
| Simulator | `SimulatedBusGpsTest`, `BusFleetSimulatorRejectionTest`, `BusFleetSimulatorPauseTest`, `BusFleetSimulatorMetricsTest`, `SixBusSimulatorTcpIntegrationTest` | **23 exécutés, 23 réussis, 0 échec/erreur/ignoré** |
| Clients | Tests de rendu planifié/ETA/retard, compatibilité Passenger, démarrage hors ligne, Control frame et carte réseau | **33 exécutés, 33 réussis, 0 échec/erreur/ignoré** |

Total ciblé : **103 tests, 103 réussis, 0 échec, 0 erreur, 0 ignoré**. Ces résultats couvrent des tests unitaires et des serveurs TCP de test locaux ; ils ne prouvent pas le déplacement de la flotte sur le serveur CityMove déjà actif.

Commandes des campagnes ciblées :

```powershell
mvn -pl citymove-server '-Dtest=NetworkRepositoryTest,DemonstrationScheduleTest,PassengerScheduledArrivalsTest,PassengerEtaTest,CorbaServantsTest,CorbaGenerationTest,TcpTelemetryServerTest,NetworkEventServiceTest' test
mvn -pl citymove-simulator '-Dtest=SimulatedBusGpsTest,BusFleetSimulatorRejectionTest,BusFleetSimulatorPauseTest,BusFleetSimulatorMetricsTest,SixBusSimulatorTcpIntegrationTest' test
mvn -pl citymove-clients '-Dtest=PassengerScheduledTripDisplayTest,PassengerScheduledArrivalDisplayTest,PassengerArrivalDisplayTest,PassengerScheduleCompatibilityTest,PassengerOfflineStartupTest,DelayCalculatorTest,ControlDashboardFrameTest,NetworkMapPanelTest' test
```

### Tests non lancés pour préserver les services

- `CorbaProcessIntegrationTest` lance un ORBD et des serveurs séparés. Bien que son port de naming soit choisi dynamiquement, ORBD utilise aussi le port interne 1049, occupé par le processus préexistant PID 14044. Lancer ce test créerait une collision connue.
- `JmsIntegrationTest` démarre un broker embarqué sur `tcp://localhost:61616`, déjà occupé par ActiveMQ PID 23836.
- `PhaseAF3IntegratedScenarioTest` et les tests intégrés qui créent leurs propres processus ORBD/serveur n’ont pas été exécutés contre les processus opérationnels existants.

## D. Probe CORBA en lecture seule

Un probe Nashorn (`jrunscript` JDK 8), sans opération de mutation, a résolu `CityMoveAdminService`, `CityMoveControlService` et `CityMovePassengerService`.

Résultats :

- Administration : **6 bus, 3 lignes, 12 stations, 6 courses planifiées**.
- Control : **6 bus** dans la flotte.
- L1 : `ST-1, ST-2, ST-8, ST-3, ST-4`.
- L2 : `ST-5, ST-10, ST-2, ST-6, ST-7`.
- L3 : `ST-9, ST-2, ST-11, ST-12`.
- Courses : `DEMO-L1-101`, `DEMO-L2-103`, `DEMO-L3-105`, `DEMO-L1-102`, `DEMO-L2-104`, `DEMO-L3-106`; leurs affectations bus/ligne sont cohérentes. Les deux courses L2 contiennent chacune les cinq stations dans l’ordre ci-dessus.
- Arrivées planifiées : les horaires retournés par Passenger correspondent aux courses et stations interrogées.

L’état CORBA des six bus vaut `3`, correspondant à `HORS_LIGNE` selon l’ordre de l’enum IDL. Leurs derniers timestamps observés datent de 21:36 ou 21:44 ; au relevé de 22:50, ils étaient âgés d’environ 66 à 74 minutes. Les positions n’évoluaient donc pas.

Les six courses commencent le 4 décembre à 06:00 ou 06:15 (heure locale, selon la course). Passenger renvoie zéro ETA pour les stations interrogées et `etaAvailable=false` pour toutes les arrivées planifiées observées. Aucun retard/avance n’est calculable de manière fiable : les bus sont hors ligne et les courses ne sont pas actives. Aucun chiffre ETA ou retard n’a été inventé.

## E. TCP, Simulator et progression

- Le serveur réel écoute sur `127.0.0.1:9090` (PID 3672).
- Aucun socket établi entre le Simulator PID 9860 et le port 9090 n’a été observé, y compris lors du contrôle effectué après la réponse indiquant le démarrage de la simulation.
- Les timestamps des six bus et leurs positions n’ont pas changé ; aucun ACK TCP réel de Simulator n’a donc pu être constaté.
- Les tests Simulator ciblés (23/23) valident la progression et l’acceptation dans leurs environnements de test, pas la session live actuelle.

| Bus | Ligne | Messages live envoyés | Acceptés | Rejetés | Position live évoluée |
|---|---|---:|---:|---:|---|
| BUS-101 | L1 | non observé | non observé | non observé | Non |
| BUS-102 | L1 | non observé | non observé | non observé | Non |
| BUS-103 | L2 | non observé | non observé | non observé | Non |
| BUS-104 | L2 | non observé | non observé | non observé | Non |
| BUS-105 | L3 | non observé | non observé | non observé | Non |
| BUS-106 | L3 | non observé | non observé | non observé | Non |

Les positions, vitesses, états et horodatages du tableau de bord restent ceux du repository en mémoire existant ; aucune télémétrie n’a été injectée manuellement.

## F. JMS et événements

ActiveMQ écoute sur 61616 ; le processus serveur et Control Center ont des connexions TCP établies au broker. La lecture CORBA de Control renvoie 12 alertes et 12 incidents, dont des alertes historiques `SIGNAL_PERDU` et `REPRISE_SERVICE`.

Cela prouve l’accessibilité réseau au broker et la présence d’événements conservés dans l’état serveur, mais **pas** la publication/réception d’un nouvel événement métier pendant F4H : aucune télémétrie fraîche du Simulator n’a été observée. `JmsIntegrationTest` a été omis en raison du conflit 61616. La livraison JMS réelle reste donc **non validée** dans cette campagne.

## G. Interfaces et captures

Les inventaires CUA ont détecté les fenêtres Administration, Control Center, deux fenêtres Passenger et Simulator. Les appels de capture ont signalé que les fenêtres étaient minimisées et exigeaient une activation/restauration préalable. L’API d’automatisation disponible dans cette session ne permettait pas de restaurer ces fenêtres ; elles n’ont pas été manipulées à l’aveugle. Aucune capture réelle F4H n’a donc été créée ou inspectée.

Captures F4H : **aucune**. Les anciennes captures des dossiers F4D/F4F ne sont pas présentées comme des preuves récentes.

## H. Anomalies et limites

1. Le Simulator existe comme processus, mais la simulation ne transmet pas actuellement : aucun TCP établi et aucune mise à jour du repository depuis les timestamps observés.
2. Tous les bus sont `HORS_LIGNE`; ETA et retards restent indisponibles, à juste titre.
3. Les horaires planifiés débutent le lendemain à 06:00/06:15 ; aucun départ commercial ou progression planifiée n’a été observé.
4. Les connexions JMS sont ouvertes, mais aucun nouvel événement métier n’a pu être corrélé à une télémétrie F4H.
5. La validation visuelle des quatre interfaces et les captures réelles sont bloquées par les fenêtres minimisées.
6. Les tests d’intégration ORBD et JMS sont non exécutés pour ne pas entrer en collision avec les ports des services préexistants.

## Conclusion

**F4H : PASS AVEC RÉSERVES.** Le build Java 8, les 103 tests ciblés et les lectures CORBA réelles sont réussis. La validation opérationnelle demandée n’est pas complète : ni mouvement réel des six bus, ni ETA/retard live, ni événement JMS métier frais, ni preuve visuelle récente ne sont établis. F4H ne satisfait donc pas les critères nécessaires à un statut PASS.
