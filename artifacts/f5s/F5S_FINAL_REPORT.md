# F5S — Vérification du planning Admin et Simulator

**Projet :** `D:\Projects\CityMove`  
**Date :** 5 décembre 2026 (Africa/Lagos, UTC+01:00)  
**Verdict : `DIAGNOSTIC INCOMPLET`**

## 1. Résumé exécutif

F5S n’a pas pu lire `AdminService.listScheduledTrips()` dans l’instance actuelle : aucun accès CORBA autorisé et déjà disponible n’était établi. Les rapports précédents indiquent que la connexion CORBA de diagnostic avait reçu `Permission denied: connect`; F5S n’a pas retenté l’accès ni contourné cette limite. Il est donc impossible de confirmer les tripId, horaires, séquences d’arrêts ou conflits qui sont réellement dans Admin aujourd’hui.

Le plan chargé en mémoire par Simulator est lui aussi inconnu. Le journal Simulator le plus récent du workspace est vide; il n’indique ni chargement réussi, ni liste de courses, ni plan fallback. F5Q n’a pas modifié le serveur : son harnais a utilisé un nouveau `NetworkRepository` en mémoire et uniquement des identifiants `F5Q-*`.

Une trace serveur de 18:30 le 5 décembre annonce `READY` puis une télémétrie récente absente pour les six bus. Le code d’un démarrage neuf construit un dépôt en mémoire puis appelle `DataSeeder.seedIfEmpty()`. À cette heure, cette fonction choisirait le service du 6 décembre à 06:00 Africa/Tunis. **C’est une conséquence du code appliqué conditionnellement à cette trace, pas une lecture du planning Admin.** La trace ne prouve ni les six DTO seedés ni leur chargement par Simulator.

## 2. État réel du planning Admin

| Vérification demandée | Résultat F5S |
| --- | --- |
| `AdminService.listScheduledTrips()` | Non lu : accès CORBA autorisé non disponible dans ce contexte; les tentatives de diagnostic antérieures étaient refusées par Windows. |
| Courses du 5 décembre | Présentes dans les snapshots historiques F5G/F5H/F5K sous les IDs `DEMO-*`; aucune preuve qu’elles sont encore dans le dépôt courant. |
| Courses du 6 décembre | Non confirmées. Le démarrage serveur consigné vers 18:30 pourrait les avoir seedées si cette trace est celle de l’instance à vérifier. |
| Affectations futures actuelles par bus | Non vérifiées. |
| Séquence et heures de chaque arrêt actuelles | Non vérifiées. |
| État de course exposé par Admin | Non disponible sans DTO courant; la structure source de `ScheduledTripDTO` contient tripId, busId, lineId, departureAtEpochMillis et stops, sans état runtime de course. |
| Conflits d’affectation actuels | Non vérifiables sans la liste Admin complète. Le repository rejette le chevauchement temporel de deux trips affectés au même bus. |

Les anciens diagnostics attribuaient les courses suivantes au 5 décembre, avec des séquences cohérentes avec les lignes connues. Ils sont présentés comme **historique uniquement** :

| Bus | Dernier tripId archivé | Ligne / séquence archivée | Départ archivé |
| --- | --- | --- | --- |
| BUS-101 | `DEMO-L1-101` | L1 : ST-1 → ST-2 → ST-8 → ST-3 → ST-4 | 5 déc. 06:00 |
| BUS-102 | `DEMO-L1-102` | L1 : ST-1 → ST-2 → ST-8 → ST-3 → ST-4 | 5 déc. 06:15 |
| BUS-103 | `DEMO-L2-103` | L2 : ST-5 → ST-10 → ST-2 → ST-6 → ST-7 | 5 déc. 06:00 |
| BUS-104 | `DEMO-L2-104` | L2 : ST-5 → ST-10 → ST-2 → ST-6 → ST-7 | 5 déc. 06:15 |
| BUS-105 | `DEMO-L3-105` | L3 : ST-9 → ST-2 → ST-11 → ST-12 | 5 déc. 06:00 |
| BUS-106 | `DEMO-L3-106` | L3 : ST-9 → ST-2 → ST-11 → ST-12 | 5 déc. 06:15 |

Les horaires d’arrêts historiques ajoutaient cinq minutes par arrêt après le départ. Aucun de ces horaires ne doit être réutilisé comme état Admin courant sans relecture.

## 3. Plan chargé par Simulator

### Ce que montrent les preuves locales

- `artifacts/f5d_f5e/logs/simulator-1796491790258.log`, créé le 5 décembre à 18:29:50, fait 0 octet. Les fichiers Simulator précédents les plus récents sont des traces de fixture `fixture-ready`/`fixture-stopped`, ou des journaux vides. Aucun ne contient les IDs `DEMO-*`, le résultat Admin ou les événements du plan courant.
- Le log serveur `artifacts/f5d_f5e/logs/server-1796491778076.log` annonce `READY` à 18:30:09, puis le monitor écrit « Aucune telemetrie recente » pour BUS-101 à BUS-106. Il ne contient aucune course, position, dernière trame, réponse TCP ou ACK corrélé.
- L’ordre des fichiers Simulator (18:29:50) et serveur `READY` (18:30:09) ne prouve pas l’ordre des requêtes Admin ni leur réussite. Aucun PID ou résultat du chargement initial n’est présent.
- F5Q a produit les IDs synthétiques `F5Q-*` dans `artifacts/f5q/isolated/F5Q_REPRODUCTION.log`; il n’a pas appelé CORBA et ne peut donc pas être considéré comme un changement ou rechargement du plan partagé.

