# F5Q — Reproduction contrôlée des départs manqués

**Projet :** `D:\Projects\CityMove`  
**Date :** 5 décembre 2026 (Africa/Lagos, UTC+01:00)  
**Verdict : `PASS AVEC RÉSERVES`**

## 1. Résultat

Le mécanisme a été reproduit en isolation pour BUS-101, BUS-103 et BUS-105. Un départ traité avant l’heure ou à +3 secondes (dans la tolérance de 5 secondes) passe de `WAITING` à `ACTIVE`; le serveur accepte l’établissement de course par ACK et les coordonnées changent au tick suivant après un autre ACK. À +5 001 ms, le Simulator émet `COURSE_MISSED`, n’inclut plus de `tripId` dans sa télémétrie et termine le plan lorsqu’aucune autre course n’est affectée. Le serveur accepte alors l’actualisation immobile, mais une tentative de départ tardive taguée `SCHEDULED_TRIP` reçoit une réponse `ERROR`; le bus demeure à l’origine.

Cette reproduction confirme que le mécanisme est suffisant pour rendre ces bus immobiles. Elle ne confirme pas que l’instance partagée a réellement manqué ses départs : l’historique live et les paquets/ACK de cette instance ne sont pas accessibles ici. Le serveur TCP a été exercé par son gestionnaire de requête en mémoire, sans listener ni socket client. La preuve porte donc sur les décisions applicatives et les objets ACK/ERROR, pas sur la transmission TCP physique, bloquée par les restrictions loopback documentées précédemment.

## 2. Analyse du code

- À la construction, un bus à l’index 0 de son trajet planifié est en `WAITING`; les autres sont en `REPOSITIONING`.
- Avant le départ, `prepareStep()` garde les coordonnées et produit une télémétrie sans `tripId`. Au départ, il produit d’abord une télémétrie à l’origine avec le `tripId` et `SCHEDULED_TRIP`; le mouvement n’est commis qu’après ACK. Le tick suivant fait évoluer le GPS.
- Au-delà de `departureAtMillis + START_GRACE_MILLIS` (5 000 ms), `advanceScheduled()` produit `COURSE_MISSED` et saute la course. Dans le cas d’une unique course, le plan passe à `COMPLETE`. Une télémétrie immobile ultérieure n’a pas de `tripId` et n’entame pas la course.
- Le serveur refuse un démarrage planifié avant l’heure ou après cette fenêtre de cinq secondes. Pour un bus assigné, il exige le `tripId`, la ligne, la station d’origine et la séquence d’arrêts exacte. Il ne transforme pas une course manquée en course commencée tardivement.
- En cas d’exception de connexion, Simulator conserve l’étape provisoire pour la retenter. Si la première télémétrie ne peut être acceptée avant la fin de la grâce, le serveur refuse son démarrage tardif; la logique Simulator finit alors par marquer la course manquée. Une réponse négative abandonne l’étape provisoire.
- Le test existant `missedScheduledTripIsReportedAndNeverStartedLate` couvre l’abandon d’une course tardive; `NetworkRepositoryTest.shouldRejectScheduledTripStartBeforeDepartureAndAfterMissedGrace` couvre le refus serveur. Le harnais F5Q complète ces tests avec les trois timings et les trois bus concernés.

## 3. Reproduction isolée et relevés

Le harnais [F5QStartWindowHarness.java](D:/Projects/CityMove/artifacts/f5q/isolated/com/citymove/simulator/F5QStartWindowHarness.java) utilise `BusRoute.seededRoutes()`, `SimulatedBus`, `NetworkRepository` et le vrai gestionnaire de traitement `TcpTelemetryServer.process()`. L’horloge du dépôt est contrôlée, la date prévue est générée à +10 s de l’exécution, et l’horodatage des trames est positionné à l’heure simulée. Les courses portent le préfixe isolé `F5Q-`; aucune donnée n’a été envoyée aux services partagés. Le journal intégral est [F5Q_REPRODUCTION.log](D:/Projects/CityMove/artifacts/f5q/isolated/F5Q_REPRODUCTION.log).

