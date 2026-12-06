# Audit final du README CityMove — amélioration professionnelle

**Date :** 5 décembre 2026  
**Verdict : README FINAL AVEC RÉSERVES**

## 1. Améliorations réalisées

- Réécriture professionnelle en français : titre, introduction, objectifs, sommaire, cinq interfaces, diagramme Mermaid, technologies, structure réelle du dépôt, prérequis, configuration, démarrage, parcours de démonstration, tableau de validation, résultats de tests, limites et conclusion.
- Ajout d’un tableau distinguant explicitement « implémenté », « testé en isolation », « observé en fonctionnement », « intégration avec réserves » et « non validé ».
- Vérification des noms de modules/classes `main`, arguments serveur, plugins Maven, nom du JAR Launcher et chemins d’exécution.
- Correction architecturale : Control Center consomme les alertes Topic JMS, mais ses enregistrements d’incident passent par CORBA. La Queue `citymove.incidents` est consommée par le client console `IncidentQueueConsumer`, pas directement par Control Center.
- Précision de l’ACK : le protocole TCP répond ACK ou ERROR après traitement d’une trame; un ACK isolé n’atteste ni un trajet complet, ni les six bus.
- Conservation des limites exactes déjà documentées, avec délai de timeout, capacité d’outbox, intervalles de retry et risques de perte/redélivrance.

Aucun code Java, POM, IDL, protocole, configuration d’exécution ou donnée métier n’a été modifié. Aucun service/processus n’a été arrêté/redémarré. Aucun build/test Maven, commit ou push n’a été exécuté.

## 2. Sources examinées

README antérieur; POM parent et POM des six modules; classes d’entrée des interfaces/serveur; `CityMoveIntegratedServer`, `AppConfig`, `jndi.properties`, `ProcessSupervisor`, producteurs/consommateurs JMS, `ControlDashboardFrame`; rapport F5W, rapport Launcher F5D/F5E et rapports F6 build/tests, GPS, Launcher, JMS, ETA/JAR et final; images dans `artifacts/f4f`, `artifacts/f5a`, `artifacts/phase2b-visual`.

### Communications confirmées dans le code

- CORBA publie `AdminService`, `ControlService`, `PassengerService` dans ORBD; clients résolvent les noms et appellent les services distants. Control Center consulte les incidents par CORBA.
- Le serveur TCP lit les trames JSON `TELEMETRY`/`HEARTBEAT`, met à jour le dépôt selon les validations et renvoie ACK ou ERROR.
- Le Topic `citymove.alerts` est publié par le serveur et consommé dans Control Center et Passenger.
- La Queue `citymove.incidents` reçoit les messages publiés par le serveur; un consommateur console séparé les affiche.
- JNDI ActiveMQ résout la ConnectionFactory et les destinations à partir de `citymove-common/src/main/resources/jndi.properties`; aucun serveur de nommage JNDI distinct n’est revendiqué.
- Le Launcher supervise sept composants : ActiveMQ, ORBD, serveur intégré, Simulator, Administration, Control Center et Passenger.

### Commandes vérifiées statiquement

- Parent Maven : Java source/target 1.8, six modules, Exec Plugin 3.5.0.
- Classes d’entrée : `CityMoveIntegratedServer`, `SimulatorDashboard`, `AdminDashboard`, `ControlDashboard`, `PassengerDashboard`, `CityMoveLauncher`, `IncidentQueueConsumer`.
- Arguments serveur : hôte ORBD, port ORBD, port TCP, adresse bind TCP facultative; valeurs par défaut localhost, 1050, 9090, 127.0.0.1.
- Le POM Launcher configure manifeste/Shade pour `com.citymove.launcher.CityMoveLauncher`; `citymove-launcher-1.0.0-SNAPSHOT-shaded.jar` est présent dans target et listé au rapport F5W.
- Chemins codés : `C:\Program Files\Java\jdk1.8.0_202` et `D:\Apache\ActiveMQ\apache-activemq-5.16.8`; propriété `citymove.project.dir` facultative.
- Les commandes `exec:java` supposent les dépendances intermodules installées par `mvn install`. Commandes non exécutées dans cette mise à jour.

## 3. Captures historiques conservées

Cinq JPEG préalablement référencés ont été restaurés, sans réencodage, à partir des originaux présents dans les archives :

| Fichier conservé | Source identique | Date d’archive |
|---|---|---|
| `docs/screenshots/admin-dashboard.jpg` | `artifacts/f5a/admin_f5a.jpg` | 4 décembre 2026 |
| `docs/screenshots/control-center.jpg` | `artifacts/f5a/control_f5a.jpg` | 4 décembre 2026 |
| `docs/screenshots/bus-simulator.jpg` | `artifacts/f5a/simulator_final_f5a.jpg` | 4 décembre 2026 |
| `docs/screenshots/passenger-dashboard.jpg` | `artifacts/f5a/passenger_home_f5a.jpg` | 4 décembre 2026 |
| `docs/screenshots/passenger-arrivals-eta.jpg` | `artifacts/f4f/passenger-arrivals-and-eta.jpg` | 3 décembre 2026 |

## 4. Captures ajoutées et indisponibles

