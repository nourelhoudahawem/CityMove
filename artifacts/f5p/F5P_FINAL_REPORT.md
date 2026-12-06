# F5P — Diagnostic des bus BUS-101, BUS-103 et BUS-105


**Projet :** `D:\Projects\CityMove`  
**Date :** 5 décembre 2026 (Africa/Lagos, UTC+01:00)  
**Verdict : `DIAGNOSTIC INCOMPLET`**

## 1. Conclusion

Aucune cause runtime unique ne peut être attribuée aux trois bus sans les événements Simulator et les réponses TCP associées à leurs identifiants. Le code et les tests définissent néanmoins un mécanisme précis qui correspond au symptôme : le premier paquet d’une course doit être accepté dans une fenêtre de cinq secondes après l’horaire. Si Simulator commence à traiter la course après cette fenêtre — par exemple après un démarrage tardif ou un retard de transport — il émet `COURSE_MISSED`, avance le plan, puis marque la série terminée lorsqu’il n’y a pas d’autre course. La télémétrie suivante reste immobile; les courses manquées ne sont pas rejouées tardivement.

Les trois départs impairs sont prévus à 06:00 et les départs pairs à 06:15 (Africa/Tunis). Un Simulator lancé après 06:00 mais avant 06:15 pourrait donc manquer les trois premiers départs tandis que les bus pairs attendent encore ou se repositionnent. C’est une explication plausible du contraste, **pas la cause confirmée des bus observés** : F5P n’a pas accès à l’état de planification live, à `COURSE_MISSED` par bus ni aux ACK associés. Le départ tardif n’est donc pas déduit de la seule immobilité.

Les conversions de date/heure ne montrent pas de décalage de fuseau dans le code : DataSeeder convertit `Africa/Tunis` en epoch millis; le Simulator et le serveur comparent ces valeurs epoch. Les horaires dépassés sont explicitement considérés comme manqués. Les règles protègent ainsi le planning contre une exécution tardive; déplacer l’heure, retirer la fenêtre ou forcer le mouvement ne serait pas une correction justifiée.

**Aucune modification de code n’a été appliquée.** Il manque la preuve runtime pour distinguer un départ déjà manqué d’un défaut TCP/ACK, d’une configuration de course différente, ou d’un autre état de l’instance partagée.

## 2. Diagnostic des six bus

Les routes et index ci-dessous proviennent de `BusRoute.seededRoutes()` et des lignes définies dans `CityMoveNetworkDefinition`. Index 0 est la station d’origine de la ligne. Les index des bus pairs expliquent leur phase de repositionnement initiale.

| Bus | Route et départ initial | Course de démonstration archivée | Différence de phase attendue | État live F5P |
| --- | --- | --- | --- | --- |
| BUS-101 | L1, index 0, ST-1 Gare Centrale → ST-4 Technopole | `DEMO-L1-101`, 5 déc. 06:00 | À l’origine : `WAITING` avant départ; `ACTIVE` au départ valide | Position, phase, course et ACK non accessibles |
| BUS-102 | L1, index 2, ST-8 → ST-4 | `DEMO-L1-102`, 5 déc. 06:15 | Hors origine : `REPOSITIONING`, puis attente | Non accessibles |
| BUS-103 | L2, index 0, ST-5 Port Commercial → ST-7 Stade Municipal | `DEMO-L2-103`, 5 déc. 06:00 | À l’origine : `WAITING` avant départ; `ACTIVE` au départ valide | Position, phase, course et ACK non accessibles |
| BUS-104 | L2, index 3, ST-6 → ST-7 | `DEMO-L2-104`, 5 déc. 06:15 | Hors origine : `REPOSITIONING`, puis attente | Non accessibles |
| BUS-105 | L3, index 0, ST-9 Parc Urbain → ST-12 Aéroport | `DEMO-L3-105`, 5 déc. 06:00 | À l’origine : `WAITING` avant départ; `ACTIVE` au départ valide | Position, phase, course et ACK non accessibles |
| BUS-106 | L3, index 2, ST-11 → ST-12 | `DEMO-L3-106`, 5 déc. 06:15 | Hors origine : `REPOSITIONING`, puis attente | Non accessibles |

