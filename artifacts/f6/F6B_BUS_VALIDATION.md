# F6-B — Validation des six bus (préparation et attente du départ)

**Projet :** `D:\Projects\CityMove`  
**Date/heure de relevé :** 5 décembre 2026, 21:42 Africa/Lagos (20:42 UTC)  
**Fuseau planning :** Africa/Tunis (UTC+1 à cette date)  
**Périmètre effectué :** vérifications non intrusives et préparation. Aucun départ commercial n’a été observé; aucune fenêtre n’a été réveillée/manipulée, aucun service n’a été redémarré, aucun message n’a été injecté, aucun test ni source n’a été modifié.

## Résultat de phase

**Statut F6-B : EN ATTENTE DE L’HORAIRE — départs non encore atteints. Validation commerciale des six bus : NON VÉRIFIABLE.**

Les heures chargées précédemment dans Admin sont le 6 décembre 2026 à 06:00/06:15 Africa/Tunis. La source `DataSeeder.seedDemonstrationTrips` planifie le prochain service à 06:00 et affecte les courses suivantes à 06:15. La capture Admin de 21:30 du 5 décembre montrait les six courses pour le 6 décembre. À l’heure de ce rapport, le premier départ est dans environ **8 h 17** (05:00 UTC le 6 décembre). La règle de grâce de cinq secondes est définie à 5 000 ms dans `ScheduledTripPlan.START_GRACE_MILLIS`; elle n’a pas été modifiée ou testée en runtime pendant cette phase.

## État initial des composants — dernières preuves disponibles

- Capture Launcher de 21:28 : ActiveMQ, ORBD, Integrated Server et Simulator apparaissaient RUNNING · MANAGED. Il s’agit du dernier état visuel connu; je n’ai pas ramené les fenêtres au premier plan pour les actualiser.
- Journal Server `artifacts/f5d_f5e/logs/server-1796500710854.log` : indique `READY CORBA host=localhost namingPort=1050 TCP port=9090 JMS=tcp://localhost:61616`.
- Le même journal indique, à **21:35:21**, un avertissement de télémétrie devenue obsolète pour chacun des six bus. Dans le code, cet avertissement est émis quand le moniteur marque un bus HORS_LIGNE si son dernier `lastUpdated` dépasse le délai. Le délai configuré est 30 secondes, vérifié toutes les 5 secondes.
- Simulator affiché à 21:29 : Simulation running, TCP connected, Telemetry transmitting, 6/6 bus sélectionnés, 6 courses chargées, compteur global 10 068, dernière position globale envoyée 21:29:28. C’est une capture antérieure à l’avertissement Server; le compteur global ne prouve pas la réception des six bus.
- Les fichiers Launcher de logs Simulator disponibles sont vides; ils ne fournissent pas d’ACK corrélé par bus.
- Le journal ActiveMQ contient des erreurs de connexions TCP interrompues. Ce constat ne permet pas d’identifier pourquoi les télémétries des six bus sont devenues obsolètes.

**Anomalie opérationnelle à résoudre/qualifier avant d’attendre un départ fonctionnel :** le serveur a déclaré les six bus sans télémétrie récente à 21:35:21. La cause n’est pas démontrée. Je ne déduis ni arrêt du Simulator, ni panne TCP, ni panne du broker à partir de ces seuls messages. Aucune action de redémarrage ou de reprise n’a été effectuée.

## Horaires et affectations chargés

| Bus | Course | Ligne | Départ observé dans Admin | État de course au relevé |
|---|---|---|---|---|
| BUS-101 | DEMO-L1-101 | L1 | 6 déc. 2026, 06:00 | Horaire futur; départ non atteint |
| BUS-103 | DEMO-L2-103 | L2 | 6 déc. 2026, 06:00 | Horaire futur; départ non atteint |
| BUS-105 | DEMO-L3-105 | L3 | 6 déc. 2026, 06:00 | Horaire futur; départ non atteint |
| BUS-102 | DEMO-L1-102 | L1 | 6 déc. 2026, 06:15 | Horaire futur; départ non atteint |
| BUS-104 | DEMO-L2-104 | L2 | 6 déc. 2026, 06:15 | Horaire futur; départ non atteint |
| BUS-106 | DEMO-L3-106 | L3 | 6 déc. 2026, 06:15 | Horaire futur; départ non atteint |

La fenêtre Admin affichait le fuseau Africa/Tunis. Les courses ci-dessus correspondent aux lignes de source `DataSeeder` et au relevé planning précédent. Je n’ai pas rafraîchi les vues ouvertes; la permanence de ces données au moment du prochain départ reste à recontrôler sans modifier les données.

