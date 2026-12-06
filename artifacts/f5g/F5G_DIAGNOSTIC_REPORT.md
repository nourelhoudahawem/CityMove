# F5G — Diagnostic ciblé des BUS-101, BUS-103 et BUS-105

**Projet :** `D:\Projects\CityMove`  
**Date du contrôle :** 4 décembre 2026, 22:01 WAT (UTC+01:00)  
**Périmètre :** diagnostic en lecture seule. Aucun code, fichier métier, configuration ou horaire modifié; aucun message TCP/JMS émis; aucune action sur le Simulator ou les processus.

## Conclusion

Le signalement actuel est une anomalie à expliquer : selon l’observation de l’utilisateur, BUS-102/104/106 progressent tandis que BUS-101/103/105 restent immobiles et affichent « - » dans le champ État. Je n’ai pas pu relire les enregistrements live du serveur : la sonde CORBA vers `localhost:1050` échoue sur `java.net.SocketException: Permission denied: connect`; CIM et les sockets Windows sont refusés; le contenu des fenêtres n’a pas été capturé correctement. **La cause exacte dans l’environnement partagé n’est donc pas démontrable avec les accès présents.** Je ne conclus pas que l’attente est normale.

Les dernières données CORBA archivées disponibles sont celles du 4 décembre vers 12:17 WAT, pas l’état courant. Elles montrent déjà le contraste indiqué : les impairs sont immobiles à l’origine alors que les pairs se déplacent, avec des timestamps récents pour les six bus. À cet instant, les six courses de démonstration étaient datées du 5 décembre, 06:00 pour les impairs et 06:15 pour les pairs. Cela rend une attente planifiée plausible pour cet échantillon, mais ne prouve pas que l’état observé à 22:01 a la même cause.

## Données bus — dernière preuve serveur archivée

Source : `artifacts/f5_stabilization_2quater/live-observation.txt`, échantillon 4 de `2026-12-04T12:17:21.542+01:00` (capturé à 12:17:21.811). Les valeurs ci-dessous sont **historiques, non relues en live pendant F5G**. Les échantillons 1 à 4 sont espacés d’environ 18–20 secondes.

| Bus | Ligne | Statut CORBA archivé | Position à 12:17:21 | Cible rapportée | `lastUpdated` archivé | Mouvement dans les 4 échantillons | Course / départ archivé |
|---|---|---|---:|---|---|---|---|
| BUS-101 | L1 | EN_SERVICE | (120.0, 520.0) | ST-2 | 12:17:21.657 | Non; coordonnées fixes | DEMO-L1-101, 5 déc. 06:00 |
| BUS-102 | L1 | EN_SERVICE | (566.73, 244.86) | ST-3 | 12:17:21.659 | Oui; coordonnées progressives | DEMO-L1-102, 5 déc. 06:15 |
| BUS-103 | L2 | EN_SERVICE | (150.0, 180.0) | ST-10 | 12:17:21.657 | Non; coordonnées fixes | DEMO-L2-103, 5 déc. 06:00 |
| BUS-104 | L2 | EN_SERVICE | (652.75, 508.54) | ST-7 | 12:17:21.657 | Oui; coordonnées progressives | DEMO-L2-104, 5 déc. 06:15 |
| BUS-105 | L3 | EN_SERVICE | (220.0, 620.0) | ST-2 | 12:17:21.657 | Non; coordonnées fixes | DEMO-L3-105, 5 déc. 06:00 |
| BUS-106 | L3 | EN_SERVICE | (806.19, 354.47) | ST-12 | 12:17:21.659 | Oui; coordonnées progressives | DEMO-L3-106, 5 déc. 06:15 |

Les timestamps progressaient pour les six bus dans ces échantillons. Cela établit que le serveur recevait des mises à jour pour les trois impairs à ce moment-là, mais ne permet pas de distinguer un heartbeat sans mouvement d’une télémétrie de progression. La capture n’archive ni vitesse ni ACK individuels. Le snapshot pré-redémarrage de 12:02 indique des vitesses configurées de 30, 33, 36, 30, 33 et 36 km/h pour BUS-101..106; elles ne sont pas une mesure à 12:17 ni une preuve de vitesse de déplacement.

