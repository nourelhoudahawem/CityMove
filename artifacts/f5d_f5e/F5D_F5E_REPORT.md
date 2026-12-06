# F5D + F5E — CityMove Launcher et validation du cycle de vie

**Date de vérification :** 4 décembre 2026 (WAT, UTC+01:00)  
**Projet :** `D:\Projects\CityMove`  
**Décision :** **PASS AVEC RÉSERVES**

## 1. Résumé exécutif

Le Launcher Swing est compilé et exécutable sous Java 8. L’interface a été ouverte deux fois en desktop Windows réel. Elle détecte ActiveMQ, ORBD et les quatre dashboards préexistants comme processus externes, et interdit leurs actions d’arrêt/doublon. Le serveur intégré écoute sur 9090, mais son contrôle fonctionnel par `AdminService.listAllBuses()` échoue depuis le Launcher; l’état est donc explicitement affiché `ERROR / EXTERNAL / NON GÉRÉ`.

Les tests isolés du Launcher passent (8/8 après le dernier correctif). La suite complète des modules a également terminé avec `BUILD SUCCESS` sous Java 8 (168 tests, 0 échec, 0 erreur, 9 ignorés). Une fermeture réelle de la fenêtre du Launcher a été suivie d’une vérification Windows : le Launcher a disparu et les ports/services partagés sont restés actifs.

Le cycle complet « Start All puis Stop Managed Services » n’a pas été exécuté sur l’environnement partagé. Aucun composant externe n’a été redémarré ou arrêté. La réserve CORBA et l’absence d’un essai de cycle complet empêchent le statut PASS.

## 2. Périmètre et préservation

- Java 8 : `C:\Program Files\Java\jdk1.8.0_202`.
- Maven 3.9.16 : `D:\Apache\Maven\apache-maven-3.9.16`.
- Architecture conservée : Java 8, CORBA, TCP JSON, JMS/ActiveMQ, JNDI et Swing.
- Aucun `mvn clean`, aucune modification des POM, IDL, protocoles, horaires, positions métier ou données persistées.
- ActiveMQ, ORBD, le serveur et les dashboards n’ont pas été arrêtés.
- Aucun message JMS métier n’a été publié.
- Le design Passenger et ses sources n’ont pas été modifiés.

## 3. Audit des entrées et services

| Composant | Entrée / commande identifiée | Dépendances et ports |
| --- | --- | --- |
| ActiveMQ | `D:\Apache\ActiveMQ\apache-activemq-5.16.8\bin\activemq.jar start` (commande Java ; arrêt géré prévu par `stop --pid`) | JMS/JNDI, 61616 |
| ORBD | `orbd.exe -ORBInitialHost localhost -ORBInitialPort 1050` | NameService CORBA, 1050 |
| Integrated Server | `com.citymove.server.CityMoveIntegratedServer localhost 1050 9090` | CORBA + TCP, 1050/9090; ActiveMQ requis |
| Simulator | `com.citymove.simulator.SimulatorDashboard` | CORBA + TCP 9090 |
| Administration | `com.citymove.clients.admin.AdminDashboard` | CORBA 1050 |
| Control Center | `com.citymove.clients.control.ControlDashboard` | CORBA + JMS |
| Passenger | `com.citymove.clients.passenger.PassengerDashboard` | CORBA + JMS |

La commande de lancement du Launcher est indépendante des processus de service :

```powershell
& 'C:\Program Files\Java\jdk1.8.0_202\bin\javaw.exe' -jar 'D:\Projects\CityMove\citymove-launcher\target\citymove-launcher-1.0.0-SNAPSHOT.jar'
```

Le Launcher trouve les classes compilées des modules, construit son classpath, et écrit les sorties des processus qu’il lance dans `artifacts\f5d_f5e\logs`. Les commandes Services suivent l’ordre ActiveMQ → ORBD → serveur → Simulator → Administration → Control Center → Passenger; l’arrêt géré suit l’ordre inverse.

## 4. Modifications apportées

- `citymove-launcher/src/main/java/com/citymove/launcher/CityMoveLauncher.java` : fenêtre Swing, état global, sept lignes de composants, commandes Start/Stop par composant, Start All, Stop Managed Services, Refresh Status, Open Logs et Exit.
- `citymove-launcher/src/main/java/com/citymove/launcher/ProcessSupervisor.java` : orchestration, disponibilité JMS/CORBA/TCP, ordre de dépendances, capture asynchrone stdout/stderr, lancement et arrêt réservé aux processus vérifiés comme appartenant au Launcher.
- `citymove-launcher/src/main/java/com/citymove/launcher/WindowsProcessInspector.java` : inventaire Windows en lecture seule des PID, commandes, exécutables, dates de création et PID des sockets d’écoute. Son délai d’attente CIM a été porté de 5 à 30 secondes après que les contrôles ont démontré que les interrogations Windows pouvaient dépasser cinq secondes.
- `citymove-launcher/src/test/java/com/citymove/launcher/ProcessSupervisorTest.java` : ajout de vérifications de l’identification d’un dashboard externe, du refus de doublon/d’arrêt et de l’ordre de démarrage/arrêt.

