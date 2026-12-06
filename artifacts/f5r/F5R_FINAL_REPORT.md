# F5R — État des bus et reprise conditionnelle

**Projet :** `D:\Projects\CityMove`  
**Date :** 5 décembre 2026 (Africa/Lagos, UTC+01:00)  
**Verdict : `DIAGNOSTIC INCOMPLET`**

## 1. Résumé

Les fichiers disponibles ne permettent pas d’affirmer que BUS-101, BUS-103 ou BUS-105 ont réellement manqué leur course dans l’instance partagée. Aucun log Simulator lisible ne contient de `COURSE_MISSED`, et aucun snapshot courant Admin/Control ni ACK TCP par bus n’est disponible.

Le harnais F5Q est entièrement isolé : il construit un `NetworkRepository` neuf en mémoire, utilise des identifiants `F5Q-*` et appelle le traitement serveur directement, sans connexion CORBA ni socket TCP. Il n’a donc pas changé les affectations, ni transmis de nouveau plan à un Simulator ouvert.

Une trace serveur présente dans le workspace annonce un démarrage le 5 décembre vers 18:30, puis une absence de télémétrie récente pour les six bus. Si cette trace correspond au serveur actuellement visé, son code de démarrage crée un dépôt vide puis `DataSeeder.seedIfEmpty()`; à 18:30, le prochain service calculé est le 6 décembre à 06:00 Africa/Tunis. C’est un indice qu’un nouveau plan futur a pu exister dès ce démarrage, mais le log ne publie aucun `ScheduledTripDTO` et ne prouve pas que le Simulator l’a chargé.

**Aucune course n’a été créée ni modifiée.** La reprise proposée ci-dessous reste conditionnelle à une lecture Admin actuelle et à une autorisation explicite.

## 2. Journaux examinés

| Fichier / preuve | Date/heure | Observation | Portée |
| --- | --- | --- | --- |
| `artifacts/f5q/isolated/F5Q_REPRODUCTION.log` | 5 déc., vers 18:35 | 10 scénarios synthétiques; identifiants `F5Q-*`; événements de départ manqué produits par l’horloge contrôlée | Reproduction isolée seulement; aucune preuve sur `DEMO-*` partagé |
| `artifacts/f5d_f5e/logs/simulator-1796491790258.log` | Créé 5 déc. 18:29:50 | Fichier vide (0 octet) | Aucun événement, aucun tripId, aucun état de plan chargé |
| `artifacts/f5d_f5e/logs/server-1796491778076.log` | Créé 5 déc. 18:29:38; `READY` à 18:30:09 | Serveur annonce CORBA `localhost:1050`, TCP `9090`, JMS `localhost:61616`; première vérification signale « Aucune telemetrie recente » pour BUS-101 à BUS-106 | Aucun `COURSE_MISSED`, ID de course, position, dernière trame ou ACK dans cette trace |
| `artifacts/f5d_f5e/logs/server-1796448034329.log` | 5 déc., 06:21–06:22 | Avertissements « Aucune telemetrie recente » pour les six bus | Trace antérieure; elle ne rapporte pas de tripId ou de mouvement |
| `artifacts/f5_stabilization_2quater/simulator-out.log` et `simulator-err.log` | 4 déc. | Tous deux vides | Pas d’événements Simulator exploitables |
| Logs Simulator `fixture-ready` / `fixture-stopped` | 4–5 déc. | Traces de fixtures de tests arrêtées par leur harness | Ne prouvent pas l’état du Simulator partagé |

Une recherche des journaux disponibles ne trouve pas de `COURSE_MISSED` associé à `DEMO-L1-101`, `DEMO-L2-103` ou `DEMO-L3-105`. Les seuls `COURSE_MISSED` trouvés sont ceux du journal F5Q isolé. `orb.db` contient des éléments de service ORB/naming (`NC0`, `servers.db`, `counter`), pas un snapshot documenté du dépôt des courses; il ne permet pas de confirmer les affectations Admin.

### Le Simulator a-t-il chargé un nouveau plan après F5Q ?

**Non vérifiable.** F5Q n’a pas modifié le dépôt partagé. Le dernier fichier Simulator retrouvé date de 18:29:50, avant le journal de reproduction F5Q vers 18:35, et il est vide. Aucun log de lancement ou de chargement ultérieur n’a été trouvé.

Le code du Simulator fait un chargement Admin au démarrage de la fenêtre, puis relit les courses lorsqu’on lance la simulation si `scheduleOperationsAvailable` a été établi. Si la requête Admin initiale échoue, la fenêtre conserve le fallback sans planning; son journal courant n’indique pas si cela s’est produit. Les fichiers serveur/Simulator horodatés 18:29–18:30 ont un ordre de lancement rapproché (fichier Simulator à 18:29:50, serveur `READY` à 18:30:09), mais aucun PID ni résultat de chargement ne peut être associé à cet ordre.

## 3. Affectations et comparaison des six bus

La dernière preuve d’affectation conservée dans les diagnostics précédents est un snapshot du 4 décembre : trois courses impaires à 06:00 et trois paires à 06:15 le 5 décembre. Ces départs sont passés. Le snapshot n’est pas l’état Admin courant.

