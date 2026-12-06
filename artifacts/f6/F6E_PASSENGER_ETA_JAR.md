# F6-E — Passenger Dashboard, ETA et JAR

**Date :** 5 décembre 2026  
**Résultat :** logique d’affichage ETA VALIDÉE par code et rapports de tests; comportement Passenger en trajet commercial NON VÉRIFIABLE en l’absence d’un départ observé. JAR actifs des fenêtres NON VÉRIFIABLES.

## Passenger : données et règles observées

Admin et Passenger ont montré les trois lignes, stations ordonnées et horaires planifiés. Le relevé Passenger antérieur affichait pour Ligne 1 les passages planifiés BUS-101 à 06:00 et BUS-102 à 06:15, avec ETA en direct indisponible avant le départ. Aucun relevé après départ n’est disponible dans cette mission.

Le code serveur :

- fournit les lignes, stations par ligne, bus par ligne, ETA et arrivées planifiées via PassengerService CORBA;
- n’ajoute pas d’ETA pour un bus qui attend son départ programmé à l’origine;
- ne calcule l’ETA que si le bus est en service/en retard, sa vitesse est positive et finie, la ligne/bus/course concorde, la station cible est celle attendue et la position GPS est sur le segment attendu;
- calcule la distance restante selon l’ordre des stations puis une durée arrondie vers le haut à partir de vitesse et géométrie de carte;
- pour une course non active, conserve les horaires planifiés et laisse ETA/status disponibles à false; les courses passées sont filtrées selon les règles de planning;
- rejette l’ETA côté Passenger si les identifiants ne concordent pas, si l’ETA est incohérente ou ancienne de plus d’une minute par rapport à l’heure estimée, ou si statut/données obligatoires sont absents.

L’alerte serveur et le statut HORS_LIGNE après 30 secondes de télémétrie obsolète empêchent l’ETA d’un bus hors ligne. L’ETA se fonde toutefois sur le dernier état du dépôt avant que le moniteur ne fasse la transition hors ligne; les sources ne montrent pas un contrôle d’âge indépendant dans `estimateScheduledMinutes`. La fraîcheur est donc bornée par la surveillance 30 s + intervalle de contrôle 5 s, et non validée par un test runtime durant cette mission.

Le retard est l’écart signé entre arrivée estimée et horaire planifié, uniquement si la course, bus, ligne et station correspondent et si une ETA exploitable existe. Sans ces données, Passenger montre « ETA unavailable » / « Delay unavailable » au lieu d’inventer une valeur. Les arrivées après départ, arrêts suivants et terminus n’ont pas été vérifiés en direct.

## JAR existants

Les six JAR sont présents sous les répertoires `target`. Leur empreinte complète se trouve dans le rapport d’audit précédent. Contrôle complémentaire en lecture seule : pour les classes suivantes, l’entrée du JAR est identique octet pour octet à la classe correspondante actuellement dans `target/classes` :

| Module / classe vérifiée | JAR modifié | Classe dans JAR | Hash JAR = classe target |
|---|---|---|---|
| clients / PassengerScheduledArrivalDisplay | 5 déc., 20:50:55 | Présente | Oui |
| simulator / SimulatorDashboardFrame | 5 déc., 19:12:15 | Présente | Oui |
| simulator / SimulatedBus | 5 déc., 19:12:15 | Présente | Oui |
| launcher / ProcessSupervisor | 5 déc., 20:50:58 | Présente | Oui |
| server / CityMoveIntegratedServer | 4 déc., 22:48:51 | Présente | Oui |
| common / TcpJsonCodec | 4 déc., 22:48:49 | Présente | Oui |

L’égalité vérifie les classes sélectionnées seulement, pas chaque fichier de toutes les entrées. Les dates de source de ces classes ne sont pas toutes les mêmes. **JAR réellement chargé par les processus ouverts : NON VÉRIFIABLE**; les restrictions d’inspection Windows n’autorisent pas à déduire le chemin actif des fichiers présents. La capture passée du Simulator a produit un NoClassDefFoundError lors d’une fermeture en 19:20, antérieur au serveur de cette session; le JAR actuellement présent contient les classes correspondantes, mais cela ne prouve pas ce que l’ancienne instance avait chargé.

Aucun package F6 n’a été exécuté : les applications sont ouvertes et le cycle Maven peut écrire sur les classes du workspace qu’elles utilisent. Les tests Passenger déjà consignés (42 tests ciblés du rapport précédent) étaient réussis, mais ne remplacent pas la vérification ETA live après un départ.

## Classement

- **VALIDÉ :** affichage planifié sans ETA inventée sur capture pré-départ; présence et identité de six classes choisies avec `target/classes`.
- **VALIDÉ AVEC RÉSERVES :** calcul ETA/retard par code/tests et filtrage hors ligne.
- **NON VÉRIFIABLE :** ETA/retard après départ, données fraîches bus par bus, dernier arrêt/terminus.
- **NON VÉRIFIABLE :** chemins et JAR réellement chargés par les processus ouverts.
- **NON EXÉCUTÉ :** package/test final F6.

