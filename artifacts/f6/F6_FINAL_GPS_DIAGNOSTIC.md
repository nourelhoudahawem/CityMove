# F6 — Diagnostic final de l’anomalie GPS

**Projet :** `D:\Projects\CityMove`  
**Fenêtre examinée :** 5 décembre 2026, environ 21:29–21:36 (Africa/Lagos, UTC+1)  
**Méthode :** lecture seule des logs présents, sources de validation et captures UI antérieures. Aucun service/processus/fenêtre n’a été manipulé; aucun test ou message n’a été émis.

## Conclusion

**Cause racine : NON DÉMONTRÉE.** Le serveur a constaté que les horodatages de télémétrie des six bus étaient devenus obsolètes et les a marqués hors ligne à 21:35:21. Le Simulator affichait encore `TCP connected` et `Telemetry transmitting` à 21:29:28, mais les journaux conservés ne comprennent ni trames réseau ni ACK corrélés permettant de dire si les messages suivants ont été envoyés, reçus, rejetés ou perdus.

La preuve démontre une **perte de fraîcheur des données sur les six bus**. Elle ne démontre pas un défaut GPS du code, un arrêt du Simulator, une panne du serveur ou un défaut ActiveMQ.

## Chronologie des éléments vérifiables

| Heure (Lagos) | Source | Observation |
|---|---|---|
| 20:59:01 | `server-1796500710854.log` | Serveur annonce `READY CORBA host=localhost namingPort=1050 TCP port=9090 JMS=tcp://localhost:61616`. Au premier contrôle, les six bus sont sans télémétrie récente. |
| 21:29:28 | Capture Simulator du relevé F6 précédent | `Simulation running`, `TCP connected`, `Telemetry transmitting`, 6/6 bus, 6 courses, compteur global 10 068 et dernière position globale envoyée à 21:29:28. Le bus focalisé BUS-104 affichait WAITING à l’origine. |
| 21:35:21.586 | `server-1796500710854.log` | Le moniteur signale successivement BUS-101, BUS-102, BUS-103, BUS-104, BUS-105 et BUS-106 sans télémétrie récente. |
| Après 21:35 | Même journal | Aucun ACK, erreur TCP ou reprise individuelle n’est consigné dans le fichier. |

La configuration source du moniteur est un timeout de 30 000 ms et un intervalle de contrôle de 5 000 ms. `NetworkRepository.markBusOfflineIfStale` modifie effectivement le statut en HORS_LIGNE lorsqu’un bus a dépassé la limite et n’est pas déjà hors ligne. Les avertissements sont donc des transitions d’état serveur, et non seulement un indicateur cosmétique de l’interface.

## Couverture des journaux

- Le journal Server prouve le démarrage CORBA/TCP/JMS et les transitions HORS_LIGNE. Il ne journalise pas les ACK de chaque trame TCP.
- `TcpTelemetryServer` ne consigne pas les ACK positifs; son gestionnaire ignore les `IOException` de déconnexion/timeout afin qu’un client ne bloque pas les autres. Un rejet protocolaire retourne une réponse d’erreur, mais aucune trace de cette réponse n’est présente ici.
- Le log Simulator le plus récent géré par Launcher est vide. Le log Simulator non vide le plus proche date de 19:20 et contient un ancien `NoClassDefFoundError: SimulatorDashboardFrame$4` pendant un événement windowClosing. Il précède le serveur et la session examinés; **ce n’est pas une preuve de la cause à 21:35**.
- Les écrans à 21:29 montrent seulement un compteur global et l’état de connexion client; ils ne permettent pas de savoir quel `busId` a obtenu quel ACK après cette heure.

## Analyse par bus

Pour les six identifiants, le même état serveur est prouvé : télémétrie jugée obsolète à 21:35:21 et transition vers HORS_LIGNE. Aucun ACK positif/négatif par bus n’est disponible dans les journaux. L’affichage global du Simulator ne peut pas compléter ces colonnes.

| Bus | Dernier état individuel antérieur connu | Dernière transition serveur prouvée | ACK corrélé autour de 21:29–21:36 | Cause déterminée |
|---|---|---|---|---|
| BUS-101 | WAITING historique à l’origine | HORS_LIGNE, 21:35:21 | NON VÉRIFIABLE | NON DÉMONTRÉE |
| BUS-102 | REPOSITIONING historique | HORS_LIGNE, 21:35:21 | NON VÉRIFIABLE | NON DÉMONTRÉE |
| BUS-103 | WAITING historique à l’origine | HORS_LIGNE, 21:35:21 | NON VÉRIFIABLE | NON DÉMONTRÉE |
| BUS-104 | WAITING à l’origine sur capture 21:29 | HORS_LIGNE, 21:35:21 | NON VÉRIFIABLE | NON DÉMONTRÉE |
| BUS-105 | WAITING historique à l’origine | HORS_LIGNE, 21:35:21 | NON VÉRIFIABLE | NON DÉMONTRÉE |
| BUS-106 | REPOSITIONING historique | HORS_LIGNE, 21:35:21 | NON VÉRIFIABLE | NON DÉMONTRÉE |

## Hypothèses laissées ouvertes

Les indices ne départagent pas :

1. le client Simulator a cessé ou ralenti ses envois après l’écran à 21:29;
2. la connexion TCP a été coupée ou les envois n’ont plus atteint le serveur;
3. le serveur a reçu des trames mais les a refusées (par exemple timestamp ancien ou relation ligne/station invalide);
4. un décalage entre fenêtre/processus et classes/JAR chargées affecte la télémétrie.

Le message ActiveMQ séparé `Transport Connection ... Software caused connection abort` concerne la couche JMS. Aucune preuve ne relie ces déconnexions JMS aux entrées TCP GPS, qui utilisent un autre port/protocole.

## Classement et suite sûre

- **VALIDÉ :** le serveur a marqué les six bus HORS_LIGNE pour télémétrie obsolète à 21:35:21.
- **VALIDÉ AVEC RÉSERVES :** Simulator apparaissait connecté/transmetteur à 21:29, mais il s’agit d’une capture antérieure et globale.
- **NON VÉRIFIABLE :** dernière trame, réponse ACK/ERROR et cause de perte pour chaque bus.
- **NON VALIDÉ :** départ commercial du 6 décembre, transition ACTIVE, progression et terminus; départs encore futurs au moment des observations.

Aucune correction n’est appliquée. Pour trancher, au prochain créneau autorisé, capturer simultanément par bus `busId`, `tripId`, timestamp de trame, réponse ACK/ERROR du serveur, coordonnées avant/après, mode `SCHEDULED_TRIP`/REPOSITIONING et statut Control. Si le problème persiste, conserver ces éléments et demander l’autorisation avant toute action de redémarrage ou de modification de données.
