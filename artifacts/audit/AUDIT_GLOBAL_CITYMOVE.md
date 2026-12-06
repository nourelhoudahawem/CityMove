# F6-AUDIT — Audit global du projet CityMove

**Projet :** `D:\Projects\CityMove`  
**Date de l’audit :** 5 décembre 2026  
**Mode :** lecture seule. Aucun code, POM, IDL, configuration, horaire ou donnée métier n’a été modifié. Aucun test ou packaging n’a été lancé pendant F6. Les tests cités proviennent des rapports Surefire existants et des missions F5.

## 1. Résumé exécutif

Le dépôt contient un système Java 8 multi-module cohérent : un serveur intégré partage un dépôt en mémoire entre CORBA, TCP/JSON et JMS; le Simulator expédie les télémétries TCP; Admin, Control Center et Passenger utilisent les services distants. Les fenêtres ouvertes montrent des services actuellement actifs, des données visibles et un planning de six courses.

L’audit ne permet toutefois pas de certifier une démonstration complète du trajet commercial. Les départs visibles sont le 6 décembre 2026 à 06:00/06:15 (Africa/Tunis), encore futurs au relevé du 5 décembre vers 21:29. Les six bus sont sélectionnés et les télémétries globales augmentent, mais les ACK TCP corrélés par bus ne sont pas capturés. Les rapports historiques montrent les trois bus impairs en WAITING et les pairs qui se repositionnaient; l’interface actuelle montre BUS-104 à l’origine en WAITING. Les tests du Launcher ont trois échecs, l’intégration CORBA échoue sur l’ouverture d’un port loopback, et un fork Java 8 a subi un crash natif dans le test JMS isolé. L’identité des JAR chargés par les processus ouverts reste inconnue.

**Verdict global : AUDIT INCOMPLET.** Les fondations et plusieurs interfaces sont démontrées, mais les transitions commerciales et la validation intégrée finale des six bus ne sont pas prouvées. Ce verdict ne signifie pas qu’un défaut de trajet a été confirmé.

## 2. Architecture réelle

Le reactor Maven a un parent et six modules. Les applications sont séparées, avec un module commun pour les modèles/protocoles et les types CORBA générés.

```mermaid
flowchart LR
  SIM[Simulator Swing] -->|TCP JSON + ACK| SRV[Integrated Server]
  ADM[Admin Dashboard] <-->|CORBA AdminService| SRV
  CTRL[Control Center] <-->|CORBA ControlService| SRV
  PASS[Passenger Dashboard] <-->|CORBA PassengerService| SRV
  CTRL <-->|JMS alerts / incidents| MQ[ActiveMQ]
  PASS <-->|JMS alerts| MQ
  SRV <-->|JMS via JNDI| MQ
  LAUNCH[Launcher] -.supervise les processus.-> MQ
  LAUNCH -.-> ORBD[ORBD]
  LAUNCH -.-> SRV
  LAUNCH -.-> SIM
  LAUNCH -.-> ADM
  LAUNCH -.-> CTRL
  LAUNCH -.-> PASS
  COMMON[citymove-common : modèles, IDL, JSON, JNDI]
  COMMON --- SRV
  COMMON --- SIM
  COMMON --- ADM
  COMMON --- CTRL
  COMMON --- PASS
```

Le dépôt partagé est en mémoire; il est reseedé au démarrage, sans base persistante. ORBD, ActiveMQ, le serveur intégré et les applications Swing sont des processus/composants distincts. Le Launcher agrège les dépendances pour démarrer les programmes, mais cette agrégation ne signifie pas que les rôles CORBA, TCP ou JMS sont fusionnés.

