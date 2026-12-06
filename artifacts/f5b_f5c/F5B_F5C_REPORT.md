# F5B + F5C — Corrections ciblées et validation intégrée

**Date :** 4 décembre 2026 (WAT, UTC+01:00)  
**Projet :** `D:\Projects\CityMove`  
**Décision : PASS AVEC RÉSERVES**  
**Périmètre :** correction fonctionnelle de l’ETA Passenger, correction d’accessibilité de la table Administration, tests intégrés CORBA/TCP/JMS et non-régression. F5D n’est pas commencé.

## 1. Diagnostic initial et préservation

Les constats visuels et fonctionnels de [F5A](../f5a/F5A_VISUAL_AUDIT.md) et le contexte de reprise de [F4I](../f4i/F4I_REPORT.md) ont été examinés. Le rapport F5A confirmait l’ETA live erronée `0 min` de BUS-103 en attente à sa station d’origine et le texte de l’ordre des stations tronqué dans Administration.

Vérification Windows finale en session 10 :

| Composant | PID | Exécutable / rôle vérifié | État |
|---|---:|---|---|
| ActiveMQ 5.16.8 | 23980 | Java 8, `activemq.jar start` | Écoute `61616`, conservé |
| ORBD | 208 | JDK 8 `orbd.exe`, initial port 1050 | Écoute `1050`, conservé |
| Serveur CityMove | 20396 | Java 8, `CityMoveIntegratedServer localhost 1050 9090` via Maven | Écoute `127.0.0.1:9090`, conservé |
| Administration | 26876 | `AdminDashboard` via Maven | Actif |
| Simulator | 18492 | `SimulatorDashboard` via Maven | Actif |
| Control Center | 11204 | `ControlDashboard` via Maven | Actif |
| Passenger | 23320 | `PassengerDashboard` via Maven | Actif |

ActiveMQ, ORBD, serveur et interfaces sont restés actifs. Aucun processus n’a été arrêté ni redémarré. Les campagnes de tests ont utilisé des brokers et ports éphémères isolés; elles n’ont pas utilisé le broker partagé pour générer des événements.

Java utilisé pour les validations : `C:\Program Files\Java\jdk1.8.0_202`; Maven 3.9.16. L’environnement de shell pointait initialement vers JDK 17; les premiers tests ont échoué à la compilation car CORBA (`org.omg`) n’est pas fourni par ce JDK. Toutes les commandes de validation finales ont explicitement sélectionné Java 8. Une première exécution sandboxée a aussi été refusée au niveau des sockets loopback; les intégrations ont ensuite été relancées hors sandbox sur des ports locaux isolés. Aucun `mvn clean` n’a été utilisé.

Commande du Simulator existant, confirmée dans la ligne de commande du PID 18492 : `mvn -pl citymove-simulator org.codehaus.mojo:exec-maven-plugin:3.5.0:java -Dexec.mainClass=com.citymove.simulator.SimulatorDashboard -Dexec.cleanupDaemonThreads=false`. Session Windows 10; le numéro de terminal interactif d’origine n’est pas exposé par le contrôle de processus de cette reprise.

## 2. Modifications F5B

### Passenger — correction ETA BUS-103

Dans `PassengerServiceServant.getEstimatedArrivals`, un bus assigné à une course planifiée future n’est plus annoncé en ETA live lorsqu’il se trouve à l’origine et n’a pas encore de progression de course active. Le planning de la course reste accessible par `getScheduledArrivals`, avec `etaAvailable = false` avant le départ. Les ETA des bus en mouvement et l’ETA de zéro minute lorsqu’un bus a réellement atteint sa destination restent prises en charge.

Aucun composant, layout, thème, couleur, police, navigation, table, carte ou bouton de Passenger n’a été modifié.

`PassengerEtaTest` couvre désormais : bus en attente à l’origine, départ planifié futur, bus en mouvement et ETA calculable, ETA indisponible (panne, hors ligne ou vitesse nulle), et arrivée effective à destination. **8 tests ciblés réussis.**

### Administration — ordre des stations tronqué

Le texte complet de l’ordre des stations est désormais disponible comme infobulle de la cellule « Station order » lorsque le texte visible est tronqué par la largeur de la table. C’est la seule correction visuelle apportée. Aucun problème visuel confirmé n’a justifié de changement dans Control Center ou Simulator Dashboard.

### Fiabilité des tests intégrés

Les changements de test isolent les ressources partagées sans toucher aux services actifs : brokers de test sur ports libres et URL JNDI restaurée après test; ORBD de test avec port d’activation propre, car l’ORBD partagé occupe le port par défaut 1049. Le test intégré ne supprime la course `DEMO-L1-101` que si elle est effectivement publiée par le serveur isolé. Une assertion JMS a été rendue indépendante de l’ordre d’itération d’une `HashMap` : elle recherche l’alerte critique par sévérité au lieu de supposer qu’elle est au premier index.

## 3. F5C — résultat intégré

### CORBA

