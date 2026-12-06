# F5F — Rapport final de diagnostic, correction et validation

**Projet :** `D:\Projects\CityMove`  
**Date :** 4 décembre 2026 (WAT)  
**Verdict : PASS AVEC RÉSERVES**

## Résumé de décision

Le symptôme historique des BUS-101, BUS-103 et BUS-105 est expliqué par les départs planifiés futurs et leur position initiale à l’origine. Les preuves passées ne démontraient pas une régression de départ; les validations historiques sans horaires exerçaient un autre chemin que le service planifié. Le mode normal n’a donc pas été accéléré ni modifié.

Un mode accéléré de test distinct a été ajouté, désactivé par défaut et fermé par des contrôles d’isolation. Dans la copie isolée, le vrai parcours de démarrage depuis le Simulator a été exercé. Les six bus ont envoyé une télémétrie TCP acquittée, évolué jusqu’aux stations terminales, et leurs données ont été relues par CORBA, Control Center et Passenger. Les ETA, états de retard et événements JMS ont été vérifiés sur un broker temporaire privé.

Le verdict reste **PASS AVEC RÉSERVES** car les contrôles de processus du Launcher ne peuvent pas authentifier certains processus enfants sous les permissions Windows disponibles, et deux tests Launcher échouent en refus sûr (`REFUSED_UNVERIFIED`). La vérification indépendante des ports/processus déjà actifs reste interdite par l’accès CIM. Ces réserves ne constituent pas une anomalie métier démontrée sur les six bus.

## Diagnostic historique et cause

La comparaison des rapports F4I/F4I-W, F5A, F5B/F5C, F5D/F5E et F5 montre que les bus impairs attendaient déjà à leur origine avec des heartbeats progressifs lorsque leurs courses étaient prévues plus tard. Les bus pairs commençaient à d’autres stations et effectuaient une phase de repositionnement. La présence de timestamps récents ne prouve pas un mouvement; il faut comparer les coordonnées et les ACK.

Le code confirme que les courses de démonstration sont planifiées à 06:00 ou 06:15 dans `Africa/Tunis`; lorsque l’heure est passée, la prochaine date est retenue. `SimulatedBus.advanceScheduled` attend l’heure de départ et `BusFleetSimulator` ne valide le mouvement qu’après un ACK TCP positif. Les rapports antérieurs de circulation sans `ScheduledTripPlan` couvraient le mode cyclique `UNSCHEDULED`, qui n’est pas équivalent au service planifié.

**Cause démontrée des captures historiques :** attente planifiée à la station d’origine, avec heartbeats reçus. **Régression du départ automatique : non démontrée.** Un ancien épisode F4I-V de télémétrie figée reste une panne distincte de fraîcheur et n’est pas attribuée à l’attente planifiée actuelle. La validation isolée ci-dessous démontre qu’un départ planifié démarre et progresse, sans prouver le comportement live de l’environnement partagé à l’heure exacte de son prochain départ.

## Corrections réalisées

Le mode `ACCELERATED_TEST` applique une cadence de simulation 60× uniquement lorsqu’il est explicitement choisi. Le mode normal garde la cadence 1×. La case d’activation du Simulator est décochée par défaut et son aide indique qu’il s’agit d’essais sur horaires de test.

L’activation est refusée si les six bus ne sont pas sélectionnés, si l’environnement n’utilise pas le profil `f5f-isolated-test`, si le TCP n’est pas lié à `127.0.0.1`, si les ports CORBA/TCP par défaut partagés (1050/9090) sont ciblés, ou si les courses `F5F-TEST-` ne sont pas présentes. Le serveur, sous ce profil uniquement, refuse aussi les ports partagés et le broker ActiveMQ partagé; les courses de test sont distinctes des données normales. Les endpoints CORBA du client et du Simulator sont configurables par propriétés, avec valeurs par défaut inchangées.

Fichiers source/POM modifiés :

- `citymove-common/src/main/java/com/citymove/common/config/AppConfig.java`
- `citymove-clients/src/main/java/com/citymove/clients/common/CorbaSession.java`
- `citymove-clients/src/main/java/com/citymove/clients/passenger/PassengerDashboardFrame.java`
- `citymove-server/src/main/java/com/citymove/server/CityMoveIntegratedServer.java`
- `citymove-server/src/main/java/com/citymove/server/F5FTestDataSeeder.java` (nouveau)
- `citymove-simulator/src/main/java/com/citymove/simulator/BusFleetSimulator.java`
- `citymove-simulator/src/main/java/com/citymove/simulator/SimulationPace.java` (nouveau)
- `citymove-simulator/src/main/java/com/citymove/simulator/SimulatorDashboardFrame.java`
- `citymove-simulator/pom.xml` (dépendance de test clients pour exercer les vrais dashboards)
- Tests commun, serveur, Simulator/TCP et intégration Swing/CORBA/TCP/JMS dans leurs répertoires `src/test`.

Aucun contrat IDL, format de message, protocole, horaire métier normal, paramètre ActiveMQ partagé ou interface métier n’a été modifié. Les données ajoutées par les essais existent uniquement dans le serveur de test temporaire et la copie isolée.

## Validation dans l’environnement isolé

Répertoire de travail : `artifacts/f5f/isolated/project`. Les composants de test ont utilisé des ports alloués dynamiquement et un broker ActiveMQ en mémoire privé. Le test intégré a démarré puis arrêté uniquement ses propres enfants ORBD/serveur, a fermé ses propres fenêtres Swing, et a arrêté son broker privé. Aucun service ou fenêtre existant n’a été redémarré ou fermé.

### Résultats effectivement obtenus