| Module | Responsabilité constatée | État |
|---|---|---|
| `citymove-common` | Modèles, validation JSON/TCP, JNDI/JMS partagé, IDL et génération IDLJ | VALIDÉ : 19 tests récents passés |
| `citymove-server` | Dépôt mémoire, serveur CORBA, serveur TCP, supervision offline, producteurs JMS | VALIDÉ AVEC RÉSERVES : tests unitaires présents; crash natif sur un fork JMS |
| `citymove-ui` | Thème, composants Swing, navigation et carte partagée | VALIDÉ : 9 tests récents passés |
| `citymove-clients` | Admin, Control Center et Passenger | VALIDÉ AVEC RÉSERVES : vues observées; intégration CORBA de test bloquée |
| `citymove-simulator` | Planning, état par bus, GPS simulé et client TCP | VALIDÉ AVEC RÉSERVES : écran vivant; intégration six bus historique échouée |
| `citymove-launcher` | Supervision locale de sept composants, commandes et JAR ombré | NON VALIDÉ : trois tests de supervision échouent |

Le parent cible Java 8 et référence ActiveMQ 5.16.8, Gson 2.15.0, FlatLaf 3.5.4, SLF4J 1.7.36, Logback 1.2.13, JUnit 5.11.4, Compiler Plugin 3.11.0, Surefire 3.2.5, IDLJ 1.2.2. Les clients dépendent du serveur en scope test; le Simulator utilise également clients/serveur en scope test. Aucun défaut de dépendance incorrecte n’a été démontré.

## 3. État global des modules

- **common : VALIDÉ.** Contrats communs, codec, modèles d’horaires et propriétés JNDI présents.
- **server : VALIDÉ AVEC RÉSERVES.** Les servants CORBA, repository et TCP sont présents; les résultats de rapports sont de dates différentes et le test JMS a subi un arrêt fatal du fork.
- **ui : VALIDÉ.** Tests de thème, navigation, carte et composants passés.
- **clients : VALIDÉ AVEC RÉSERVES.** Les fenêtres Admin, Control et Passenger ont été observées connectées ou avec données; le test interprocessus CORBA a échoué sur une permission de socket.
- **simulator : VALIDÉ AVEC RÉSERVES.** Six bus et six plannings chargés à l’écran; transitions et ACK individualisés non certifiés.
- **launcher : NON VALIDÉ.** Sept composants sont configurés dans le code et le Launcher en affiche plusieurs RUNNING · MANAGED; les trois échecs de tests empêchent de qualifier sa supervision fiable.

## 4. Audit CORBA

L’IDL est `citymove-common/src/main/idl/citymove.idl`; Maven génère stubs et skeletons avec IDLJ. Il définit :

- `AdminService` : création/modification/suppression de bus, stations, lignes et courses, affectation, listes;
- `ControlService` : instantané flotte, alertes, acquittement, statut de bus, incidents et résolution;
- `PassengerService` : lignes, stations/bus par ligne, ETA et arrivées planifiées.

Le serveur intégré active le Root POA et publie les références dans Naming Service. Les rapports F5 et les fenêtres actuelles ont montré Admin/Control connectés, et Passenger affichant les données de lignes/arrivées. Les appels de test des servants sont passés. Le test `CorbaProcessIntegrationTest` (1 test) a échoué le 5 décembre car l’ouverture de la socket loopback/port éphémère a été refusée. Le test isolé n’est donc pas une validation réussie de bout en bout dans cette exécution. ORBD et les clients ouverts fournissent une preuve runtime d’accès, mais pas une vérification indépendante de toutes les opérations CRUD.

**Classement : VALIDÉ AVEC RÉSERVES.** Le service distant est observé fonctionnel; l’intégration automatisée complète est BLOQUÉE PAR L’ENVIRONNEMENT.

## 5. Audit TCP

Le protocole transporte une ligne JSON par trame, versionnée, typée `TELEMETRY` ou `HEARTBEAT`, avec un objet `telemetry`. Le codec vérifie version, type, `busId`, horodatage, statut, `lineId` pour la télémétrie, coordonnées finies et vitesse plausible. Le serveur borne la taille de trame, traite chaque client indépendamment, répond `ACK` ou `ERROR`, rejette bus inconnu, télémétrie obsolète ou relations ligne/station invalides, et met à jour le repository avant l’ACK positif. Le client Simulator réessaie au tick suivant après un envoi refusé/échoué.

