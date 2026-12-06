# Audit pré-redémarrage — Mission 2 quater

Date de relevé : 4 décembre 2026, 12:02–12:03 WAT (UTC+01:00)
Projet : `D:\Projects\CityMove`
Portée : contrôles read-only avant toute interruption. ActiveMQ exclu de tout redémarrage.

## Processus confirmés par CIM

| Rôle | PID | Parent | Exécutable / commande identifiante | Créé (WAT) | État |
|---|---:|---:|---|---|---|
| ActiveMQ | 23980 | 27064 (cmd) | JDK 8 `java.exe`, `activemq.jar start`, ActiveMQ 5.16.8 | 08:47:37 | Gardé actif |
| ORBD | 208 | 21944 (PowerShell) | JDK 8 `orbd.exe -ORBInitialHost localhost -ORBInitialPort 1050` | 08:48:22 | En écoute 1049/1050; IOR annonce l’ancienne IP |
| Serveur intégré | 20396 | 15132 (cmd Maven) | JDK 8/Maven `CityMoveIntegratedServer localhost 1050 9090` | 08:49:52 | En écoute 9090/60042; IOR annonce l’ancienne IP |
| Administration | 26876 | 13648 (cmd Maven) | `AdminDashboard` | 08:55:10 | Swing actif |
| Simulator | 18492 | 21668 (cmd Maven) | `SimulatorDashboard` | 08:56:43 | Swing actif |
| Control Center | 11204 | 14600 (cmd Maven) | `ControlDashboard` | 08:57:42 | Swing actif |
| Passenger | 23320 | 21228 (cmd Maven) | `PassengerDashboard` | 08:58:19 | Swing actif |

`java.version=1.8.0_202`, Maven `3.9.16` selon les rapports et commandes existants. Heure Windows observée `2026-12-04T12:02:26+01:00`; la JVM Java 8 du probe est en WAT (+01), `user.timezone` non forcé. Les valeurs epoch des DTO sont interprétées en `Africa/Lagos` pour affichage; Lagos et WAT sont UTC+01 à cette date.

## Ports et connexions (12:02 WAT)

| Port | Listener | Connexions observées |
|---:|---|---|
| 61616 | PID 23980 | LISTEN + clients JMS dont serveur, Control, Passenger; probe JMS ouvert/fermé sans publier/consommer |
| 1049 | PID 208 | LISTEN, activation ORBD |
| 1050 | PID 208 | LISTEN; clients Administration, serveur, Control établis |
| 9090 | PID 20396 | LISTEN sur 127.0.0.1; aucun socket client persistant dans l’échantillon instantané |
| 60042 | PID 20396 | LISTEN, endpoint CORBA |

La connexion Simulator TCP est brève par paquet dans l’implémentation; l’absence d’un socket 9090 dans un instantané ne suffit pas à démontrer l’absence de télémétrie. Les bus avaient des `lastUpdated` à 12:02:04, confirmant des écritures récentes du flux avant cette vérification.

## CORBA et snapshot métier

Le Naming Service répond sur `localhost:1050` et expose les 3 bindings : `CityMoveAdminService`, `CityMovePassengerService`, `CityMoveControlService`. La résolution brute de son IOR puis des servants a tenté `10.26.15.19:1049` et expiré. Pour protéger l’état avant redémarrage, le probe a substitué seulement dans ses IOR en mémoire `10.26.15.19` vers l’adresse locale confirmée `172.28.96.1`; aucun IOR publié ni code applicatif n’a été écrit. Les consultations Admin/Control/Passenger ont réussi et le résultat complet est archivé dans [pre-restart-snapshot.txt](pre-restart-snapshot.txt). Le probe Java et sa classe temporaire sont des artefacts de diagnostic dans ce dossier.

À 12:02:04, BUS-101..106 sont tous `EN_SERVICE` (enum valeur 0), avec coordonnées, target et vitesses dans le snapshot. Leurs positions sont celles rapportées alors (certaines coïncident aux coordonnées de station); timestamps des bus : 12:02:04 WAT. Trajets planifiés : 3 départs le 5 décembre 2026 à 06:00 WAT, 3 à 06:15 WAT; les arrêts sont espacés de 5 min. Les alertes `SIGNAL_PERDU` à 08:50 et `REPRISE_SERVICE` à 08:57 ont des timestamps antérieurs à la capture mais cohérents avec leur ordre; elles ne doivent pas être assimilées à la télémétrie bus récente. Les incidents correspondants ont les mêmes heures et sont non résolus.

## État JMS

Le broker a répondu à la négociation OpenWire ActiveMQ 5.16.8. `JmsJndiConnection` a résolu la ConnectionFactory et les destinations Topic `CityMoveAlerts` et Queue `CityMoveIncidents`, ouvert puis fermé une connexion. Aucun message n’a été envoyé ni consommé. Contrôle archivé dans `jms-probe.txt`.

## Préparation de relance

Commandes clientes confirmées dans les lignes de commande actuelles et rapports antérieurs :
- Administration : `mvn -pl citymove-clients org.codehaus.mojo:exec-maven-plugin:3.5.0:java -Dexec.mainClass=com.citymove.clients.admin.AdminDashboard -Dexec.cleanupDaemonThreads=false`
- Control Center : même commande, classe `com.citymove.clients.control.ControlDashboard`
- Passenger : même commande, classe `com.citymove.clients.passenger.PassengerDashboard`
- Simulator : `mvn -pl citymove-simulator org.codehaus.mojo:exec-maven-plugin:3.5.0:java -Dexec.mainClass=com.citymove.simulator.SimulatorDashboard -Dexec.cleanupDaemonThreads=false`
- Serveur actuel : `mvn -pl citymove-server org.codehaus.mojo:exec-maven-plugin:3.5.0:java -Dexec.mainClass=com.citymove.server.CityMoveIntegratedServer "-Dexec.args=localhost 1050 9090"`
- Serveur corrigé prévu : la même commande, avec propriété Maven/JVM `-Dcom.sun.CORBA.ORBServerHost=127.0.0.1` sur l’invocation Maven. `exec:java` exécute la classe dans la JVM Maven; l’application ne fork pas une JVM. La preuve de cette injection sera le contenu des IOR post-redémarrage, pas la seule présence de l’argument dans la commande.
- ORBD corrigé prévu : `orbd.exe -port 1049 -ORBInitialHost localhost -ORBInitialPort 1050 -J-Dcom.sun.CORBA.ORBServerHost=127.0.0.1`.

## Risque mémoire

Le serveur est en `NetworkRepository` en mémoire. Le snapshot est une trace d’audit et ne restaure pas cet état automatiquement. Au redémarrage, DataSeeder resème le réseau si le dépôt est vide et calcule les trajets de démonstration selon la date/heure locale. Aucun arrêt n’a été effectué pendant cet audit. Aucun `mvn clean`, build ou changement de source/configuration/IDL n’a été effectué.