F5G/F5H/F5K contiennent des instantanés plus anciens : coordonnées fixes et timestamps qui évoluaient pour les trois impairs; coordonnées changeantes pour les pairs dans certains échantillons. Ils ne contiennent pas d’ACK TCP corrélés par bus et ne décrivent pas l’état runtime au moment du départ du 5 décembre. F5F a précédemment validé six courses `F5F-TEST-` dans une copie isolée, mais ce scénario de test ne prouve pas l’état de ces courses `DEMO-*` dans l’instance partagée.

## 3. Chaîne de départ, mouvement et ACK

1. Le Simulator récupère les `ScheduledTripDTO` par l’API Admin et construit les plans associés par bus. Le temps est transporté en epoch millis; le fuseau d’affichage/planification est `Africa/Tunis`.
2. Un bus assigné à une course reste en attente à son origine avant le départ. Un bus hors origine se repositionne. Les coordonnées ne bougent que pendant une étape provisoire calculée par `advanceScheduled()`.
3. À l’heure de départ, le Simulator prépare d’abord une télémétrie à l’origine avec `tripId` et `SCHEDULED_TRIP`; le mouvement commence au tick suivant après l’ACK de cette télémétrie.
4. `BusFleetSimulator` ne commit ni le candidat GPS ni l’état de course avant une réponse positive. En cas d’exception TCP, il garde l’étape pour retenter. En cas de réponse de rejet, il abandonne l’étape et affiche le message de rejet.
5. Côté serveur, le premier paquet de course est rejeté avant l’heure ou au-delà de `departure + 5000 ms`. La progression doit ensuite respecter le trip, la ligne, les stations et leur ordre.

Les tests existants confirment les règles : `SimulatedBusGpsTest` couvre démarrage planifié, progression et course manquée; `NetworkRepositoryTest` vérifie le rejet d’un démarrage avant l’heure et au-delà de la grâce de cinq secondes. Ces tests déterministes établissent le comportement du code, pas l’occurrence de ce chemin pour BUS-101/103/105 en production.

La sonde F5N antérieure a démontré le bind d’un listener loopback, puis le refus Windows d’une connexion cliente à celui-ci. Les cinq tests TCP de F5M ont expiré sans arriver à leurs assertions métier. Cette restriction peut empêcher la télémétrie/ACK ou les tests locaux de progresser, mais aucune trace ne relie ce refus aux trois bus live. Aucun test TCP n’a été relancé dans F5P.

## 4. Cause, correction et preuves nécessaires

| Hypothèse | Preuve code/test | Preuve nécessaire pour conclure pour ces bus |
| --- | --- | --- |
| Départ déclaré manqué après démarrage tardif | Fenêtre de 5 s dans Simulator et serveur; test `missedScheduledTripIsReportedAndNeverStartedLate` | Événement `COURSE_MISSED` ou phase/ID de course actuel pour chaque bus |
| Premier paquet ou ACK TCP non reçu/rejeté | Simulator commit après ACK; sonde loopback bloquée dans cet environnement | Journal client et réponse serveur corrélés bus/`tripId`, ou test TCP autorisé isolé |
| Date, heure ou fuseau incohérent | Planning en `Africa/Tunis` converti en epoch millis; comparaison temporelle en millis | `departureAtEpochMillis` servi par l’instance courante, fuseau/heure OS et heure du Simulator |
| Course ou station incorrectement affectée | Mapper et repository valident affectation bus/ligne, station d’origine, séquence et cible | DTO/Admin actuel pour chacun des six bus et snapshot bus courant |

Les trois états live restent inconnus, donc aucune de ces lignes n’est attribuée comme cause finale. Pour établir la cause, il faut les six `ScheduledTripDTO` actifs, les événements du Simulator depuis son dernier démarrage, et la télémétrie/ACK TCP contenant `busId`, `tripId`, heure et réponse du serveur. Ces observations doivent provenir d’une session autorisée; F5P n’a ni redémarré de service ni envoyé de données.

## 5. Tests F5P