Le serveur utilise TCP 9090 par défaut et loopback; ORBD utilise le port configuré (1050 selon README/Launcher; le contexte de mission mentionne aussi 1049 comme ORBD dans un historique — conserver la configuration effectivement affichée, ne pas déduire une incohérence de ce seul historique). ActiveMQ est à 61616. Le protocole TCP n’a pas d’authentification/chiffrement; README recommande le loopback pour la démo.

Le test unitaire `TcpTelemetryServerTest` (7 tests) a un rapport récent sans échec. Le test `SixBusSimulatorTcpIntegrationTest` avait 5/5 échecs dans son rapport du 4 décembre, sur des timeouts d’intégration loopback sous Windows. Les rapports F5 ont capturé la connexion réelle et des ACK BUS-101/BUS-104, mais aucun ACK corrélé pour les six bus.

**Classement : VALIDÉ AVEC RÉSERVES.** Échange TCP réel observé au niveau global; ACK par véhicule NON VALIDÉ.

## 6. Audit JMS / ActiveMQ

JNDI dans `citymove-common/src/main/resources/jndi.properties` pointe vers `tcp://localhost:61616`, nomme `connectionFactory`, Topic `citymove.alerts` et Queue `citymove.incidents`. Le serveur publie les événements métier; les applications clientes consomment alertes/incidents. Les documents indiquent des outboxes mémoire avec reprise et des abonnements Topic non durables, donc les messages ne sont pas garantis à un client déconnecté et les outboxes sont perdues à l’arrêt brutal.

Le Launcher affichait ActiveMQ RUNNING · MANAGED, port 61616, résolution de la destination `CityMoveAlerts` et JNDI/JMS confirmé. Control Center affichait des événements récents. Le journal Launcher visible contenait aussi des avertissements répétés `Transport Connection ... failed: Software caused connection abort`. Cela prouve des connexions interrompues, pas à lui seul une panne du broker ni une perte d’alertes. Le test JMS utilise un broker mémoire isolé; son fork Java 8 a généré un crash natif confirmé (EXCEPTION_INVALID_HANDLE dans ntdll, thread ActiveMQ Transport Server sur un port éphémère). La cause racine native n’est pas établie.

**Classement : VALIDÉ AVEC RÉSERVES.** JMS réel a une preuve d’activité côté interface/configuration; état complet du broker et fiabilité actuelle des consommateurs non certifiés. Le crash est confirmé dans le processus de test isolé, non attribué au broker partagé.

## 7. Audit du Simulator

Le Simulator actuellement observé (vers 21:29, heure affichée localement) indique `Simulation running`, `TCP connected`, `Telemetry transmitting`, serveur `localhost:9090`, 6/6 bus sélectionnés, planning chargé : 6 courses, et compteur global à 10 068 messages. BUS-104 focalisé est en `WAITING`, à (150,180), prochaine station Marche Central, vitesse 30 km/h. Les événements récents visibles incluent des attentes de courses futures.

Le code garde les pas candidats jusqu’à l’ACK TCP positif; les rapports F5 décrivent les transitions par bus, sans trace brute d’ACK pour chaque identifiant. Le démarrage exige de relire le planning Admin (correction F5U); les départs futurs attendent normalement leur heure. Le scénario d’arrivée au terminus/état COMPLETE et de course manquée `COURSE_MISSED` n’a pas été observé en runtime dans cette mission. Le compteur global ne certifie pas le mouvement individuel.

## 8. Audit des six bus

Le planning Admin ouvert affiche six courses, heure Africa/Tunis, départs le 6 décembre 2026 à 06:00 (bus impairs) et 06:15 (bus pairs). Les heures sont futures à l’observation du 5 décembre au soir. Les rapports F5V/F5W/F5X fournissent le dernier relevé individuel antérieur ci-dessous; la dernière capture F6 confirme BUS-104 en attente à l’origine, mais ne réactualise pas toute la matrice. Coordonnées et phases de F5X sont des captures historiques de 21:07–21:13, pas des mesures prétendument actuelles.

