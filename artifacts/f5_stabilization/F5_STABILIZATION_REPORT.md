# Mission 2 bis — Stabilisation CORBA, rechargement F5B et validation Launcher

**Date :** 4 décembre 2026 (WAT, UTC+01:00)  
**Projet :** `D:\Projects\CityMove`  
**Décision : PASS AVEC RÉSERVES**  
**F5F : non commencée.**

## 1. Portée et préservation

Diagnostic en lecture seule des services partagés, vérifications des corrections déjà présentes, tests ciblés sous Java 8 et packaging des sept modules. Aucun code source, POM, IDL, protocole ou configuration n’a été modifié. Aucun service/processus CityMove partagé n’a été arrêté ou redémarré. Aucun `mvn clean` n’a été utilisé. Aucun événement n’a été publié vers ActiveMQ réel et aucune donnée métier n’a été modifiée.

Une tentative de consultation `orbd.exe -help` a échoué parce que cette invocation a essayé de se lier au port 1049 déjà utilisé. Elle n’a remplacé aucun service et n’a laissé aucun processus ORBD supplémentaire.

## 2. État actuel des processus et ports

Inventaire Windows/CIM et sockets en lecture seule, actualisé le 4 décembre vers 11:05 WAT :

| Composant | PID | Identité et commande observées | État observé |
|---|---:|---|---|
| ActiveMQ | 23980 | JDK 8 `java.exe`, `activemq.jar start`, parent 27064 | LISTEN `:::61616` |
| ORBD | 208 | JDK 8 `orbd.exe -ORBInitialHost localhost -ORBInitialPort 1050`, parent 21944 | LISTEN `:::1050` |
| Serveur intégré | 20396 | JDK 8 `java.exe`/Maven, `CityMoveIntegratedServer localhost 1050 9090`, parent 15132 | LISTEN `127.0.0.1:9090` |
| Administration | 26876 | JDK 8/Maven `AdminDashboard`, parent 13648 | Processus existant |
| Simulator | 18492 | JDK 8/Maven `SimulatorDashboard`, parent 21668 | Processus existant |
| Control Center | 11204 | JDK 8/Maven `ControlDashboard`, parent 14600 | Processus existant |
| Passenger | 23320 | JDK 8/Maven `PassengerDashboard`, parent 21228 | Processus existant |

L’exécutable des processus Java correspond à `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe`. Les services sont restés en fonctionnement pendant cette vérification. Aucune nouvelle capture visuelle n’a été produite; cette mission n’a pas rechargé les interfaces.

## 3. Diagnostic CORBA

### Preuves recueillies

- La résolution initiale `NameService` via `127.0.0.1:1050` fonctionne. L’IOR renvoyé par ORBD contient pourtant l’adresse IPv4 `10.26.15.19` dans ses profils, pour les ports d’activation 1049 et 1050.
- `10.26.15.19` n’est affectée à aucune interface locale et ne figure pas dans la résolution/hosts de la machine actuelle. Les connexions vers cette adresse expirent. Les interfaces locales testées incluent `127.0.0.1`, `172.28.96.1` et `192.168.31.95`; les ports ORBD 1049/1050 et le port CORBA serveur 60042 répondent sur des adresses locales.
- Les clients préexistants ont des tentatives `SYN_SENT` vers `10.26.15.19` (1050/60042), alors que leur bootstrap NameService via localhost est établi.
- Un probe strictement read-only a résolu le NameService et ses trois bindings en substituant l’adresse dans une copie en mémoire de l’IOR, sans appel de mutation. Il a ensuite appelé le vrai `AdminService.listAllBuses()` avec succès et obtenu les six bus. L’IOR AdminService contient également `10.26.15.19`.
- Le serveur intégré n’annonce pas de `com.sun.CORBA.ORBServerHost` dans sa commande; ORBD n’a pas non plus de propriété JVM `-J-Dcom.sun.CORBA.ORBServerHost=...`. `AppConfig` indique `localhost` et le port 1050 comme adresse/port initiaux. Les interfaces réseau actuelles ne comprennent pas l’adresse publiée.

### Conclusion et limites

La cause immédiate est **confirmée** : l’IOR du Naming Service et celui de l’objet Admin contiennent une adresse non locale et injoignable, alors que le bootstrap ORBD, le serveur et leurs sockets locales fonctionnent. Le défaut ne vient pas du port TCP applicatif 9090, d’un binding NameService absent, ni de l’adresse initiale fournie au client. L’origine historique exacte de la valeur `10.26.15.19` (interface/nom d’hôte au moment où ORBD et le serveur ont été lancés) n’est pas démontrée.

Correction minimale à valider isolément avant déploiement : contraindre l’adresse d’annonce CORBA du processus ORBD et du processus serveur intégré à une adresse locale joignable, tout en gardant `ORBInitialHost=localhost`, le port 1050, Java 8 et l’IDL. Oracle JDK 8 documente le mécanisme `com.sun.CORBA.ORBServerHost`; il est propriétaire à cette implémentation du JDK. Aucun changement n’a été appliqué et une validation ORBD + serveur sur ports temporaires reste à réaliser.

Pour appliquer une correction au serveur partagé, un redémarrage de PID **20396** est nécessaire et couperait les sessions TCP/CORBA en cours. ORBD PID **208** peut également nécessiter un redémarrage pour corriger l’IOR NameService et perturberait ses clients. Je n’ai pas arrêté ces processus. Procédure de retour envisagée : restaurer la commande/propriété précédente puis redémarrer les mêmes composants avec leur commande actuelle; cette opération reste elle aussi soumise à autorisation. La correction n’est donc pas présentée comme déployée.

