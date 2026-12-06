# F5T — Validation intégrée CityMove

**Projet :** `D:\Projects\CityMove`  
**Date de mission :** 5 décembre 2026 (Africa/Lagos)  
**Verdict : `DIAGNOSTIC INCOMPLET`

## 1. Conclusion de l’audit préalable

Le défaut source suivant est démontré dans `SimulatorDashboardFrame` : le constructeur appelle `loadBackendLines()` une seule fois. Si la lecture CORBA/Admin échoue, le callback fixe `scheduleOperationsAvailable=false`, efface `scheduledTripsByBus` et affiche un message de fallback. Aucun mécanisme de retry Admin n’est présent dans ce chemin; le timer d’interface à 500 ms ne fait que rafraîchir la vue. Dans cet état, `startSimulation()` prend la branche `launchSimulation(..., emptyMap())` et démarre sans courses planifiées. Le rechargement Admin avant départ n’a lieu que si le chargement initial a déjà établi `scheduleOperationsAvailable=true`.

Ainsi, **un échec de disponibilité CORBA lors du chargement initial peut laisser durablement cette instance sans courses planifiées et permettre un démarrage silencieux en fallback**. C’est une cause plausible et précise au niveau du code. Elle ne prouve pas que ce défaut s’est produit dans le Simulator partagé actuellement ouvert.

Quand Admin est disponible au chargement initial, `startSimulation()` relit bien `AdminService.listScheduledTrips()` avant de créer la flotte. Les courses valides sont filtrées par bus sélectionné et validées contre le profil d’itinéraire. Une erreur à cette seconde lecture empêche alors le lancement et affiche un message.

## 2. Plan Admin et correspondance des six courses

Le relevé CORBA Admin courant n’a pas pu être obtenu. L’observation fournie par l’utilisateur indique que Passenger Planning affichait vers 18:51 les six identifiants ci-dessous et signalait une lecture depuis le serveur. Cette capture n’est pas présente parmi les fichiers consultés dans le workspace; elle sert ici de contexte utilisateur et **ne constitue pas une vérification Admin indépendante ni une preuve du chargement Simulator**.

| Bus | TripId mentionné dans Passenger Planning | État de vérification F5T |
| --- | --- | --- |
| BUS-101 | `DEMO-L1-101` | Rapporté par l’utilisateur, non relu via CORBA |
| BUS-102 | `DEMO-L1-102` | Rapporté par l’utilisateur, non relu via CORBA |
| BUS-103 | `DEMO-L2-103` | Rapporté par l’utilisateur, non relu via CORBA |
| BUS-104 | `DEMO-L2-104` | Rapporté par l’utilisateur, non relu via CORBA |
| BUS-105 | `DEMO-L3-105` | Rapporté par l’utilisateur, non relu via CORBA |
| BUS-106 | `DEMO-L3-106` | Rapporté par l’utilisateur, non relu via CORBA |

Les snapshots F5G/F5H/F5K archivés associent historiquement ces IDs aux bus correspondants et aux lignes L1/L2/L3. Ils ne certifient ni les horaires courants ni le contenu Admin du 5 décembre à 18:51. L’état, les séquences d’arrêts et les conflits actuels restent non vérifiés.

## 3. Preuves Simulator, mouvement et TCP

Le journal Simulator local le plus récent connu, `artifacts/f5d_f5e/logs/simulator-1796491790258.log`, est vide. Il ne prouve aucun chargement Admin, aucun tripId en mémoire, aucune phase ou position. Le journal serveur correspondant, `artifacts/f5d_f5e/logs/server-1796491778076.log`, annonce `READY` à 18:30:09 et signale à ce démarrage l’absence de télémétrie récente pour chacun des six bus. Il ne consigne pas de positions ou d’ACK corrélés aux courses.

Ces journaux précèdent l’observation Passenger Planning rapportée vers 18:51 et ne représentent pas un relevé runtime actuel. Les événements synthétiques F5Q ne sont pas comptés comme événements de l’instance partagée.