| Bus | Course / ligne | Départ indiqué | Dernier état individuel documenté | Preuve de progression / ACK individuel |
|---|---|---|---|---|
| BUS-101 | DEMO-L1-101 / L1 | 06-12, 06:00 | WAITING à l’origine, (120,520); inchangé sur plusieurs captures F5X | Pas de mouvement commercial; ACK individuel brut non capturé |
| BUS-102 | DEMO-L1-102 / L1 | 06-12, 06:15 | REPOSITIONING antérieur vers origine; positions variaient | Mouvement de repositionnement observé, sans tripId commercial; ACK individualisé non capturé |
| BUS-103 | DEMO-L2-103 / L2 | 06-12, 06:00 | WAITING à l’origine, (150,180); inchangé sur plusieurs captures | Pas de mouvement commercial; ACK individuel brut non capturé |
| BUS-104 | DEMO-L2-104 / L2 | 06-12, 06:15 | REPOSITIONING antérieur; capture F6 plus récente à l’origine, WAITING, (150,180) | Arrivée à l’origine/état actuel observés; ACK individuel corrélé non capturé |
| BUS-105 | DEMO-L3-105 / L3 | 06-12, 06:00 | WAITING à l’origine, (220,620); inchangé sur plusieurs captures | Pas de mouvement commercial; ACK individuel brut non capturé |
| BUS-106 | DEMO-L3-106 / L3 | 06-12, 06:15 | REPOSITIONING antérieur vers origine; positions variaient | Mouvement de repositionnement observé; ACK individualisé non capturé |

Les bus en `REPOSITIONING` ne sont pas en déplacement commercial. Le statut générique « Active » dans Simulator/Control signifie `EN_SERVICE`, pas que le trajet commercial est commencé. F5X signale un ancien événement de repositionnement pour BUS-101/BUS-105 alors que les sources actuelles les initialisent à l’index 0/WAITING; version runtime ou historique différent non départagé.

**Réponse opérationnelle :** six bus chargés et actifs au niveau de la flotte, oui; preuve que les six sont individuellement prêts à progresser et ACKés, non. Cela reste à valider après les heures de départ.

## 9. Audit Admin Dashboard

La fenêtre Admin affiche « Server connected », onglet Scheduled Trips, fuseau Africa/Tunis et les six courses avec lignes, affectations, heures et nombre d’arrêts. Les pages Overview, Bus Management, Line Management et Station Management sont présentes. Les rapports F5 confirment 6 bus, 3 lignes et 12 stations. La lecture du planning démontre la disponibilité des horaires, pas la validation exhaustive des opérations d’ajout/modification/suppression dans cette session.

**Classement : VALIDÉ AVEC RÉSERVES.** Interface et lecture planning observées; CRUD complet non testé ici.

## 10. Audit Control Center

La fenêtre observée affiche le serveur connecté, 3 lignes et 6 bus; total 6 en service, 0 retard, 0 panne, 0 hors ligne. Carte, bus focalisé, positions/états, tableau de flotte et panneau incidents/alertes sont présents. Le badge d’incidents affichait 6 et la liste « Open (18) »; des événements Service restored étaient visibles. Des captures plus anciennes ont montré certaines erreurs de chargement de classes et fenêtre blanche dans F5X; un redémarrage contrôlé n’a pas été effectué dans cette mission et leur persistance n’est pas déduite de la capture actuelle.

**Classement : VALIDÉ AVEC RÉSERVES.** Affichage runtime observé; données exactes par bus et historique de linkage de l’ancienne instance à recontrôler après autorisation de cycle client.

## 11. Audit Passenger Dashboard

La fenêtre Passenger a affiché les trois lignes, les stations ordonnées, les deux bus par ligne et les horaires planifiés. Au relevé Stations / Ligne 1, les passages planifiés BUS-101/BUS-102 étaient visibles à 06:00 et 06:15 avec indicateurs « ETA unavailable » / données live indisponibles avant départ. La vue d’accueil avait également affiché 3 lignes, 6 bus actifs, aucun prochain passage/ETA live. C’est un résultat prudent et cohérent avec des départs futurs; aucune ETA artificielle n’a été constatée. Les ETA après départ, les retards calculés et les alertes ne peuvent être certifiés sans trajet actif.

**Classement : VALIDÉ AVEC RÉSERVES.** Données statiques/planning visibles, exactitude ETA après départ non validée.