Commande ciblée exécutée sous JDK 8/Maven 3.9.16, sans contacter les services partagés :

```text
mvn.cmd -B -pl citymove-simulator,citymove-server,citymove-clients -am -Dtest=SimulatedBusGpsTest,NetworkRepositoryTest,PassengerEtaTest,PassengerScheduledArrivalsTest,PassengerArrivalDisplayTest,PassengerScheduledArrivalDisplayTest -Dsurefire.failIfNoSpecifiedTests=false test
```

| Classe ciblée | Tests réussis | Échecs | Erreurs | Ignorés |
| --- | ---: | ---: | ---: | ---: |
| `SimulatedBusGpsTest` | 12 | 0 | 0 | 0 |
| `NetworkRepositoryTest` | 22 | 0 | 0 | 0 |
| `PassengerEtaTest` | 8 | 0 | 0 | 0 |
| `PassengerScheduledArrivalsTest` | 7 | 0 | 0 | 0 |
| `PassengerArrivalDisplayTest` | 4 | 0 | 0 | 0 |
| `PassengerScheduledArrivalDisplayTest` | 5 | 0 | 0 | 0 |
| **Total frais F5P** | **58** | **0** | **0** | **0** |

Aucun test live ne vérifie individuellement les trois bus. Le test TCP intégré n’a pas été exécuté : l’échec de connexion loopback Windows précédemment démontré le rend non valide dans cet environnement. L’absence d’ACK live n’est donc ni un succès ni un résultat applicatif négatif attribué aux bus.

## 6. Packaging Java 8

Commande exécutée : `mvn.cmd -B -DskipTests package`, sous `C:\Program Files\Java\jdk1.8.0_202` et Maven `D:\Apache\Maven\apache-maven-3.9.16`. Résultat : **`BUILD SUCCESS`**, code retour 0, les sept projets du réacteur en succès : Parent, Common, Server, Shared Swing UI, Clients, Simulator et Launcher. Aucun `mvn clean` n’a été exécuté. Les avertissements du plugin Shade sur des ressources META-INF et `module-info.class` étaient non bloquants. Le préambule `Accès refusé.` apparaît encore, mais Maven s’exécute jusqu’au succès; son origine reste non identifiée.

## 7. Vérifications bloquées et sécurité

- La connexion loopback cliente est bloquée dans le contexte Windows documenté en F5N; les tests TCP/ACK et la comparaison TCP par bus sont donc non exécutés en F5P.
- L’accès CIM aux PID, commandes, propriétaires de port et dates de démarrage était refusé dans F5N. Aucun PID ou chemin de JAR actif n’est inventé ici.
- Aucune sonde CORBA à l’environnement partagé, aucun message JMS et aucune télémétrie artificielle n’ont été envoyés.
- Aucun service partagé, ActiveMQ, ORBD, CityMove Server, Simulator ou fenêtre déjà ouvert n’a été arrêté ou redémarré.
- Les protections Launcher n’ont pas été modifiées. Aucun processus n’a été tué. Aucun commit ou push n’a été fait.

## 8. Corrections et artefacts

- **Correction applicative : aucune**; la cause runtime n’est pas démontrée.
- **Sources, horaires, POM, IDL et contrats : non modifiés.**
- Les classes et rapports Surefire sous `target` ont été actualisés par Maven. Le packaging a actualisé notamment les JAR Clients et Launcher; les autres JARs conservaient des horodatages incrémentaux antérieurs.
- Les six bus de démonstration doivent être vérifiés dans une instance isolée autorisée qui autorise loopback, ou à partir de journaux d’exécution déjà disponibles : relever la course et le `departureAtEpochMillis`, la phase Simulator et les ACK/erreurs TCP pour chacun, avant toute nouvelle correction.

**Verdict final : `DIAGNOSTIC INCOMPLET`.** Le code explique comment un départ manqué ou une absence d’ACK peut empêcher la progression, et les validations unitaires ciblées ainsi que le packaging réussissent. Les données ne permettent pas de confirmer lequel de ces mécanismes a immobilisé BUS-101, BUS-103 et BUS-105 dans l’instance observée. Le code reste donc inchangé.
