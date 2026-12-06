# F6-F8 — Rapport build et tests finaux

**Date :** 5 décembre 2026  
**Décision :** build/tests F6 différés; aucune commande Maven n’a été exécutée dans cette mission.

## Java et Maven

- Java : Oracle JDK 1.8.0_202, précédemment confirmé.
- Maven : 3.9.16, précédemment confirmé.
- POM parent : source/target 1.8; reactor avec parent et six modules.
- Configuration identifiée : Compiler Plugin 3.11.0, Surefire 3.2.5, IDLJ 1.2.2, Shade Plugin 3.5.3 pour Launcher.

La version d’outil est confirmée par le contrôle de l’audit F6 antérieur. Aucun lancement frais du compilateur n’a été fait pour cette phase.

## Pourquoi le build final est différé

Les fenêtres Java CityMove étaient ouvertes et le serveur a encore journalisé des changements d’état pendant la mission. Le cycle Maven compile et copie dans target/classes, emplacements susceptibles d’être chargés par ces applications. Une ancienne session a déjà produit un NoClassDefFoundError lors de la fermeture d’un Simulator après modification des classes du workspace. Un nouveau package/test pourrait donc rendre les fenêtres actives incohérentes. L’arrêt/redémarrage des applications n’est pas autorisé.

La mission demande d’attendre que les phases précédentes soient terminées et de ne pas toucher aux services actifs. Ces conditions ne sont pas remplies : F6-B attend les départs, et F6-C/D/E n’ont pas de rerun test/ETA runtime. Aucun test, compile, install ou package n’est lancé. Aucun mvn clean n’est exécuté.

## Résultats de tests existants (non relancés ici)

| Module | Rapport existant | Résultat et limites |
|---|---|---|
| common | 5 suites au 5 déc. | 19 tests, 0 échec/erreur |
| server | Suites datées distinctes | 20 tests du run 20:49 ont produit des rapports passés avant crash du fork; TcpTelemetryServerTest 7/7 et NetworkRepositoryTest 22/22 dans rapports antérieurs; run global non certifiable |
| ui | 7 suites au 5 déc. | 9 tests, 0 échec/erreur |
| clients | Run ciblé au 5 déc. | 42 tests ciblés passés; CorbaProcessIntegrationTest 1 échec de socket loopback |
| simulator | Suites datées distinctes | SimulatedBusGpsTest 12/12, ScheduleLoadStateTest 9/9, IntegratedServerProcessTest 2/2 réussis dans rapports récents; SimulatorSwingSmokeTest 3 tests dont 1 ignoré; SixBusSimulatorTcpIntegrationTest 5 échecs historiques |
| launcher | Rapports au 5 déc. | LauncherSmokeTest 1/1; ProcessSupervisorTest 10/13, 3 échecs (deux REFUSED_UNVERIFIED, probe port false) |

Les rapports Surefire ne sont pas un unique run global; ne pas additionner ces nombres comme résultat d’une seule exécution.

## Compilation et packaging déjà documentés

Le rapport F5W consigne un packaging réussi antérieur sous Java 8. Il ne s’agit pas d’un packaging exécuté pendant F6. Les six JAR existants ci-dessous ont été inspectés en lecture seule; les tailles et SHA-256 servent d’inventaire, et ne prouvent pas leur usage par les processus.

| Artefact | Taille | Date fichier | SHA-256 |
|---|---:|---|---|
| citymove-common-1.0.0-SNAPSHOT.jar | 130 675 | 4 déc. | 75C98299ECE0F191D3EF9092075562A5F45C4940E31B38D9D3A7A8FB017B5197 |
| citymove-server-1.0.0-SNAPSHOT.jar | 81 738 | 4 déc. | 8A24CD3D06A5B21D61CBEA5B1915ED886FA902831C06B9AD7E42F95D61F48981 |
| citymove-ui-1.0.0-SNAPSHOT.jar | 68 434 | 3 déc. | A117F98B7A3C45590141E3986E6815767B8459FB5F516E01E27D03391171BCBF |
| citymove-clients-1.0.0-SNAPSHOT.jar | 223 120 | 5 déc. | 04CC20E9AB81A6DE8F718B578F1401D95570DD691C37DBAC1453FE35E3894872 |
| citymove-simulator-1.0.0-SNAPSHOT.jar | 87 990 | 5 déc. | 79D459520D3320090259ECCA8F1F027851AB3DE98238CDFDF0D5F833430FFA44 |
| citymove-launcher-1.0.0-SNAPSHOT-shaded.jar | 4 796 575 | 5 déc. | D9599892582C5CDC74ADF6ADD5B50915E3B9FA0D292D17987F15A19D22FC32A3 |

Six classes d’entrée Passenger, Simulator, Launcher, Server et Common ont été comparées à leurs fichiers target/classes; les octets correspondants présents dans les JAR égalent ces classes locales. Contrôle limité à ces six classes. Le chemin/JAR chargé par chaque processus actif reste NON VÉRIFIABLE.

## Modules compilés

Les six JAR sont présents et le rapport F5W documente un packaging complet antérieur. Un nouveau build sur l’état exact du workspace à la fin de la mission n’est pas établi. Aucun module n’est revendiqué comme fraîchement compilé par cette phase.

## Résultat F6-F8

- Tests exécutés dans cette mission : 0.
- Échecs produits par cette mission : 0 (aucun test lancé).
- Tests historiques échoués : CORBA loopback 1, Simulator TCP 5 dans rapport ancien, Launcher 3, et crash natif d’un fork JMS.
- Build/package final F6 : NON EXÉCUTÉ pour protéger les applications ouvertes.
- Java 8 : version d’installation confirmée; packaging antérieur réussi, compilation fraîche non vérifiée.
- Action ultérieure : après la validation runtime et dans une fenêtre où aucune application ne charge target/classes, lancer les tests isolés autorisés et package sans clean, conserver le résultat brut puis recalculer les SHA-256.