## 12. Audit Launcher

Le code définit sept entrées et l’ordre de lancement : ActiveMQ, ORBD/CORBA, Integrated Server, Simulator, Administration, Control Center, Passenger. Le Launcher contrôle ports/santé et garde une distinction MANAGED/EXTERNAL; son code refuse l’arrêt si l’identité d’un processus n’est pas vérifiable. Ne pas réduire ce contrôle pour faire passer les tests.

La fenêtre F6 affiche ActiveMQ, ORBD, Integrated Server et Simulator RUNNING · MANAGED, avec PID et descriptions de santé; le reste de la liste est sous la zone visible, mais les sept entrées sont présentes dans le code. Le pied de fenêtre précise qu’un processus externe est surveillé seulement et qu’un arrêt n’est autorisé qu’après identification. Ce statut d’interface n’établit pas que le chemin/JAR exact utilisé par chacun des processus a été vérifié indépendamment.

Le rapport Launcher du 5 décembre compte 14 tests : 11 réussis, 3 en échec. Deux tests d’arrêt de processus enfant attendent EXITED_NATURALLY / TERMINATED_BY_DESTROY mais obtiennent REFUSED_UNVERIFIED; le probe d’un port ouvert attend true mais obtient false. Les résultats concordent avec les limites d’inspection/loopback Windows déjà constatées, mais le comportement de supervision en conditions normales demeure NON VALIDÉ.

**Classement : NON VALIDÉ / BLOQUÉ PAR L’ENVIRONNEMENT pour le verdict de fiabilité.** L’affichage MANAGED ne doit pas être pris comme validation indépendante d’identité de processus.

## 13. Audit des tests

Les rapports XML présents sous `target/surefire-reports` sont d’âges différents; leur somme n’est pas un run global cohérent. Aucun test n’a été lancé durant F6.

| Catégorie / module | Résultat documentaire | Limite |
|---|---|---|
| common | 19 tests, 0 échec/erreur, rapports du 5 décembre | Couverture unitaire protocole, modèles, JNDI |
| server | Plusieurs suites récentes; 20 tests rapportés passés dans le run de 20:49 avant crash du fork; TCP 7/7 et repository 22/22 ont des rapports plus anciens | Run interrompu, JMS ancien, crash natif |
| UI | 9 tests, 0 échec/erreur, 5 décembre | Pas une validation ergonomique complète |
| clients | 42 ciblés passés; CorbaProcessIntegrationTest : 1 échec sur port loopback; 43 rapports de tests au total pour ce run | Intégration CORBA non passée |
| simulator | GPS 12/12, schedule-load 9/9 et integrated-server 2/2 réussis dans les rapports récents; Swing smoke 3 dont 1 ignoré; six-bus TCP 5/5 échecs dans rapport du 4 décembre | Rapports de dates/configurations différentes; loopback |
| launcher | 11/14 passés, trois échecs ProcessSupervisor | Processus/ports refusés ou non identifiés |

Le fichier Surefire `2026-12-05T20-49-41_074-jvmRun1.dumpstream` et `citymove-server/hs_err_pid29988.log` confirment un crash Java 8 natif le 5 décembre 20:49:44 : EXCEPTION_INVALID_HANDLE (0xc0000008), frame ntdll.dll, thread `ActiveMQ Transport Server: tcp://localhost:64468`. Le crash est hors de la VM dans une exécution de test/fork, sans preuve qu’il ait touché le serveur partagé. Les suites plus anciennes et les rapports copiés/isolés sont à traiter comme historique, non comme dernier run.

## 14. Audit Maven et JAR

Outils relevés : Java `1.8.0_202`, Maven `3.9.16`. Les POMs ciblent `source/target 1.8`. Un packaging complet avait réussi dans l’étape F5W antérieure. Aucun packaging F6 n’a été exécuté : les applications Java ouvertes utilisent des classes du workspace, et des compilations/package précédents pendant une session GUI avaient déjà coïncidé avec erreurs de linkage; réécrire ces classes pendant cet audit serait risqué. C’est une limitation de validation, pas un échec de compilation.