## Horaires et logique de mouvement

Les preuves archivées (`pre-restart-snapshot.txt`, `live-observation.txt`) indiquent :

- BUS-101, BUS-103, BUS-105 ont un départ de course à 06:00 le 5 décembre 2026; leurs positions étaient celles des stations d’origine ST-1, ST-5 et ST-9.
- BUS-102, BUS-104, BUS-106 ont un départ à 06:15 le 5 décembre; les profils de simulation historiques les plaçaient initialement à un index de ligne différent, ce qui leur permettait d’effectuer un repositionnement avant la course.
- Les sources montrent que `SimulatedBus.advanceScheduled()` attend avant l’heure de départ et que `BusFleetSimulator` ne valide un déplacement qu’après ACK TCP positif. Le parcours cyclique sans course planifiée est différent du parcours d’une course assignée.

C’est une explication étayée de l’écart observé dans l’échantillon ancien, pas une cause confirmée de la situation courante. À 22:01, les horaires originaux du 5 décembre à 06:00/06:15 restent à venir selon l’horloge du poste, mais l’état live des affectations, de la phase du Simulator et des ACK n’a pas pu être relu.

## TCP, Simulator et journaux disponibles

- Les journaux historiques du serveur `server-1796407271617.log` datés de 19:01:42 signalent « Aucune telemetrie recente » pour les six bus au lancement observé. Ils ne contiennent pas de lignes de télémétrie reçue, d’ACK ou de rejet individualisées.
- Le dernier journal Simulator correspondant (`simulator-1796407281418.log`) est vide (0 octet). Un log vide n’établit ni que le moteur est actif, ni qu’il est inactif.
- Les journaux plus anciens du serveur indiquent une absence de télémétrie à 12:10 puis des avertissements à 13:37 pour les six bus. Les observations CORBA 12:16–12:17 sont postérieures et montrent des timestamps progressifs; ces épisodes ne démontrent pas le flux actuel.
- Aucun journal disponible ne permet de comparer des ACK/rejets TCP par bus pour l’état signalé maintenant. Aucun envoi de télémétrie n’a été effectué.
- L’interrogation PowerShell `Get-CimInstance Win32_Process` et `Get-NetTCPConnection` a échoué : ressource CIM non disponible/refusée pour le client. Les ports et propriétaires de sockets ne sont donc pas vérifiés à 22:01.

## CORBA — résultat de la tentative live

La classe déjà existante `artifacts/f5_stabilization_2quater/LiveCorbaProbe.java` a été exécutée une fois avec le JDK 8. Elle initialise un client ORB et appelle le Naming Service sur `localhost:1050`, puis seulement des opérations de lecture (`listAllBuses`, courses, ETA, alertes). Elle s’est arrêtée avant toute lecture avec :

`java.net.SocketException: Permission denied: connect` (port 1050).

Aucun enregistrement live, statut, position, vitesse, station cible ou timestamp n’a donc été obtenu par F5G. Je n’ai pas demandé d’élévation ni essayé une autre voie réseau pour contourner le refus. La preuve CORBA ancienne atteste six bus et trois bindings à 12:17, mais ne décrit pas l’état actuel.

## Interfaces et origine possible du « - »

L’inventaire des fenêtres via l’API UI read-only a retourné Passenger, Control Center, Bus Simulator, CityMove Launcher et « CityMove | Scheduled Trips » (Administration). Le contenu accessible ne contenait que les titres et commandes standard de fenêtre; les captures Passenger et Control Center ont montré l’écran Codex, pas la fenêtre CityMove ciblée. La fenêtre Scheduled Trips était minimisée. Je n’ai activé ni cliqué aucune fenêtre. Il n’est donc pas possible d’établir visuellement dans laquelle des trois interfaces le tiret apparaît en premier, ni de comparer leurs six lignes actuellement.

L’inspection statique permet seulement de circonscrire les rendus possibles :