| Bus | Dernière affectation archivée | Phase actuelle | Position actuelle | Dernière télémétrie actuelle | ACK / erreur actuelle |
| --- | --- | --- | --- | --- | --- |
| BUS-101 | `DEMO-L1-101`, L1, 5 déc. 06:00 | Inconnue | Inconnue; dernier snapshot archivé fixe à ST-1 `(120,520)` | Non obtenue | Non obtenus |
| BUS-102 | `DEMO-L1-102`, L1, 5 déc. 06:15 | Inconnue | Inconnue; snapshot archivé montrait un mouvement | Non obtenue | Non obtenus |
| BUS-103 | `DEMO-L2-103`, L2, 5 déc. 06:00 | Inconnue | Inconnue; dernier snapshot archivé fixe à ST-5 `(150,180)` | Non obtenue | Non obtenus |
| BUS-104 | `DEMO-L2-104`, L2, 5 déc. 06:15 | Inconnue | Inconnue; snapshot archivé montrait un mouvement | Non obtenue | Non obtenus |
| BUS-105 | `DEMO-L3-105`, L3, 5 déc. 06:00 | Inconnue | Inconnue; dernier snapshot archivé fixe à ST-9 `(220,620)` | Non obtenue | Non obtenus |
| BUS-106 | `DEMO-L3-106`, L3, 5 déc. 06:15 | Inconnue | Inconnue; snapshot archivé montrait un mouvement | Non obtenue | Non obtenus |

Le monitor serveur a émis un avertissement de télémétrie récente absente pour **les six bus** après son annonce `READY`. Ce fait n’isole donc pas les trois départs impairs et ne constitue pas une mesure de dernière position ou d’ACK. Les phases `WAITING`, `ACTIVE`, `COMPLETE` et `REPOSITIONING` sont des états internes Simulator; elles ne sont pas lisibles dans ces logs serveur.

## 4. Courses futures candidates — uniquement après vérification Admin

Si l’Admin confirme que les courses du 5 décembre sont manquées **et** qu’aucune course future n’est déjà affectée aux trois bus, les candidats les plus proches seraient le 6 décembre 2026 à 06:00, heure Africa/Tunis. Les identifiants ci-dessous sont des propositions, à vérifier pour unicité avant création.

| Bus | ID proposé (non créé) | Ligne et séquence complète de stations | Départ candidat |
| --- | --- | --- | --- |
| BUS-101 | `RECOVERY-20261206-L1-101` | L1 : ST-1 → ST-2 → ST-8 → ST-3 → ST-4 | 6 déc. 06:00 |
| BUS-103 | `RECOVERY-20261206-L2-103` | L2 : ST-5 → ST-10 → ST-2 → ST-6 → ST-7 | 6 déc. 06:00 |
| BUS-105 | `RECOVERY-20261206-L3-105` | L3 : ST-9 → ST-2 → ST-11 → ST-12 | 6 déc. 06:00 |

Ces séquences correspondent aux lignes codées; les heures d’arrivée aux arrêts doivent être construites avec les règles Admin habituelles (les trips de démonstration actuels placent les arrêts successifs à cinq minutes d’intervalle). Par rapport aux seuls trips archivés du 5 décembre, le départ du lendemain ne chevauche pas leurs fenêtres, qui se terminaient vers 06:15–06:20.

**Les conflits actuels ne sont pas vérifiés.** `NetworkRepository` interdit le chevauchement de deux courses affectées au même bus, mais le journal serveur du 5 décembre vers 18:30 suggère un dépôt nouvellement initialisé qui aurait pu seed les courses `DEMO-*` du 6 décembre. Si celles-ci existent, ajouter les candidats ci-dessus créerait un conflit d’affectation, même avec un nouvel identifiant. Il faut lire la liste Admin actuelle pour vérifier tripId, busId, horaires, séquences et unicité. Aucune création ne sera faite sur la base d’un horaire archivé.

## 5. Étapes après autorisation éventuelle

1. Lire `AdminService.listScheduledTrips()` dans un accès CORBA autorisé et relever les six courses actuelles, leur epoch de départ, stations et bus affectés.
2. Confirmer si les courses du 5 décembre ont l’événement `COURSE_MISSED` dans le journal du Simulator; distinguer cette preuve des quatre événements synthétiques F5Q.
3. Vérifier si les courses `DEMO-*` du 6 décembre existent déjà. Si oui, ne pas créer de doublon; vérifier plutôt que le Simulator dispose d’un planning récent au prochain lancement de simulation.
4. Si aucune course future valide n’existe pour un bus confirmé manqué, présenter le planning candidat et obtenir l’autorisation explicite avant toute mutation Admin.
5. Après autorisation et dans un environnement où TCP est permis, vérifier le plan rechargé, `WAITING → ACTIVE`, le déplacement GPS et les ACK. Les restrictions loopback Windows précédemment reproduites peuvent bloquer la dernière étape.

## 6. Sécurité et verdict

- Diagnostic F5R réalisé en lecture seule; aucune requête envoyée à CORBA, TCP ou JMS.
- Aucun service partagé, ActiveMQ, ORBD, CityMove Server ou Simulator n’a été arrêté/redémarré par F5R.
- Aucune course, horaire, source ou contrat n’a été modifié; aucun message GPS artificiel n’a été envoyé.
- Aucune vérification PID/CIM n’a été tentée; les précédents rapports documentent son refus. Aucun processus n’a été touché.
- Aucun commit ou push.

**Verdict final : `DIAGNOSTIC INCOMPLET`.** Les journaux actuels ne prouvent ni une course manquée ni l’état des affectations/positions actuelles. Un indice de démarrage serveur récent peut correspondre à un seed automatique des services du 6 décembre; l’Admin et le chargement du Simulator restent à vérifier avant toute proposition ferme ou reprise.