JAR existants observés (tailles et dates du système de fichiers; SHA-256 recalculés en lecture seule) :

| Artefact | Taille | Modifié | SHA-256 |
|---|---:|---|---|
| citymove-common-1.0.0-SNAPSHOT.jar | 130 675 | 4 déc. | 75C98299ECE0F191D3EF9092075562A5F45C4940E31B38D9D3A7A8FB017B5197 |
| citymove-server-1.0.0-SNAPSHOT.jar | 81 738 | 4 déc. | 8A24CD3D06A5B21D61CBEA5B1915ED886FA902831C06B9AD7E42F95D61F48981 |
| citymove-ui-1.0.0-SNAPSHOT.jar | 68 434 | 3 déc. | A117F98B7A3C45590141E3986E6815767B8459FB5F516E01E27D03391171BCBF |
| citymove-clients-1.0.0-SNAPSHOT.jar | 223 120 | 5 déc. | 04CC20E9AB81A6DE8F718B578F1401D95570DD691C37DBAC1453FE35E3894872 |
| citymove-simulator-1.0.0-SNAPSHOT.jar | 87 990 | 5 déc. | 79D459520D3320090259ECCA8F1F027851AB3DE98238CDFDF0D5F833430FFA44 |
| citymove-launcher-1.0.0-SNAPSHOT-shaded.jar | 4 796 575 | 5 déc. | D9599892582C5CDC74ADF6ADD5B50915E3B9FA0D292D17987F15A19D22FC32A3 |

Le Launcher inclut le manifest de démarrage et les dépendances embarquées; le JAR shaded et le JAR non-shaded avaient même hash, l’original launcher a un hash différent. Les JAR par module contiennent leurs classes, mais leurs dates diffèrent. **JAR effectivement chargé par les processus ouverts : NON VÉRIFIABLE** avec les restrictions CIM; il ne faut pas l’inférer des fichiers présents. Les hashes ne prouvent ni leur utilisation par les fenêtres ni leur fraîcheur par rapport à chaque classe actuellement chargée.

## 15. Audit UX et démonstration

Les interfaces sont cohérentes avec des rôles distincts : Admin pour le référentiel/planning, Control pour l’état opérationnel/incidents/carte, Passenger pour lignes/stations/arrivées, Simulator pour flotte/connexion/événements, Launcher pour les services. Les fenêtres utilisent FlatLaf, badges d’état, navigation latérale et tableaux. Les captures montrent les données utiles à une démo.

Réserves UX/présentation : le compteur global du Simulator peut être confondu avec la preuve par bus; « Active » peut être confondu avec trajet commercial en cours; les ETA sont volontairement indisponibles avant départ; les logs Launcher montrent les warnings JMS. Garder ces distinctions claires pendant la présentation. Les tests GUI ne couvrent pas toute l’ergonomie.

## 16. Anomalies et réserves classées

### ÉLEVÉE — sécurité transport hors loopback
- **ID :** F6-SEC-01; **module :** protocole CORBA/TCP.
- **Description/preuve :** README indique absence d’authentification/chiffrement TCP/CORBA; TCP loopback par défaut.
- **Conséquence :** une liaison exposée à un réseau non fiable n’assure pas confidentialité ni identité.
- **Statut :** VALIDÉ comme limite/documentation, pas comme anomalie de démo loopback.
- **Action :** conserver le loopback pour la démo; toute exposition réseau requiert une décision de sécurité dédiée.
- **Risque/test :** faible si loopback seulement; vérifier l’adresse bind effective avant toute démo réseau.

### MOYENNE — supervision Launcher non certifiée
- **ID :** F6-LCH-01; **classe :** citymove-launcher / ProcessSupervisorTest.
- **Preuve :** 3 échecs sur 14 (2 REFUSED_UNVERIFIED, port probe false inattendu); Launcher affiche MANAGED/RUNNING, mais l’identité n’est pas vérifiée indépendamment.
- **Conséquence :** arrêt contrôlé et détection de service ne sont pas démontrés fiables sur cet environnement.
- **Cause :** restriction Windows d’inspection/socket probable, pas établie comme unique cause racine.
- **Statut :** BLOQUÉ PAR L’ENVIRONNEMENT / NON VALIDÉ, pas défaut certain du code.
- **Recommandation :** valider sur environnement Windows autorisé; conserver strictement les garde-fous.
- **Risque/test :** aucun affaiblissement sécurité; répéter tests de processus et ports isolés dans environnement prenant en charge les probes.

