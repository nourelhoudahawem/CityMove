# F6 — Rapport final de finalisation CityMove

**Projet :** D:\Projects\CityMove  
**État établi le :** 5 décembre 2026, soirée (Africa/Lagos; même décalage UTC+1 qu’Africa/Tunis à cette date)  
**Verdict : VALIDATION INCOMPLÈTE**

## 1. Résumé exécutif

Les phases préparatoires possibles ont été menées sans toucher aux services partagés. Le diagnostic GPS montre qu’à 21:35:21 le serveur a marqué les six bus sans télémétrie récente. La cause n’est pas établie. Les départs commerciaux observés dans Admin sont prévus le 6 décembre à 06:00 et 06:15 Africa/Tunis; ils restent futurs à l’heure de ce rapport. Aucune transition de départ ou ACK individuel post-départ ne peut donc être déclarée.

Les diagnostics Launcher, JMS, Passenger/JAR, le plan vidéo, le rapport universitaire et la checklist ont été préparés. Aucun test ni packaging F6 n’a été lancé, car les applications utilisent les classes du workspace et la mission interdit d’interrompre ou perturber les services. Le README a reçu une mise à jour documentaire sur le Launcher et les modules; aucun code/configuration/donnée métier n’a été modifié.

## 2. État réel du projet

- L’architecture Maven Java 8 et les six modules sont présents.
- Admin, Control Center, Passenger et Simulator ont été observés dans les missions précédentes avec des données/connectivité affichées.
- Le Simulator montrait six courses chargées et un compteur global de télémétrie; cette métrique ne prouve pas la réception par bus.
- À 21:35:21, le serveur a transitionné BUS-101 à BUS-106 vers HORS_LIGNE pour absence de télémétrie récente.
- CORBA a des preuves runtime et des tests de servants; le test interprocessus loopback est en échec dans un rapport.
- TCP fonctionne au niveau global dans les observations antérieures; la corrélation ACK par bus est absente des logs conservés.
- JMS a des preuves d’activité et des tests privés antérieurs passés, mais des connexions interrompues sont visibles et un fork de test a crashé en natif.
- Le Launcher a un code de protection conservateur; trois tests sont en échec dans un rapport existant.
- Six JAR sont présents, mais aucun processus actif n’a été relié de manière indépendante à son chemin/hash.
- Le README est mieux documenté; un package final reproductible reste à faire dans une fenêtre sûre.

## 3. Résultat F6-B — six bus et anomalie GPS

**Statut : EN ATTENTE DU DÉPART; validation commerciale NON VÉRIFIABLE.**

Les courses et affectations visibles dans Admin le 5 décembre étaient DEMO-L1-101/BUS-101, DEMO-L2-103/BUS-103, DEMO-L3-105/BUS-105 à 06:00, puis DEMO-L1-102/BUS-102, DEMO-L2-104/BUS-104, DEMO-L3-106/BUS-106 à 06:15 le 6 décembre. Le code calcule le prochain service 06:00 Africa/Tunis et attribue les courses 06:15. Les départs n’étaient pas encore atteints.

Le journal serveur consigne à 21:35:21 que les six bus avaient une télémétrie obsolète. Le moniteur applique un timeout de 30 s, inspecté toutes les 5 s. La capture Simulator à 21:29:28 indiquait TCP connected, Telemetry transmitting et 10 068 messages au compteur global, mais les fichiers disponibles ne conservent ni trames ni ACK corrélés. Aucun bus n’est PASS.

**Cause racine : NON DÉMONTRÉE.** Causes possibles non départagées : envois Simulator arrêtés, rupture/perte TCP ou trames refusées. Les erreurs de connexion ActiveMQ appartiennent à JMS; aucun lien causal avec les télémétries TCP n’est établi.

À l’heure de clôture de cette session, les départs restent à environ 7 h 47. La validation réelle doit reprendre après les départs du 6 décembre; ne pas forcer un départ ni modifier les horaires si un bus est hors ligne ou reçoit COURSE_MISSED.

Rapports : F6B_BUS_VALIDATION.md et F6_FINAL_GPS_DIAGNOSTIC.md.

## 4. Résultat F6-C — Launcher

**Statut : NON VALIDÉ pour la fiabilité complète.**

Le code vérifie PID, token de gestion, signature de commande, chemin exécutable et date de création. Il conserve REFUSED_UNVERIFIED et ne doit pas être affaibli. Start All suit un ordre de dépendance; Stop Managed s’exécute en ordre inverse et n’arrête que des enfants vérifiés.