## Preuves par bus

| Bus | Course | Départ prévu | Transition ACTIVE | ACK TCP individuel | Position évolutive | Trajet commercial |
|---|---|---|---|---|---|---|
| BUS-101 | DEMO-L1-101 | 6 déc., 06:00 | NON VÉRIFIABLE — horaire futur | NON VÉRIFIABLE — pas de capture corrélée | NON VÉRIFIABLE pour l’instant; ancienne capture WAITING à (120,520) | NON VÉRIFIABLE — aucun départ atteint |
| BUS-102 | DEMO-L1-102 | 6 déc., 06:15 | NON VÉRIFIABLE — horaire futur | NON VÉRIFIABLE — pas de capture corrélée | Anciennes captures de repositionnement; mouvement commercial non établi | NON VÉRIFIABLE — aucun départ atteint |
| BUS-103 | DEMO-L2-103 | 6 déc., 06:00 | NON VÉRIFIABLE — horaire futur | NON VÉRIFIABLE — pas de capture corrélée | NON VÉRIFIABLE pour l’instant; ancienne capture WAITING à (150,180) | NON VÉRIFIABLE — aucun départ atteint |
| BUS-104 | DEMO-L2-104 | 6 déc., 06:15 | NON VÉRIFIABLE — horaire futur | NON VÉRIFIABLE — pas de capture corrélée | Anciennes captures de repositionnement; capture de 21:29 WAITING à l’origine (150,180) | NON VÉRIFIABLE — aucun départ atteint |
| BUS-105 | DEMO-L3-105 | 6 déc., 06:00 | NON VÉRIFIABLE — horaire futur | NON VÉRIFIABLE — pas de capture corrélée | NON VÉRIFIABLE pour l’instant; ancienne capture WAITING à (220,620) | NON VÉRIFIABLE — aucun départ atteint |
| BUS-106 | DEMO-L3-106 | 6 déc., 06:15 | NON VÉRIFIABLE — horaire futur | NON VÉRIFIABLE — pas de capture corrélée | Anciennes captures de repositionnement; mouvement commercial non établi | NON VÉRIFIABLE — aucun départ atteint |

Aucune ligne n’est marquée PASS. `Active` dans les cartes indique le statut de service `EN_SERVICE`, pas une preuve de trajet commercial. Les repositionnements observés historiquement sont exclus de la validation de course.

## Préparation non intrusive pour la fenêtre de départ

Au prochain relevé après 05:00 UTC le 6 décembre, utiliser uniquement les interfaces déjà ouvertes et les journaux déjà configurés, sans relancer les composants :

1. Vérifier que les six courses et affectations affichées sont toujours celles du tableau et noter l’heure/fuseau.
2. Pour chaque bus, relever avant et après départ le `busId`, `tripId`, phase, coordonnées, station cible, horodatage et dernière télémétrie.
3. Capturer un événement `COURSE_STARTED` et un ACK TCP positif contenant/corrélé au même bus et à la même course; suivre ensuite au moins deux positions distinctes avec `SCHEDULED_TRIP`.
4. Vérifier qu’aucun bus n’est simplement en `REPOSITIONING`; documenter explicitement `COURSE_MISSED` si le serveur l’émet après sa fenêtre de grâce.
5. Continuer jusqu’à un arrêt ou terminus observable pour valider la fin de course; ne pas forcer une transition.
6. Si les bus restent HORS_LIGNE ou que le Simulator ne transmet plus, ne pas redémarrer ni modifier les données : conserver heure/logs/états et demander l’autorisation adaptée avant toute action qui interromprait un service.

**Préparation terminée; validation runtime suspendue en attendant l’événement horaire.** La phase F6-C et les phases suivantes ne sont pas commencées, conformément à l’ordre imposé par la mission.

## Addendum — mise à jour du diagnostic GPS (5 décembre, 21:35)

Le journal `artifacts/f5d_f5e/logs/server-1796500710854.log` marque les six BUS-101 à BUS-106 sans télémétrie récente à 21:35:21.586. Le moniteur configuré à 30 s / vérification 5 s a donc fait passer leur statut serveur à HORS_LIGNE. La capture Simulator à 21:29 (10 068 messages globaux) est antérieure et ne prouve pas la réception de chaque bus. Aucun ACK corrélé, trame reçue ou cause racine n’est conservé; la validation commerciale reste NON VÉRIFIABLE avant les départs du 6 décembre. Voir `F6_FINAL_GPS_DIAGNOSTIC.md`.