- ORBD réel joignable sur 1050; les services sont résolus dans les scénarios intégrés à JVM distinctes.
- `IntegratedServerProcessTest` valide les snapshots CORBA, la cohérence de la position et du timestamp observés via Control et Passenger, l’ETA après télémétrie, et les changements d’état.
- `PhaseAF3IntegratedScenarioTest` valide les courses planifiées, le repositionnement, le rejet d’une course invalide sans déplacement de bus et le dépôt partagé.
- Le probe CORBA live en lecture seule a obtenu les six bus aux trois échantillons consignés ci-dessous.

### TCP

- Serveur intégré PID 20396 toujours en écoute sur `127.0.0.1:9090`.
- Les tests vérifient l’envoi de télémétrie, les accusés de réception, le changement réel de coordonnées, la reconnexion, le silence et les scénarios à six bus. Les suites concernées passent.
- Le dashboard live (PID 18492) affiche `Simulation running`, `TCP connected`, `Telemetry: Transmitting` et `Server: localhost:9090`. L’écran observé indiquait 18 098 messages transmis.
- Les snapshots CORBA ci-après montrent que les `lastUpdated` serveur avancent pour chaque bus; le timestamp serveur est donc renouvelé par la télémétrie acceptée.
- **Interprétation socket :** aucune socket `ESTABLISHED` du PID 18492 vers 9090 n’a été capturée pendant l’échantillonnage Windows de 25 secondes. Ce résultat seul ne contredit pas le flux : `TcpTelemetryClient.send` ouvre un `Socket` pour chaque télémétrie et le ferme après réponse (try-with-resources). Le badge `TCP connected` représente l’état du dernier ACK, pas une socket longue durée. Le renouvellement CORBA des six timestamps et les tests d’ACK/réception constituent les preuves de données reçues; un socket instantané n’est pas une preuve d’acceptation.

### Trois instantanés live des six bus

Lectures CORBA read-only espacées de 20 secondes, du 4 décembre 2026 à 09:50:47.878 à 09:51:27.958 WAT. Les horodatages `lastUpdated` ont progressé d’environ 40 secondes pour les six bus et restent à moins d’environ 1 seconde de l’heure de l’échantillon. Les coordonnées n’ont pas changé pendant cette fenêtre.

| Bus | Position aux trois échantillons | `lastUpdated` final (epoch ms) | Conclusion pendant ces 40 s |
|---|---|---:|---|
| BUS-101 | `(120, 520)` | 1796374287132 | Heartbeats acceptés, stationnaire |
| BUS-102 | `(120, 520)` | 1796374287132 | Heartbeats acceptés, stationnaire |
| BUS-103 | `(150, 180)` | 1796374287134 | Heartbeats acceptés, stationnaire |
| BUS-104 | `(150, 180)` | 1796374287134 | Heartbeats acceptés, stationnaire |
| BUS-105 | `(220, 620)` | 1796374287132 | Heartbeats acceptés, stationnaire |
| BUS-106 | `(220, 620)` | 1796374287132 | Heartbeats acceptés, stationnaire |

Le journal visible du Simulator signalait BUS-102, BUS-104 et BUS-106 « Waiting for scheduled course ». Les courses `DEMO-L1-101/102`, `DEMO-L2-103/104` et `DEMO-L3-105/106` sont planifiées le 5 décembre à partir de 06:00 WAT (données générées par `DataSeeder` après l’heure de service du 4 décembre). Le retour des bus aux origines suivi de l’attente jusqu’au prochain départ explique leur immobilité actuelle; les instantanés antérieurs F5A à 09:07 avaient bien montré BUS-102/104/106 en mouvement. Sur l’intervalle F5B observé, aucun déplacement métier nouveau n’est démontré.

### JMS / JNDI

- `JmsIntegrationTest` valide la destination `CityMoveAlerts`, les abonnements Control/Passenger, les incidents en queue et les transitions panne, retard, perte de signal et reprise selon scénarios reproductibles.
- `IntegratedServerProcessTest` combine serveur distinct, ORBD, TCP, clients CORBA et ActiveMQ/JMS; les alertes/incident issus des transitions sont reçus par les consommateurs concernés.
- `PhaseCF3CoherenceIntegratedTest` a terminé avec `PHASE_C_COHERENCE alerts=7 incidents=7 status=PASS`.
- Les brokers utilisés pour ces vérifications sont temporaires, isolés et sur ports éphémères. Aucune alerte factice n’a été publiée dans ActiveMQ réel.

## 4. Horloges, ETA et affichages

À 09:48:41.562 WAT, Windows affichait `2026-12-04 09:48:41.562 +01:00`; Java 8 affichait `2026-12-04 09:48:42.131 WAT`, soit environ 0,57 seconde d’écart au moment des lectures. Aux échantillons CORBA, les `lastUpdated` epoch reconvertis étaient contemporains et avançaient avec l’horloge Windows/Java. Aucun décalage temporel applicatif durable n’a été observé.

La règle ETA BUS-103 est couverte par le test et le code source; toutefois le serveur intégré PID 20396 était déjà lancé avant le build final. Ses classes en mémoire n’ont pas été rechargées. Ainsi, le résultat de la correction ETA est prouvé dans le serveur isolé par tests, mais **l’écran Passenger du processus live ne peut pas encore être certifié comme affichant la correction**. De même, l’infobulle Administration ne sera active dans le processus PID 26876 qu’après rechargement de l’interface. Aucun redémarrage n’a été fait afin de préserver les services et les sessions en cours.