- Administration et Control Center alimentent leur table avec les `BusDTO.status`; leurs renderers affichent une valeur d’indisponibilité (`—`) si le statut reçu est nul, ou un état hors ligne selon le renderer.
- Passenger distingue les arrivées planifiées sans ETA live et affiche un statut/ETA indisponible selon les indicateurs `etaAvailable` et `statusAvailable`; son rendu d’arrivée utilise normalement « Unavailable », pas un tiret comme statut bus.
- Dans le tableau de flotte du Simulator, `SimulatorDashboardFrame` affiche `—` si le statut serveur n’est pas dans la map de bus chargée ou si l’énumération reçue est nulle/inconnue. Le mapping serveur `CorbaDtoMapper.toDto` convertit toutefois un état métier nul en `HORS_LIGNE`.

Ces chemins rendent possible une valeur de fallback côté UI ou un problème de données reçues; ils ne prouvent pas que l’un d’eux cause les tirets observés. Le champ exact et la première couche fautive restent inconnus sans lecture synchronisée de l’écran et du DTO CORBA.

## Diagnostic différentiel

| Couche | Ce qui est confirmé | Ce qui reste à établir |
|---|---|---|
| Données serveur/CORBA | À 12:17, les six statuts étaient EN_SERVICE; les impairs restaient aux coordonnées initiales; timestamps récents | DTO actuel des six bus, présence/nulllité de status, vitesse, cible et fraîcheur |
| Horaires / Simulator | Les courses archivées sont futures à l’échantillon; logique de départ conditionnelle à l’heure existe | Phase actuelle de chacun des bus, plan courant, moteur actif et prochaine échéance de traitement |
| TCP | Les logs ont des alertes historiques d’absence de télémétrie pour les six bus | Connexion actuelle, ACK/rejets et dernière télémétrie par identifiant |
| Administration / Control / Passenger | Les chemins de lecture et de rendu sont identifiés statiquement | Valeurs actuellement vues et emplacement de la première divergence |

**Cause exacte : non démontrable.** La différence de mouvement historique est cohérente avec une attente planifiée des trois bus déjà à leur station d’origine et un repositionnement des trois autres. Le tiret actuel n’est pas expliqué par cette seule logique horaire et doit rester une anomalie distincte jusqu’à preuve du DTO et du renderer fautif.

## Composants probablement concernés et correction minimale proposée (non appliquée)

1. **Simulator / phase des courses :** comparer pour chaque ID `phase`, course associée, heure prévue, position et dernier ACK; ne pas accélérer les horaires réels.
2. **Transport et serveur :** obtenir pour chaque bus le dernier message reçu/horodatage et la réponse TCP correspondante, puis relire immédiatement le snapshot CORBA. Le journal courant disponible ne fournit pas cette granularité.
3. **Affichage :** retrouver le champ exact qui montre `-`, comparer sa valeur brute `BusStatus` au texte rendu. Si le DTO brut contient un statut reconnu, corriger uniquement le formatter/référentiel concerné; si le statut manque dès la réponse serveur, remonter au mapper/repository; si aucun ACK n’arrive, traiter d’abord la chaîne Simulator→TCP. Aucune correction ne doit être faite avant d’établir cette première divergence.

**Correction proposée maintenant : aucune.** Elle serait spéculative sans données live. Cette mission n’autorise qu’un diagnostic read-only.

## Opérations et fichiers

- **Rapport écrit :** `artifacts/f5g/F5G_DIAGNOSTIC_REPORT.md`.
- **Aucun autre fichier modifié.** Les sources, POM, IDL, configuration, horaires et données métier sont inchangés.
- Aucun processus/service démarré, arrêté, redémarré ou tué. Aucun Start, Pause, Stop, Start All, message JMS ou télémétrie de test. Aucun `mvn clean`.

**Résultat F5G : diagnostic incomplet pour la situation live; anomalie signalée, cause exacte non validée.** Pour terminer la localisation, il faut que les permissions normales autorisent la lecture CORBA/processus/ports et la capture du contenu des fenêtres existantes; en cas de nouveaux refus, ils doivent être résolus par l’environnement utilisateur, sans contournement par l’agent.