Les heures du tableau sont relatives à l’heure planifiée `D`; la fenêtre serveur est inclusive jusqu’à `D + 5 000 ms`. Les ACK/ERROR ci-dessous sont les réponses du gestionnaire applicatif invoqué directement, pas des réponses observées sur le fil TCP.

| Bus | Départ prévu | Traitement / phase | Télémétrie et réponse | Position après traitement |
| --- | --- | --- | --- | --- |
| BUS-101 | `D` synthétique | `D-1s` : `WAITING`; `D` : démarrage; `D+1s` : déplacement | Heartbeat sans trip ACK; démarrage `SCHEDULED_TRIP` ACK; progression ACK | `(120,520)` → `(120.7586,519.6552)` |
| BUS-103 | `D` synthétique | `D-1s` : `WAITING`; `D` : démarrage; `D+1s` : déplacement | Heartbeat sans trip ACK; démarrage `SCHEDULED_TRIP` ACK; progression ACK | `(150,180)` → `(150.7787,180.2967)` |
| BUS-105 | `D` synthétique | `D-1s` : `WAITING`; `D` : démarrage; `D+1s` : déplacement | Heartbeat sans trip ACK; démarrage `SCHEDULED_TRIP` ACK; progression ACK | `(220,620)` → `(220.4287,619.2854)` |
| BUS-101 | `D` synthétique | `D+3s` : traitement dans la grâce, puis tick `D+4s` | Démarrage et progression ACK | Coordonnées changées après le second ACK |
| BUS-103 | `D` synthétique | `D+3s` : traitement dans la grâce, puis tick `D+4s` | Démarrage et progression ACK | Coordonnées changées après le second ACK |
| BUS-105 | `D` synthétique | `D+3s` : traitement dans la grâce, puis tick `D+4s` | Démarrage et progression ACK | Coordonnées changées après le second ACK |
| BUS-101 | `D` synthétique | `D+5 001ms` : `COURSE_MISSED`, plan `COMPLETE` | Télémétrie immobile sans trip ACK; démarrage tardif tagué rejeté (`ERROR`) | Reste à `(120,520)` |
| BUS-103 | `D` synthétique | `D+5 001ms` : `COURSE_MISSED`, plan `COMPLETE` | Télémétrie immobile sans trip ACK; démarrage tardif tagué rejeté (`ERROR`) | Reste à `(150,180)` |
| BUS-105 | `D` synthétique | `D+5 001ms` : `COURSE_MISSED`, plan `COMPLETE` | Télémétrie immobile sans trip ACK; démarrage tardif tagué rejeté (`ERROR`) | Reste à `(220,620)` |

Après le ACK du heartbeat immobile, la trame tardive taguée renvoie le texte générique serveur « Télémétrie obsolète ou relation ligne/station invalide. »; le refus découle du contrôle de départ dépassé. Le test repository spécifique confirme directement le rejet au-delà de la grâce. Aucune géolocalisation ne progresse dans le scénario tardif.

### Courses successives

Un scénario supplémentaire BUS-101 assigne une première course puis une seconde course future au même bus. À `D+5 001ms`, le premier départ est marqué manqué; le bus conserve la seconde course et passe à `WAITING for F5Q-SECOND-FUTURE`. À l’heure planifiée de cette seconde course, son premier paquet est ACKé, puis le tick de déplacement est ACKé et les coordonnées changent. Ainsi, une course manquée n’empêche pas la progression d’une course ultérieure déjà assignée et valide.

À l’inverse, les données de démonstration courantes créées par `DataSeeder` affectent une seule course par bus. Quand cette course unique est manquée, le simulateur n’a pas de course ultérieure dans le plan chargé; il reste `COMPLETE` jusqu’à l’affectation d’une nouvelle course ou au chargement d’un nouveau plan. Une affectation future ne doit pas être créée automatiquement sans validation métier.

## 4. Politique de récupération et recommandation