## 4. Corrections F5B et rechargement

### Passenger ETA BUS-103

Le code déjà présent dans `citymove-server/src/main/java/com/citymove/server/corba/PassengerServiceServant.java` traite la position à l’origine sans progression de course comme une attente planifiée, sans ETA live injustifiée; le planning futur demeure disponible. Le build a recompilé le module server et le test ciblé `PassengerEtaTest` a réussi : **8 tests, 0 échec/erreur**.

Ce comportement est validé par tests, mais n’est pas chargé dans le serveur intégré PID 20396, qui est antérieur à ces classes. Pour valider l’écran Passenger réel, il faut d’abord traiter la panne CORBA puis obtenir l’autorisation d’interrompre/recharger le serveur. Passenger PID 23320 n’a pas été fermé. Aucun changement de design Passenger n’a été effectué; aucune nouvelle comparaison d’images n’a été possible.

### Infobulle Administration

La correction existante dans `citymove-clients/src/main/java/com/citymove/clients/admin/AdminDashboardFrame.java` conserve l’ordre complet des stations accessible en infobulle. Le module clients a été recompilé sous Java 8. Aucun test ciblé spécifique de renderer/infobulle n’a été trouvé dans la suite ciblée; l’affichage de cette infobulle n’est donc pas revendiqué comme validé en direct. Le processus Administration PID 26876 est resté ouvert; il doit être rechargé après autorisation pour vérifier l’infobulle dans l’application.

## 5. Validation Launcher

Inspection des trois fichiers demandés : `CityMoveLauncher.java`, `ProcessSupervisor.java` et `WindowsProcessInspector.java`. Les protections présentes distinguent les processus externes et possédés, refusent les doublons sur applications/ports détectés et ne proposent l’arrêt que des processus gérés avec token, exécutable, commande et heure de création vérifiés. stdout/stderr est lu par un thread daemon hors EDT Swing. Exit ferme le superviseur et ses threads; les processus externes ne sont pas arrêtés.

Aucun défaut supplémentaire n’a été démontré justifiant une modification source. Les scénarios existants testent la détection/refus d’un dashboard externe, l’ordre des dépendances, la sonde d’un port temporaire, le démarrage d’enfants fixtures, l’arrêt gracieux et le fallback `destroy()`.

Premier essai sandboxé : 3 assertions ont échoué car la sonde loopback et l’inventaire CIM n’étaient pas accessibles dans ce contexte. Relance des mêmes tests dans le contexte autorisé, sans services partagés : **8 tests Launcher (ProcessSupervisorTest + LauncherSmokeTest), 0 échec/erreur**. Les tentatives CORBA de fond du superviseur ont aussi consigné l’adresse obsolète déjà identifiée.

**Limite de couverture :** le cycle complet `Start All` / `Stop Managed Services` de `ProcessSupervisor` n’a pas été exécuté avec un orchestrateur injectable configuré sur ports/processus fixtures; les tests actuels vérifient la politique, les ordres et le cycle de vie d’enfants possédés, mais pas une orchestration complète de démarrage partiel, readiness, rollback, redémarrage du Launcher et préservation d’un processus externe en même temps. Aucun cycle réel n’a été revendiqué.

## 6. Compilation et tests

JDK utilisé : Oracle Java `1.8.0_202`; Maven `3.9.16`. Les commandes ont été exécutées sans `clean`.

- Tests ciblés `PassengerEtaTest`, `ProcessSupervisorTest`, `LauncherSmokeTest` : Passenger **8/8**. Premier passage sandboxé : échec sur 3 tests Launcher dû aux restrictions d’accès aux sockets/CIM. Relance autorisée dédiée aux tests Launcher : **8/8**, succès.
- `mvn -pl citymove-launcher -am package -DskipTests` : **BUILD SUCCESS**, les sept modules dépendants compilés/packagés (common, server, UI partagée, simulator, clients, launcher et parent). Le module Launcher a produit son JAR ombré.
- Les tests CORBA d’intégration, tous les tests de chacun des sept modules et une validation isolée par ORBD temporaire n’ont pas été rejoués dans cette mission.

## 7. Captures, réserves et décision

Captures nouvelles produites : **aucune**. Les captures historiques référencées par F5A/F5B restent historiques et ne sont pas présentées comme des preuves de cette mission.

Réserves restantes :

1. Adresse IOR erronée confirmée, correction proposée mais non encore éprouvée en fixture temporaire ni déployée.
2. Correction ETA testée en classe recompilée mais non chargée dans serveur PID 20396; Passenger live non certifié.
3. Administration PID 26876 n’a pas rechargé la correction; infobulle live non certifiée.
4. Aucun test de cycle complet `Start All`/`Stop Managed Services` du Launcher avec des ports fixtures.
5. Tests d’intégration CORBA et capture visuelle récente non réalisés.

**Décision : PASS AVEC RÉSERVES.** Le diagnostic identifie la cause immédiate CORBA avec preuve d’appel réel après réadressage en mémoire; les tests ciblés passent en contexte autorisé et le package des sept modules réussit. L’environnement partagé reste intact. Le rechargement F5B et l’application de la correction CORBA restent suspendus en attendant l’autorisation d’interrompre les PID 20396 (serveur), 208 (ORBD si nécessaire) et 26876 (Administration). F5F n’a pas commencé.