- **JDK/Maven :** `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe`, Java `1.8.0_202-b08`; Maven 3.9.16 exécuté sous ce JDK.
- **Test intégré renforcé :** `IntegratedServerProcessTest`, 2 tests, 0 échec, 0 erreur, `BUILD SUCCESS` (4 décembre, fin 21:45 WAT). Le test accéléré a confirmé que la case est décochée par défaut, puis a activé `startSimulation()` depuis la vraie fenêtre Simulator Swing dans la copie isolée.
- **Six bus :** les courses temporaires des BUS-101 à BUS-106 ont été testées ensemble. Chaque bus a produit une position différente de son instantané initial et un timestamp plus récent; le compteur de messages avec ACK positifs était au moins six et aucune erreur TCP n’était signalée. Les coordonnées/timestamps lus par Control et Passenger concordaient et étaient frais. Les six courses ont atteint leurs stations terminales.
- **CORBA :** le test a résolu les bindings Admin, Control et Passenger; six bus et leurs courses étaient lisibles. ETA live et arrivée planifiée étaient disponibles après départ pour chacune des six courses.
- **JMS :** les alertes de retard et incidents ont été reçus par les consommateurs de test sur le broker privé uniquement; aucun message n’a été publié ou consommé sur le broker partagé.
- **Interfaces :** vraies fenêtres de test Control Center et Passenger connectées à la CORBA isolée; 6 bus et 12 stations chargés, positions cohérentes, état de retard propagé à Passenger. Le Simulator affichait six bus et son mode test était initialement désactivé.
- **Régression du mode normal :** les tests de cadence normale/cyclique, horaires, ETA et cohérence d’intégration existants ont réussi dans la suite antérieure. Les tests planifiés F3 ont vérifié repositionnement, attente et course planifiée sans supprimer la logique d’horaires.
- **Packaging :** `mvn -DskipTests package` sous JDK 8, sans `clean`, a terminé `BUILD SUCCESS` pour les sept modules (common, server, UI partagé, clients, Simulator et Launcher avec le parent). Les avertissements Shade sur classes/fichiers qui se chevauchent sont non bloquants.

### Suite complète antérieure et réserves

La suite complète précédente a exécuté 182 tests : 180 réussis, 2 échecs, 0 erreur. Les 168 tests des modules fonctionnels commun/serveur/UI/clients/Simulator ont réussi. Les deux échecs sont dans `ProcessSupervisorTest` : `ownedChildCanBeObservedAndStoppedWithoutTouchingExternalProcesses` et `processDestroyFallbackIsDistinguishedFromNaturalExit`; le superviseur reçoit `REFUSED_UNVERIFIED` au lieu des états attendus. Cela reflète l’impossibilité d’authentifier certains enfants via l’accès Windows CIM dans cet environnement et le comportement de refus sûr. Le test Launcher ne démontre pas ici la gestion complète de ces enfants sous permissions normales; aucune tentative de contourner cette protection n’a été faite.

Le test intégré final renforcé (2/2 réussi) et le packaging ont été relancés après les dernières modifications. La suite totale de 182 tests n’a pas été relancée après cette seule extension du scénario intégré.

## Limites et contrôles impossibles

- L’énumération indépendante des processus CityMove et des ports actuels a échoué sur le refus Windows CIM (`L’accès à une ressource CIM n’était pas disponible pour le client`). Aucun outil alternatif n’a été utilisé pour contourner ce refus. Les tests isolés n’ont pas ciblé les ports partagés et n’ont communiqué qu’avec leur propre broker.
- L’état actuel des processus, ports, fenêtres et données métier de l’environnement partagé n’a pas été revalidé pendant cette mission. Leur protection a été respectée; ceci ne constitue pas une preuve de leur état actuel.
- Les véritables interfaces ont été validées dans des processus de test isolés, pas en interrogeant les fenêtres ouvertes de l’environnement partagé.
- Le départ live des courses normales n’a pas été observé à leur échéance exacte durant ce travail. Leur comportement est étayé par le code, les tests planifiés antérieurs et les courses accélérées séparées, mais pas par un nouveau déplacement live sur l’instance partagée.
- La configuration `f5f-isolated-test` et le seeder ont été vérifiés par tests; aucune instance persistante de Launcher ou de broker externe dédiée n’a été laissée démarrée.

Les limitations Windows décrivent des contrôles d’accès impossibles, pas des défauts fonctionnels. Les deux échecs Launcher sont des échecs de validation réels, même s’ils sont associés à cette limitation et conduisent à un refus sûr.

## Sécurité et opérations

- Aucun Start All, arrêt/redémarrage d’un service partagé, clic sur un Simulator existant, message JMS partagé, `mvn clean` ou commit Git n’a été effectué.
- Aucun processus existant n’a été tué; seuls les processus enfants de test créés dans l’environnement isolé ont été arrêtés par leur scénario de nettoyage.
- Le mode accéléré n’est pas activé automatiquement et ne s’applique pas aux horaires normaux. Son emploi exige un profil et des destinations isolés.
- **Mode accéléré : prêt pour les essais isolés automatisés; non autorisé contre l’environnement partagé.**

## Verdict final

**PASS AVEC RÉSERVES.** Les six bus et le chemin accéléré de test ont été validés dans l’environnement isolé sur TCP/ACK, CORBA, JMS privé, ETA et les deux dashboards. Le comportement planifié normal n’a pas été modifié et la régression de départ alléguée n’est pas démontrée. Les deux tests Launcher en échec et le refus d’accès CIM empêchent une clôture sans réserve; les conditions live actuelles de l’instance partagée ne sont pas certifiées par ce rapport.