| Option | Avantage | Risque / limite |
| --- | --- | --- |
| Garder le comportement actuel et signaler `COURSE_MISSED` | Respecte l’heure planifiée, la validation serveur et l’unicité de la course; empêche une position tardive trompeuse | Un seul départ raté peut laisser un bus sans service suivant si aucun autre trip n’est affecté |
| Autoriser une reprise tardive de la même course | Le bus pourrait reprendre sans intervention Admin | Contredit la règle serveur des cinq secondes; perturbe ETA, retards et séquence planifiée; risque de course dupliquée si un ACK précédent a été perdu |
| Affecter une nouvelle course future par Admin | Préserve l’historique manqué et garde le départ conforme à un nouvel horaire explicite | Nécessite une décision/planning opérationnel et une mise à jour des plans du Simulator |
| Corriger l’heure système ou le retard de transport si mesuré | Supprime une cause d’horloge ou d’acheminement sans toucher aux horaires métier | Ne répare pas une course déjà marquée manquée; doit être établi par logs de temps et ACK |

**Recommandation minimale : conserver la grâce et le refus des démarrages tardifs.** Si une course est confirmée manquée mais que le service reste nécessaire, faire créer/affecter une nouvelle course future par le service de planification et vérifier que le Simulator recharge ce plan. Avant cela, diagnostiquer l’heure et les logs TCP du démarrage pour éviter de masquer un défaut de transport. Ne pas prolonger la grâce ni rejouer automatiquement le même `tripId` : le serveur suit déjà l’état actif/complet et un retry tardif peut dupliquer ou désordonner la course.

Cette recommandation suit les règles encodées dans `NetworkRepository` et les tests actuels; elle ne remplace pas une décision métier d’exploitation. Aucun changement de code n’est proposé dans F5Q, conformément à la demande de présenter d’abord les preuves et options.

## 5. Vérifications, limites et sécurité

- **Reproduction :** compilée sous JDK `1.8.0_202` avec `javac -source 8 -target 8`, exécutée contre les classes Common/Server/Simulator construites; 9 combinaisons bus/scénario, plus un scénario de courses successives. Les résultats sont conservés dans le journal indiqué ci-dessus.
- **Tests Maven :** non relancés dans F5Q. F5P avait exécuté 58 tests ciblés avec succès; aucun code applicatif n’a changé depuis. Le harnais F5Q est une reproduction contrôlée distincte, pas un test Surefire.
- **Packaging :** non relancé; sans modification applicative, le package Java 8 des sept projets avait déjà réussi en F5P (`mvn.cmd -B -DskipTests package`, sans `clean`).
- **TCP physique :** non testé. L’appel direct au gestionnaire applique le même traitement qu’une trame reçue, mais ne teste ni `Socket.connect()`, ni framing JSON, ni timeout, ni transport de l’ACK. La connexion loopback cliente était précédemment refusée par Windows; aucun contournement n’a été tenté.
- **Environnement partagé :** aucune connexion aux services, aucun message JMS, aucune télémétrie, aucun redémarrage ou arrêt effectué.
- **Sources, horaires, contrats, Launcher :** inchangés. Aucun processus n’a été tué; aucun commit ou push.
- **Artefacts F5Q créés :** ce rapport, le harnais d’isolation et son journal; la sortie compilée du harnais est dans `artifacts/f5q/isolated/classes`.

## 6. Réserves restantes

La reproduction établit la conséquence déterministe du délai dépassé pour ces trois profils de bus, et montre que les trois démarrent normalement avant ou dans la fenêtre. Elle n’établit pas que BUS-101, BUS-103 ou BUS-105 aient reçu `COURSE_MISSED` dans l’instance partagée. Pour confirmer cette attribution, il faut relever, par bus, la course et son heure epoch réellement chargées, l’heure du premier traitement, l’événement Simulator et la réponse TCP/ACK correspondante. La capture doit se faire dans un environnement autorisé où loopback fonctionne ou à partir des logs existants.

**Verdict final : `PASS AVEC RÉSERVES`.** Reproduction contrôlée réussie pour les trois bus et les trois scénarios de départ; transport TCP réel et occurrence dans l’instance partagée non vérifiés.