Les fenêtres Launcher, Administration, Control Center, Simulator et Passenger ont été trouvées minimisées. `get_window_state` a renvoyé `window is minimized`; aucune fenêtre n’a été restaurée/activée. **Captures live produites pendant cette mission : 0.**

Sept nouveaux fichiers PNG dans `docs/screenshots/` sont des conversions d’archives JPEG authentiques, sans recadrage ni retouche du contenu; ils ne constituent pas de nouvelles prises de vue :

| Fichier | Archive source | Date d’archive | Ce que l’image permet d’affirmer |
|---|---|---|---|
| `02-admin-dashboard.png` | `artifacts/f5a/admin_f5a.jpg` | 4 déc. | Aperçu Admin historique (6 bus, 3 lignes, 12 stations dans cette session). |
| `03-control-center.png` | `artifacts/f5a/control_f5a_initial.jpg` | 4 déc. | Carte et six bus affichés actifs dans la session archivée. |
| `04-bus-simulator.png` | `artifacts/f5a/simulator_final_f5a.jpg` | 4 déc. | Dashboard simulateur historique; pas de preuve ACK individuelle pour six bus. |
| `05-passenger-dashboard.png` | `artifacts/f5a/passenger_home_f5a.jpg` | 4 déc. | Vue Passenger de cette session seulement. |
| `06-passenger-eta.png` | `artifacts/f4f/passenger-arrivals-and-eta.jpg` | 3 déc. | ETA indisponible / courses hors service dans le contexte de l’image. |
| `07-tcp-telemetry-logs.png` | `artifacts/f5a/simulator_event_log_f5a.jpg` | 4 déc. | Journal Simulator avec ACK serveur visible pour BUS-101; aucun ACK illustré pour les cinq autres. |
| `08-jms-alerts.png` | `artifacts/f5a/control_f5a.jpg` | 4 déc. | Alertes historiques visibles côté Control Center, sans trace indépendante du broker ou de la Queue. |

**`01-citymove-launcher.png` manquant.** La fenêtre Launcher était minimisée. L’obtenir dans cette mission aurait exigé une restauration interdite. À la prochaine démonstration, afficher la fenêtre existante sans lancer une autre instance, rafraîchir les états puis capturer l’intégralité de la fenêtre avec sa date, en gardant visibles erreurs et mentions « externe/non géré ».

**ACK six bus manquants.** Le fichier 07 ne montre qu’un événement BUS-101. Une future preuve doit conserver pour chaque bus/course trame, horodatage, ACK/ERROR et état serveur. Ne pas injecter de télémétrie artificielle.

**Capture Queue manquante.** Pour documenter la réception Queue, lancer dans une démonstration autorisée le consommateur console `IncidentQueueConsumer` et montrer un message réel reçu. Le screenshot 08 montre la zone des alertes Topic; il ne prouve pas la réception des messages `citymove.incidents`.

## 5. Résultats de validation préservés

- F6 a exécuté 0 test et 0 build/package.
- Rapports F6 existants : common 19 réussis; UI 9 réussis; clients 42 tests ciblés passés avec un échec CORBA loopback; `LauncherSmokeTest` 1/1 et `ProcessSupervisorTest` 10/13; Simulator GPS 12/12, planification 9/9, serveur intégré 2/2, un test smoke ignoré et cinq échecs dans une ancienne intégration TCP six bus.
- Server : rapports datés différents; run avec 20 tests passés avant crash natif d’un fork JMS; `TcpTelemetryServerTest` 7/7 et `NetworkRepositoryTest` 22/22 dans des rapports antérieurs. Le run global reste non certifiable.
- F5W rapporte `mvn package -DskipTests` réussi sur 7/7 entrées reactor; cette commande ne relançait pas les tests et ne valide pas le workspace F6.
- F5W avait deux ACK individuels observés (BUS-101 et BUS-104) dans la session concernée. Cela ne valide pas les six bus; l’archive de log utilisée dans README ne montre que BUS-101.
- À 21:35:21 le 5 décembre, le serveur a marqué BUS-101 à BUS-106 hors ligne pour télémétrie obsolète; la cause n’est pas démontrée. Départs du 6 décembre, ETA post-départ, broker actuel et JAR actif de chaque processus restent non vérifiés.
- Les rapports historiques demeurent explicitement distincts d’un résultat de cette mise à jour.

- Rapport F5D/F5E antérieur : BUILD SUCCESS, 168 tests passés, 0 échec/erreur, 9 ignorés. Ce résultat précède les rapports F6 ultérieurs et ne doit pas être agrégé avec eux.

## 6. Contrôle des livrables et verdict

Le README référence les images numérotées 02 à 08; aucune image fictive n’est créée pour le Launcher manquant. Les cinq JPEG d’origine sont présents sous leurs noms précédents. Les rapports F5/F6 sont liés au moyen de chemins relatifs; les cibles seront vérifiées après l’écriture.

**README FINAL AVEC RÉSERVES.** Le contenu est cohérent avec le code et les rapports consultés. Les captures d’interface sont authentiques, historiques et contextualisées; la capture actuelle du Launcher et les preuves runtime fraîches n’étaient pas accessibles sans restaurer les fenêtres. Le build final, la consommation live de Queue, les ACK individuels des six bus et les six trajets commerciaux restent non validés. Le README ne revendique donc pas une validation opérationnelle complète.