Rapports existants : ProcessSupervisorTest 10/13, trois échecs (deux REFUSED_UNVERIFIED et un probe de port local faux); LauncherSmokeTest 1/1. Les restrictions CIM/sockets sont cohérentes avec ces échecs, sans être démontrées comme cause unique. Aucun test n’a été relancé : les tests utilisent processus/socket et Maven pourrait réécrire des classes actuellement utilisées.

Rapport : F6C_LAUNCHER_VALIDATION.md.

## 5. Résultat F6-D — JMS

**Statut : ANOMALIE NATIVE CONFIRMÉE DANS UN FORK DE TEST; CAUSE RACINE NON DÉMONTRÉE.**

Les hs_err_pid3308.log et dumpstream du 5 décembre décrivent EXCEPTION_INVALID_HANDLE dans ntdll.dll sur un thread ActiveMQ Transport Server lié à un broker privé sur port éphémère; des SocketException Permission denied: connect apparaissent en amont. Un autre fork a subi le même type de crash. Les fixtures sont privées et le code ferme broker/ressources, mais le dump ne prouve pas que le cycle d’arrêt soit la cause ni que le broker partagé soit affecté. Aucune reproduction n’a été tentée sous la restriction socket active.

Rapport : F6D_JMS_DIAGNOSTIC.md.

## 6. Résultat F6-E — Passenger, ETA et JAR

**Statut : LOGIQUE VALIDÉE PAR CODE; ETA POST-DÉPART ET JAR ACTIFS NON VÉRIFIABLES.**

Passenger affichait les horaires programmés et ETA indisponible avant le départ. Le serveur exige statut/vitesse/affectation/course/segment valides avant une ETA; Passenger vérifie identifiants et cohérence de l’arrivée. Le statut HORS_LIGNE bloque les estimations après la détection de télémétrie obsolète. Arrêts suivants, retards et terminus n’ont pas été validés en direct.

Six classes sélectionnées des JAR concordent octet pour octet avec les fichiers target/classes correspondants. Cela ne certifie pas toutes les entrées et ne prouve pas quel JAR est chargé par les processus actifs.

Rapport : F6E_PASSENGER_ETA_JAR.md.

## 7. Résultat F6-F — vidéo

**Statut : PLAN PRÊT; AUCUNE VIDÉO ENREGISTRÉE.**

Le scénario de 7 min 30 et le texte oral français couvrent architecture, Launcher, Admin, Simulator/TCP, Control Center, Passenger/ETA, JMS, CORBA/JNDI et limites. Les scènes d’ACK individuels et d’ETA en direct sont conditionnées à leur validation réelle; aucune preuve n’est fabriquée.

Rapport : F6F_VIDEO_DEMO_PLAN.md.

## 8. Rapport universitaire et livrables

- Rapport universitaire rédigé avec champs d’identité à compléter; il distingue fonctions implémentées et validations runtime.
- Checklist de remise préparée.
- README complété sur citymove-ui, citymove-launcher, commande du Launcher, chemins requis et prudence contre les doublons.
- Aucun fichier suspect évident n’a été trouvé par recherche de noms (.env, secret, credentials, password, clés/certificats) hors sorties de build/logs. Ce n’est pas un audit exhaustif du contenu.
- Dossiers target, état orb.db, hs_err/replay_pid et grands logs de runtime sont présents; ne pas les supprimer, mais les exclure d’une remise manuelle sauf exigence.
- Aucun dépôt Git détecté; aucune archive finale créée.

Rapports : F6_UNIVERSITY_FINAL_REPORT.md et F6_SUBMISSION_CHECKLIST.md.

## 9. Tests, compilation et JAR

**Tests exécutés durant cette mission : 0. Build/package exécuté : 0.**

Résultats existants, de dates différentes : common 19 tests passés; ui 9 passés; clients 42 tests ciblés passés et 1 test CORBA loopback échoué; Launcher 11/14 passés; simulator comprend GPS 12/12, planification 9/9 et serveur intégré 2/2 dans des rapports récents, avec 1 test smoke ignoré et 5 échecs historiques six-bus TCP; serveur a des suites passées antérieurement mais run interrompu par crash natif. Ne pas agréger ces rapports comme un unique run.

Un package complet Java 8 avait été documenté comme réussi en F5W. Java 1.8.0_202 et Maven 3.9.16 avaient été contrôlés. Cela donne une preuve historique de packaging, mais pas une compilation fraîche de fin de mission.