### MOYENNE — tests d’intégration six bus non concluants
- **ID :** F6-TCP-01; **classe :** simulator/server TCP.
- **Preuve :** `SixBusSimulatorTcpIntegrationTest` 5 échecs de timeout (rapport 4 déc.); intégration CORBA loopback échouée sur socket; expériences réelles ne capturent pas six ACK corrélés.
- **Conséquence :** on ne peut pas assurer transition et livraison par bus dans l’ensemble.
- **Statut :** BLOQUÉ PAR L’ENVIRONNEMENT pour tests; comportement réel des six bus NON VALIDÉ.
- **Recommandation :** exécuter les tests isolés en environnement autorisé puis observer un ACK par bus après les départs, sans télémétrie injectée.
- **Risque/test :** risque de faux positif si ports partagés; utiliser broker/ports privés pour l’intégration.

### MOYENNE — crash natif du fork JMS de test
- **ID :** F6-JVM-01; **classe :** tests server/JMS, JVM Oracle 8u202.
- **Preuve :** hs_err/dumpstream du 5 déc. 20:49:44, EXCEPTION_INVALID_HANDLE dans ntdll.dll, thread ActiveMQ transport sur port éphémère.
- **Conséquence :** la suite forkée est interrompue et le run complet n’est pas certifiable.
- **Cause racine :** NON DÉMONTRÉE; rapport natif montre seulement le frame/thread.
- **Statut :** ANOMALIE CONFIRMÉE dans le test isolé, impact production partagé NON ÉTABLI.
- **Recommandation :** diagnostiquer séparément le fork/broker mémoire avant de considérer la suite fiable.
- **Risque/test :** ne pas relancer contre le broker partagé; reproduire uniquement avec ressources privées dans une étape autorisée.

### FAIBLE — historique de phases/artefacts runtime ambigu
- **ID :** F6-RUN-01; **classe :** Simulator/runtime.
- **Preuve :** événements antérieurs de repositionnement BUS-101/105 non expliqués par les index source actuels; JAR actif non identifiable.
- **Conséquence :** historique de démarrage et version exacte de l’instance non certifiés.
- **Statut :** VALIDÉ AVEC RÉSERVES; aucune anomalie fonctionnelle confirmée.
- **Recommandation :** comparer les phases et artefacts lors d’un prochain cycle contrôlé.
- **Risque/test :** aucune modification des horaires; comparer course, phase, position et ACK par identifiant.

### FAIBLE — persistance absente et événements non durables
- **ID :** F6-DATA-01; **classe :** architecture.
- **Preuve :** données mémoire reseedées, subscriptions Topic non durables et outboxes mémoire dans README/code.
- **Conséquence :** données de gestion et messages différés perdus au redémarrage/déconnexion selon le mécanisme.
- **Statut :** VALIDÉ comme choix/limite connus; effet acceptable ou non dépend de l’objectif.
- **Recommandation :** inclure dans les limites de la démo; aucune correction demandée par cet audit.

Aucun défaut critique ni défaut commercial de bus n’est confirmé par les preuves recueillies.

## 17. Éléments non vérifiables ou bloqués

- ACK TCP brut et corrélé pour chaque bus dans la même fenêtre d’observation.
- Transition réelle WAITING → ACTIVE à 06:00/06:15 et arrivée COMPLETE/COURSE_MISSED.
- État/retard/ETA Passenger après le départ commercial et après plusieurs points d’arrêt.
- Résultat des tests réseau sur une configuration Windows autorisant ports éphémères/loopback.
- Cause racine du crash natif Java 8 / ActiveMQ transport de test.
- Identité, chemin et hash du JAR effectivement chargé par chaque processus déjà ouvert.
- Exactitude actuelle de l’ensemble des six lignes de flotte après le dernier écran individualisé.
- Santé de tous les consommateurs JMS et réception durable de messages lorsque les dashboards sont déconnectés.
- Cycle complet de lancement et d’arrêt via Launcher; aucune commande Start/Stop n’a été pressée.
- Scénario final de démonstration; il n’a pas été joué pendant l’audit.