Une anomalie de statut a été démontrée en situation réelle : un dashboard externe présent était affiché `ERROR`, car aucun état interne n’est exposé au Launcher. Le code affiche désormais ces applications `RUNNING · EXTERNAL / NON GÉRÉ` à partir de leur commande/PID et précise que leur état de connexion interne demeure inconnu.

## 5. État Windows et preuves de processus

Inventaire CIM et sockets en lecture seule à la fin de la vérification :

| Service | PID | Processus / parent | Port | Résultat |
| --- | ---: | --- | ---: | --- |
| ActiveMQ | 23980 | `java.exe`, parent 27064 | 61616 | LISTEN; broker et destination `CityMoveAlerts` joignables en JMS/JNDI depuis l’interface |
| ORBD | 208 | `orbd.exe`, parent 21944 | 1050 | LISTEN; NameService résolu |
| Integrated Server | 20396 | `java.exe` Maven, parent 15132 | 9090 | LISTEN sur 127.0.0.1; contrôle AdminService en échec |
| Administration | 26876 | `java.exe` Maven, parent 13648 | — | Processus préexistant; fenêtre `CityMove | Overview` observée |
| Simulator | 18492 | `java.exe` Maven, parent 21668 | — | Processus préexistant; fenêtre `CityMove | Bus Simulator` observée |
| Control Center | 11204 | `java.exe` Maven, parent 14600 | — | Processus préexistant; fenêtre `CityMove | Control Center` observée |
| Passenger | 23320 | `java.exe` Maven, parent 21228 | — | Processus préexistant; fenêtre `CityMove | Passenger` observée |
| Launcher (1er affichage) | 436 | `javaw.exe -jar …citymove-launcher…jar` | — | Fenêtre observée, puis fermeture; PID absent au contrôle ultérieur |
| Launcher (capture finale) | 3756 | `javaw.exe -jar …citymove-launcher…jar` | — | Fenêtre observée, puis fermeture; PID absent au contrôle final |

Les trois sockets d’écoute sont restés attribués aux mêmes PID après la fermeture du Launcher : `61616 → 23980`, `1050 → 208`, `9090 → 20396`. Les quatre fenêtres dashboards étaient toujours ouvertes après cette fermeture. Aucun `taskkill`, `Stop-Process`, bouton Stop ou commande d’arrêt de service n’a été utilisé.

## 6. Résultats fonctionnels en direct

- **ActiveMQ** : `RUNNING · EXTERNAL / NON GÉRÉ`; connexion JNDI/JMS confirmée et destination `CityMoveAlerts` résolue. PID 23980, port 61616.
- **ORBD** : `RUNNING · EXTERNAL / NON GÉRÉ`; `NameService` résolu. PID 208, port 1050.
- **Integrated Server** : port 9090 toujours à l’écoute, PID 20396 détecté comme externe. La sonde CORBA du Launcher n’a pas confirmé `AdminService.listAllBuses()`; la carte affiche `ERROR` et le bouton Stop est désactivé. Les journaux CORBA des vérifications ont montré des tentatives vers l’adresse annoncée `10.26.15.19` (ports 1049/1050) avec timeout/refus. Cette observation rend plausible une adresse IOR non joignable depuis le client, mais le profil/IOR exact n’a pas été diagnostiqué plus avant et aucun redémarrage correctif n’a été tenté.
- **Simulator et dashboards** : processus externes et fenêtres visibles; états affichés `RUNNING · EXTERNAL / NON GÉRÉ`, boutons Start/Stop désactivés. Le Launcher ne peut pas sonder l’état interne d’une fenêtre démarrée indépendamment. Le mouvement GPS, les ACK TCP et la télémétrie live des six bus n’ont pas été vérifiés pendant une nouvelle période d’observation.
- **Start All** : pas actionné sur les services réels. Le démarrage réel de composants manquants et la vérification de leurs connexions ne sont donc pas revendiqués.
- **Stop Managed Services** : pas actionné sur les services réels. La politique de propriété et les arrêts de processus fixture ont été validés en tests isolés; aucun cycle réel de démarrage/arrêt géré n’a été réalisé.
- **Exit / fermeture** : fermeture réelle de la fenêtre; le PID du Launcher a disparu et les trois ports partagés ainsi que les dashboards sont restés actifs.

## 7. Capture de l’interface