Le rapport F5A contient les captures de référence, dont l’ETA BUS-103 et les quatre interfaces. Elles sont référencées dans [F5A](../f5a/F5A_VISUAL_AUDIT.md) et les captures historiques F4I dans [F4I](../f4i/F4I_REPORT.md). Aucune nouvelle capture fichier avant/après n’a été produite : les fenêtres actives n’ont pas été redémarrées et les modifications visuelles ne doivent pas être évaluées sur une classe déjà chargée en mémoire. La capture live examinée pendant cette reprise montrait le dashboard Simulator en émission et les bus en attente; elle n’a pas été ajoutée comme fichier d’artefact.

## 5. Tests et build

Toutes les commandes finales ont sélectionné le JDK 8 Oracle et n’ont pas nettoyé les artefacts.

| Vérification | Résultat |
|---|---|
| `PassengerEtaTest` ciblé | 8/8 réussis |
| `BusFleetSimulatorIntegrationTest` + `IntegratedServerProcessTest` ciblés | 4/4 réussis |
| Reactor `mvn -pl citymove-simulator -am test` | BUILD SUCCESS; serveur 60/60, Simulator 33/33 |
| Reactor `mvn -pl citymove-clients -am test` | BUILD SUCCESS; clients 43/43 (serveur également 60/60) |
| Régression interface Swing | incluse aux suites; clients 4/4 smoke tests, Simulator 3/3 smoke tests |
| Intégrations Phase A / Phase C | chacune 1/1 réussie; Phase C : 7 alertes et 7 incidents cohérents |
| `mvn -DskipTests package` (7 modules, dont Launcher) | BUILD SUCCESS sous Java 8 |

Une exécution ciblée avant autorisation hors sandbox avait échoué avec `Permission denied` sur loopback et une fermeture native `EXCEPTION_INVALID_HANDLE` de JDK 8 au niveau Windows. Après relance hors sandbox, les scénarios ciblés et complets ci-dessus ont réussi. Une première suite complète a exposé l’assertion d’ordre `HashMap`; la recherche par sévérité corrige cette fragilité et le reactor complet a ensuite réussi.

## 6. Fichiers concernés

**Code applicatif :**

- `citymove-server/src/main/java/com/citymove/server/corba/PassengerServiceServant.java`
- `citymove-clients/src/main/java/com/citymove/clients/admin/AdminDashboardFrame.java`

**Tests et harness d’intégration :**

- `citymove-server/src/test/java/com/citymove/server/corba/PassengerEtaTest.java`
- `citymove-server/src/test/java/com/citymove/server/messaging/JmsIntegrationTest.java`
- `citymove-simulator/src/test/java/com/citymove/simulator/BusFleetSimulatorIntegrationTest.java`
- `citymove-simulator/src/test/java/com/citymove/simulator/IntegratedServerProcessTest.java`
- `citymove-simulator/src/test/java/com/citymove/simulator/PhaseAF3IntegratedScenarioTest.java`
- `citymove-simulator/src/test/java/com/citymove/simulator/PhaseCF3CoherenceIntegratedTest.java`
- `citymove-clients/src/test/java/com/citymove/clients/corba/CorbaProcessIntegrationTest.java`

Aucun POM, IDL, protocole, configuration ou donnée métier persistante n’a été modifié. Les données de simulation de test restent confinées aux dépôts/brokers temporaires.

## 7. Réserves et décision

- Le serveur et les dashboards live restent sur leurs classes déjà chargées; un redémarrage/rechargement contrôlé sera nécessaire pour voir la correction ETA et l’infobulle dans les interfaces actuelles. Les services partagés n’ont volontairement pas été interrompus.
- Le dashboard Simulator est actif et les heartbeats des six bus sont acceptés, mais aucun changement de coordonnées n’a eu lieu pendant l’observation live de 40 secondes; la flotte attend ses départs planifiés du 5 décembre. Le mouvement reste cependant couvert par les intégrations de simulation (incluant le test TCP à six bus et la phase de repositionnement).
- La surveillance Windows de 25 secondes n’a pas vu de session TCP persistante vers 9090; le client utilise des connexions par message, fermées après ACK. Les mises à jour des six timestamps démontrent des messages acceptés malgré cette absence attendue de session longue durée.
- Aucun delta esthétique Passenger n’est possible puisque son design n’a pas été touché. Le correctif visuel Admin nécessite une interface rechargée avant capture comparative.

**Décision finale : PASS AVEC RÉSERVES.** Les corrections ciblées compilent, les suites des modules concernés et les intégrations CORBA/TCP/JMS réussissent sous Java 8. Les réserves portent sur l’activation des nouveaux bytecodes dans les processus déjà actifs et l’absence de mouvement live à cet instant, non sur un échec des tests intégrés. Le rapport est prêt pour revue utilisateur. **Attendre l’approbation avant la Mission 2; ne pas commencer F5D.**