| Bus | Course runtime chargée | Phase | Position/GPS en évolution | ACK TCP réel |
| --- | --- | --- | --- | --- |
| BUS-101 | Inconnue | Inconnue | Non prouvé | Non disponible |
| BUS-102 | Inconnue | Inconnue | Non prouvé | Non disponible |
| BUS-103 | Inconnue | Inconnue | Non prouvé | Non disponible |
| BUS-104 | Inconnue | Inconnue | Non prouvé | Non disponible |
| BUS-105 | Inconnue | Inconnue | Non prouvé | Non disponible |
| BUS-106 | Inconnue | Inconnue | Non prouvé | Non disponible |

Le code de `BusFleetSimulator` ne traite un pas planifié comme acquitté qu’après une réponse TCP de succès; il commit alors le pas et émet l’événement ACK. Un test unitaire ou une télémétrie synthétique ne démontrerait pas l’acceptation TCP par le serveur partagé. Aucune télémétrie n’a été envoyée dans cette mission.

## 4. Ordonnanceur et comportement des courses

`SimulatedBus.advanceScheduled()` compare l’horloge murale (`System.currentTimeMillis()`) à `departureAtMillis`. Après le départ et jusqu’à `departureAtMillis + 5 000 ms`, le bus peut passer de WAITING à ACTIVE et émettre `COURSE_STARTED`. Si le traitement arrive plus de cinq secondes après l’heure prévue et que le bus n’est pas déjà ACTIVE, le Simulator émet `COURSE_MISSED`, avance l’index de course et conserve les horaires. Les courseId et événements du runtime courant ne sont pas visibles dans les traces disponibles.

## 5. Processus et actions de sécurité

Les tentatives antérieures documentées dans F5S ont été refusées par la restriction Windows/CIM (`CIM resource unavailable`). Aucun inventaire récent et autoritatif ne permet donc d’établir que la fenêtre Simulator correspond à un processus `MANAGED`, ni d’en vérifier le PID/identité. Conformément à la protection Launcher `REFUSED_UNVERIFIED`, aucun arrêt ni redémarrage du Simulator n’a été tenté.

Aucun service partagé n’a été redémarré ou arrêté; aucun « Start All », message JMS ou trafic TCP n’a été émis. Aucun planning, horaire, contrat ou source n’a été modifié.

## 6. Décision et correction minimale proposée

La cause logicielle à corriger si l’instance est confirmée dans cet état est la récupération absente après l’échec de lecture Admin initial, combinée au démarrage silencieux avec un planning vide. Correction minimale proposée, à examiner avant toute modification :

1. réessayer le chargement Admin après que CORBA devient disponible et avant le lancement;
2. rendre l’état du planning explicite : chargé, absent ou indisponible;
3. si l’accès Admin est indisponible, empêcher un démarrage silencieux lorsque des courses planifiées sont attendues; préserver un mode local sans planning uniquement s’il est explicitement choisi et clairement signalé.

Cette proposition ne modifie ni les horaires ni les règles de départ ou les protocoles. Elle n’a **pas** été appliquée dans F5T. Le présent diagnostic n’ayant pas prouvé que l’instance partagée a subi l’échec initial, aucune correction n’a été apportée.

## 7. Tests, packaging et limites

Aucun test ciblé ni packaging n’a été exécuté dans F5T : aucune modification de code n’a été faite et la priorité demandée était la preuve de fonctionnement partagé avant intervention. Les validations CORBA Admin, chargement réel du Simulator, JMS, phases des six bus, coordonnées mouvantes, ACK TCP, vues Control Center/Passenger/ETA et gestion MANAGED du Launcher restent non confirmées. Aucun `mvn clean`, commit ou push n’a été effectué.

Pour reprendre la validation fonctionnelle, il faudra un accès autorisé permettant de lire l’état courant et d’observer Simulator, ainsi qu’une vérification d’identité du processus compatible avec la protection Windows. En l’absence de cette preuve, ne pas redémarrer le processus partagé.

## 8. Verdict

Le défaut de reprise après échec CORBA initial est démontré dans le code, mais l’état réel du Simulator partagé, son plan chargé, le mouvement GPS et les ACK TCP ne sont pas vérifiables avec les preuves disponibles. Aucune correction ni action sur les processus n’a été réalisée.

**Verdict final : `DIAGNOSTIC INCOMPLET`.**