Six JAR avec tailles/SHA-256 et six vérifications classe/JAR sont consignés dans F6_FINAL_BUILD_TEST_REPORT.md. Le chemin du JAR actif de chaque fenêtre reste inconnu.

Le build final a été différé pour éviter de réécrire target/classes pendant que les applications les utilisent. Aucun mvn clean n’a été lancé.

## 10. Anomalies restantes et limites

| Élément | Classement | Impact |
|---|---|---|
| Télémétrie obsolète des six bus à 21:35 | ANOMALIE DE DONNÉES OBSERVÉE; cause NON DÉMONTRÉE | Empêche d’affirmer une continuité GPS individuelle |
| ACK de chaque bus après départ | NON VÉRIFIABLE | Trajets commerciaux non certifiés |
| Launcher: 3 tests en échec | NON VALIDÉ / restriction environnementale probable | Supervision réelle pas certifiée |
| Crash natif ActiveMQ en test privé | ANOMALIE TEST CONFIRMÉE; cause inconnue | Suite server complète non certifiable |
| Intégration CORBA/TCP loopback | ÉCHECS ENVIRONNEMENTAUX dans rapports | Tests de bout en bout à reprendre en environnement autorisé |
| ETA après départ / retards / terminus | NON VÉRIFIABLE | Scènes vidéo live non confirmées |
| JAR chargé en runtime | NON VÉRIFIABLE | Version réelle des fenêtres non attestée |
| Build/test final | NON EXÉCUTÉ | Aucun résultat frais de fin de mission |

## 11. État des services, processus et données

Aucun service n’a été arrêté, redémarré ou manipulé pendant cette mission. Aucune télémétrie/JMS n’a été injectée. Aucun fichier source, POM, IDL, configuration ou horaire n’a été modifié. Aucune donnée métier partagée n’a été changée.

Dernières preuves : capture Launcher antérieure affichant plusieurs services RUNNING · MANAGED; log serveur à 21:35 indiquant les six bus HORS_LIGNE; logs ActiveMQ avec connexions interrompues. Aucun inventaire de processus frais n’a été exécuté, et l’identité actuelle des processus n’est pas certifiée.

Aucun commit ou push n’a été réalisé.

## 12. Préparation à l’envoi et à la vidéo

**Le projet n’est pas encore certifié prêt à envoyer et à démontrer en direct.** Le critère académique officiel n’a pas été fourni; je ne peux pas conclure qu’une réserve interdit la remise selon le cours. Techniquement, l’état HORS_LIGNE des six bus et l’absence d’ACK individuels sont une réserve bloquante pour une démonstration revendiquant six trajets commerciaux live.

- **Le projet compile-t-il correctement avec Java 8 ?** Un packaging complet Java 8 est consigné dans F5W, et Java 8u202 est confirmé. Pas de build frais dans cette mission; compilation de l’état final : VALIDÉE AVEC RÉSERVES, non recontrôlée.
- **Est-il suffisamment validé pour être envoyé ?** VALIDATION INCOMPLÈTE. Sources/docs et artefacts existent, mais six bus, Launcher, crash JMS et build final n’ont pas de validation propre complète.
- **Est-il prêt pour une démonstration vidéo en direct ?** Le plan est prêt; le système n’est pas prêt à démontrer six trajets réels tant que les bus ne sont pas revenus en télémétrie fraîche et que chaque ACK/départ n’est pas vérifié.

## 13. Actions restantes

1. Reprendre F6-B après le départ réel à 06:00/06:15 Africa/Tunis le 6 décembre; relever chaque bus/course, ACK, position, phase et état final. Ne pas simuler le départ.
2. Si les six bus restent hors ligne, conserver logs/horaires/états et obtenir une autorisation précise avant toute action impliquant reprise ou interruption d’un service.
3. Reprendre tests Launcher/CORBA/TCP et reproduction JMS seulement dans un environnement qui autorise processus/socket, sans broker partagé et sans affaiblir la sécurité.
4. Dès que les applications n’utilisent plus les classes cible, effectuer tests/build/package sans mvn clean et enregistrer les résultats bruts/hash.
5. Compléter établissement/auteur/encadrant et vérifier le barème réel.
6. Tourner la vidéo uniquement après les preuves live correspondantes et choisir les captures de remise.

La session ne surveillera pas automatiquement les événements futurs. Reprendre la validation runtime lorsque l’utilisateur revient après la fenêtre de départ du 6 décembre et que les fenêtres/services peuvent être observés sans les manipuler.