## 18. Recommandations

1. Garder les départs actuels inchangés; faire un relevé contrôlé par bus autour des heures planifiées du 6 décembre (Africa/Tunis), avec `tripId`, phase, position, dernière télémétrie et ACK/rejet.
2. Vérifier que les six bus passent à l’état commercial attendu et que Passenger n’affiche une ETA qu’après télémétrie exploitable.
3. Examiner les trois échecs Launcher et le probe loopback dans un contexte où les API Windows requises fonctionnent; ne pas assouplir l’identification des processus.
4. Isoler le crash JMS natif au broker mémoire et garder son impact distinct de la santé ActiveMQ partagée.
5. Avant diffusion, vérifier les hashes/chemins des artefacts destinés à la démo dans un cycle contrôlé, puis produire un packaging reproductible quand les applications n’utilisent plus les classes en cours de construction.
6. Refaire une revue visuelle des trois dashboards après une ouverture contrôlée, notamment les états de chargement/erreur rapportés dans F5X.

## 19. Plan de correction priorisé

Aucune correction n’est justifiée par une anomalie de trajet confirmée. Ce plan décrit les validations restant à faire; ce n’est pas une autorisation de modifier le projet.

| Priorité | Action | Critère de sortie |
|---|---|---|
| P0 | Départ planifié et capture par bus des six courses | Chaque bus a un ACK/rejet corrélé, une phase justifiée et des positions cohérentes |
| P1 | Valider Launcher avec les probes Windows disponibles | Tests de processus/ports passent sans diminuer les garde-fous |
| P1 | Diagnostiquer le fork JMS crashé en environnement isolé | Cause comprise ou test isolé stable; aucun contact broker partagé |
| P2 | Vérifier ETA, retard, arrêts et terminus Passenger/Control | Valeurs disponibles seulement à partir de télémétrie réelle et cohérentes |
| P2 | Confirmer le jeu de JAR de démonstration | Hashes et manifest correspondent aux artefacts choisis et à la version montrée |
| P3 | Répétition contrôlée du scénario et arrêt supervisé | Démonstration entière reproductible, procédure d’arrêt sûre documentée |

## 20. Scénario de démonstration finale

À exécuter seulement dans une session de démonstration autorisée; ce scénario n’a pas été exécuté dans l’audit.

1. Montrer Launcher et expliquer les sept services; contrôler les états sans déduire l’identité uniquement du badge MANAGED.
2. Montrer ActiveMQ et ORBD disponibles, puis Integrated Server avec CORBA prêt et TCP 9090.
3. Dans Admin, présenter 3 lignes, 12 stations et les six courses/affectations du 6 décembre en heure Africa/Tunis.
4. Dans Simulator, montrer six bus sélectionnés, planning chargé, serveur cible et état TCP; démarrer une seule fois via la procédure supervisée prévue.
5. À 06:00 et 06:15, relever chaque bus par `busId`/`tripId` et distinguer attente, repositionnement et service commercial; montrer les ACK individuels.
6. Dans Control Center, suivre carte, statuts, alertes/incidents, positions et horodatages.
7. Dans Passenger, comparer lignes/stations et horaires planifiés; montrer ETA uniquement lorsqu’elle est disponible après une télémétrie de trajet.
8. Présenter une alerte/incidence métier seulement si elle survient réellement ou au moyen d’une procédure de démonstration préalablement autorisée; ne pas injecter de messages/télémétries pendant cet audit.
9. Terminer par l’arrêt supervisé conformément au protocole validé du Launcher, sans interrompre de processus non vérifié.

---

## État des changements F6

Seul ce rapport d’audit est créé. Aucun source, POM, IDL, horaire, configuration, test, processus, service ou donnée partagée n’a été modifié ou manipulé. Aucun test ou packaging n’a été exécuté pendant F6.