### Ce que fait le code

Le constructeur de `SimulatorDashboardFrame` lance `loadBackendLines()` une fois. Si Admin est disponible, il renseigne `scheduleOperationsAvailable` et garde un snapshot UI des lignes/courses. Quand l’utilisateur lance la simulation et que cette option est disponible, `startSimulation()` appelle `fetchScheduledTrips()` à nouveau et passe le résultat au `BusFleetSimulator`. Si le chargement initial Admin échoue, le code garde le fallback sans planning; le bouton de simulation suit alors le chemin sans plans. F5S n’a aucune preuve runtime permettant de choisir entre ces cas.

**Conclusion plan Simulator : inconnu** — impossible de classer le plan en mémoire comme identique, ancien, vide ou fallback. Aucun rechargement n’a été demandé ou exécuté.

## 4. Événements, positions et télémétrie

Les recherches dans les logs présents n’ont trouvé aucun `COURSE_MISSED` associé aux courses `DEMO-*`. Les occurrences `COURSE_MISSED`, `WAITING`, `ACTIVE`, les positions et ACKs dans `F5Q_REPRODUCTION.log` concernent exclusivement les scénarios synthétiques F5Q.

| Bus | Phase actuelle | Position actuelle | Timestamp / dernière télémétrie | ACK / erreur serveur | Trip courant |
| --- | --- | --- | --- | --- | --- |
| BUS-101 | Non disponible | Non disponible | Non disponible; log serveur historique signale seulement aucune télémétrie récente | Non disponible | Non vérifié |
| BUS-102 | Non disponible | Non disponible | Non disponible; même avertissement historique | Non disponible | Non vérifié |
| BUS-103 | Non disponible | Non disponible | Non disponible; même avertissement historique | Non disponible | Non vérifié |
| BUS-104 | Non disponible | Non disponible | Non disponible; même avertissement historique | Non disponible | Non vérifié |
| BUS-105 | Non disponible | Non disponible | Non disponible; même avertissement historique | Non disponible | Non vérifié |
| BUS-106 | Non disponible | Non disponible | Non disponible; même avertissement historique | Non disponible | Non vérifié |

Les avertissements du monitor concernent les six bus au démarrage et ne prouvent pas que la télémétrie a échoué après ce moment. Les phases `WAITING`, `ACTIVE`, `COMPLETE` et `REPOSITIONING` sont internes au Simulator; les traces server-side consultées ne les exposent pas.

## 5. Courses futures et reprise conditionnelle

La création ou la modification de courses est exclue de F5S. Les candidats antérieurement proposés pour le 6 décembre restent conditionnels à un résultat Admin actuel montrant l’absence de trip futur pour le bus :

| Bus | ID candidat, non créé | Ligne / séquence | Départ candidat | Conflit |
| --- | --- | --- | --- | --- |
| BUS-101 | `RECOVERY-20261206-L1-101` | L1 : ST-1 → ST-2 → ST-8 → ST-3 → ST-4 | 6 déc. 06:00 Africa/Tunis | Pas de chevauchement avec les seules courses archivées du 5 déc.; conflit avec un éventuel trip du 6 déc. non exclu |
| BUS-103 | `RECOVERY-20261206-L2-103` | L2 : ST-5 → ST-10 → ST-2 → ST-6 → ST-7 | 6 déc. 06:00 Africa/Tunis | Même réserve; vérifier l’affectation actuelle et l’unicité de l’ID |
| BUS-105 | `RECOVERY-20261206-L3-105` | L3 : ST-9 → ST-2 → ST-11 → ST-12 | 6 déc. 06:00 Africa/Tunis | Même réserve; vérifier l’affectation actuelle et l’unicité de l’ID |

Les séquences suivent les lignes source. En respectant les intervalles de démonstration actuels de cinq minutes par arrêt, les courses termineraient autour de 06:20 pour L1/L2 et 06:15 pour L3. Le repository vérifie l’absence de chevauchement sur un même bus, mais aucun contrôle courant n’est possible sans Admin. Si une course `DEMO-*` du 6 décembre est déjà présente, **ne pas créer** le candidat correspondant; vérifier plutôt si le Simulator peut charger et utiliser cette course existante.

## 6. Limites techniques et sécurité

- Aucun accès CORBA Admin déjà autorisé/disponible n’a été établi. Les diagnostics antérieurs rapportent `Permission denied: connect`; F5S n’a pas retenté ni contourné cette limite.
- Les vérifications PID/CIM antérieures étaient refusées. F5S n’a pas interrogé CIM ni attribué les logs à un PID courant.
- La restriction Windows sur les connexions loopback cliente avait été démontrée en F5N/F5O. Aucune sonde TCP supplémentaire n’a été lancée.
- Aucun service ou processus n’a été démarré, arrêté ou redémarré; aucun message TCP/JMS n’a été envoyé; aucune télémétrie n’a été publiée.
- Aucun planning Admin, source, POM ou contrat n’a été modifié; aucun commit/push; `mvn clean` non utilisé.
- Le seul fichier créé/modifié par cette mission est le présent rapport.

## 7. Conclusion

F5S distingue trois niveaux sans les confondre : les trips archivés du 5 décembre, le possible seed du 6 décembre déduit du code et d’une trace serveur, et le plan Simulator actuellement chargé, qui reste inconnu. Aucune preuve disponible ne confirme les courses futures actuelles ni un `COURSE_MISSED` réel. Les propositions de reprise ne sont pas exécutées et devront attendre une lecture Admin autorisée puis une autorisation explicite.

**Verdict final : `DIAGNOSTIC INCOMPLET`.**