Deux observations CUA du desktop Windows ont confirmé l’interface Swing du Launcher. La capture finale, observée autour de 10:45 WAT, montrait les cartes ActiveMQ, ORBD, Integrated Server et Simulator; les dashboards étaient `RUNNING · EXTERNAL / NON GÉRÉ`, tandis que le serveur restait `ERROR · EXTERNAL / NON GÉRÉ`. Cette image est affichée dans le fil de mission. L’interface CUA disponible n’a pas fourni d’export d’image vers un fichier local; aucune fausse capture ni capture historique n’est présentée comme nouvelle. La persistance d’un fichier PNG/JPG de cette nouvelle capture reste à faire.

Comparaison : les rapports F4I et F5A contiennent des captures historiques des applications, mais pas du Launcher. Cette mission n’a apporté aucun changement visuel à Passenger.

## 8. Tests et compilation

Version utilisée : Java 8 `1.8.0_202`, Maven 3.9.16. Aucun `clean`.

1. `mvn -pl citymove-launcher -am -Dtest=ProcessSupervisorTest,LauncherSmokeTest -Dsurefire.failIfNoSpecifiedTests=false test` — après le correctif final : **BUILD SUCCESS**, 8 tests Launcher, 0 échec/erreur.
2. `mvn -pl citymove-launcher -am package -DskipTests` — **BUILD SUCCESS**, JAR ombré créé et exécutable.
3. `mvn -pl citymove-launcher -am -DforkCount=0 test` — **BUILD SUCCESS** pour le réacteur complet avant le dernier ajustement de classification externe : 168 tests, 0 échec, 0 erreur, 9 ignorés. Les suites longues F3-A et Phase-C se sont terminées avec leurs assertions PASS.
4. Le lancement Maven forké initial a interrompu Surefire après `JmsIntegrationTest` (broker de test arrêté normalement, canal du fork fermé sans handshake). La relance non forkée a terminé correctement. Le build/package final a ensuite réussi, et les tests Launcher ont été rejoués après la dernière modification.

La validation graphique ciblée a été faite à part : fenêtre Swing réellement créée puis fermée; test smoke forké du Launcher réussi lorsqu’un desktop était accessible. Les tests graphiques conditionnels du passage non forké étaient ignorés dans l’environnement de test.

## 9. Gestion sûre des processus

- Chaque enfant lancé par le Launcher reçoit un token unique et conserve `Process`, PID, commande, exécutable et heure de création.
- Avant une terminaison, l’inspecteur compare l’identité Windows en cours avec celle enregistrée; si la correspondance est absente ou incertaine, l’arrêt est refusé.
- Un port occupé ou un processus externe empêche un démarrage en double.
- Le test de processus fixture couvre un arrêt gracieux et le fallback `destroy()`; il confirme l’arrêt de l’enfant appartenant au test. Les services externes n’ont pas été utilisés comme fixtures.
- Les logs gérés sont placés dans `artifacts\f5d_f5e\logs`.

## 10. Rechargement F5B/F5C

Aucun processus Administration ou Passenger externe n’a été fermé ou remplacé. Par conséquent, la vérification en direct des corrections F5B n’est pas revendiquée : l’ETA live BUS-103, le planning futur et l’infobulle Administration restent à valider après autorisation d’un rechargement contrôlé. Le test unitaire Passenger existant de calcul/d’affichage ETA fait partie des suites qui passent; il ne remplace pas cette validation live.

Scénario préparé pour une prochaine fenêtre autorisée : relever de nouveau les PID; fermer/recharger uniquement les dashboards concernés; démarrer Administration et Passenger compilés contre le code actuel; vérifier planning et ETA BUS-103 à sa station d’origine; vérifier aussi l’ETA zéro à l’arrivée réelle et l’infobulle d’ordre des stations; enregistrer les captures comparatives. Le redémarrage du serveur n’est pas prévu sans nécessité établie, car cela couperait les sessions CORBA/TCP en cours.

## 11. Réserves et décision

1. **CORBA serveur non confirmé** : l’IOR/`AdminService` reste inaccessible depuis la sonde du Launcher alors que TCP 9090 et ORBD 1050 écoutent. Diagnostic plus précis ou rechargement demanderait une fenêtre coordonnée; aucun service externe n’a été touché.
2. **Cycle de vie réel incomplet** : lancement/arrêt orchestré uniquement éprouvé par tests isolés, pas sur l’environnement partagé en cours d’utilisation.
3. **Télémetrie live non rééchantillonnée** : aucune preuve nouvelle de coordonnées/ACK des six bus durant cette mission.
4. **Capture non persistée localement** : capture visible dans le fil CUA; l’export comme fichier image n’a pas été possible avec l’interface autorisée.
5. **Rechargement des corrections F5B non effectué** : validation live ETA/Admin en attente d’une autorisation de redémarrage des dashboards externes.

**Décision : PASS AVEC RÉSERVES.** Le Launcher, la compilation, les garde-fous de processus et l’interface sont validés. Les réserves CORBA, cycle live, télémétrie et captures persistées restent documentées. La Mission 3/F5F n’a pas été commencée.
