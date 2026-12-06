# F7 — Audit final du README CityMove

**Date :** 6 décembre 2026  
**Fichier audité :** `README.md`  
**Périmètre :** contrôle documentaire et vérifications statiques en lecture seule. Aucun build, test ou service n’a été lancé.

## Verdict

# PRÊT POUR REMISE

Ce verdict porte sur la qualité et la transparence du README. Il ne certifie pas l’exécution opérationnelle actuelle de CityMove ni les six trajets, que le document présente explicitement comme non validés.

## Résumé des contrôles

| Domaine | Résultat |
| --- | --- |
| Markdown et sommaire | 18 délimiteurs de blocs équilibrés; un bloc Mermaid; 15 liens d’ancre internes vérifiés sans ancre manquante; aucune séquence d’échappement Markdown superflue repérée. Les titres, listes, tableaux et blocs de code ont été relus. |
| Liens et chemins locaux | 19 références Markdown locales contrôlées; aucune cible absente. |
| Images | Les 7 PNG intégrés existent sous `docs/screenshots/`. Les cinq JPEG historiques conservés existent. Les captures manquantes 01 et 09 ne sont pas inventées ni intégrées comme si elles existaient. |
| Légendes et distinction JMS | Les captures 02–08 sont nommées et décrites selon leur rôle. `08-jms-alerts.png` montre les alertes dans Control Center; `09-activemq-topic.png` est absente et devrait montrer la console ActiveMQ/Topic. Le README interdit explicitement de substituer l’une à l’autre. |
| Structure du projet | Le POM parent et l’arborescence README concordent sur six modules Maven. Le document présente cinq interfaces : Administration, Bus Simulator, Control Center, Passenger Dashboard et CityMove Launcher. |
| Architecture | La description et le diagramme distinguent CORBA, ORBD, TCP/JSON, ACK/ERROR, JMS Topic, JMS Queue et résolution JNDI. Les destinations `citymove.alerts` et `citymove.incidents` et le rôle de `IncidentQueueConsumer` concordent avec les sources/configurations examinées. Le texte précise que Control Center ne consomme pas directement la Queue. |
| Commandes | Les classes main, paramètres Java/Maven, ports, chemins JDK/ActiveMQ et nom du JAR ont été comparés aux classes, POM et configurations présents. Les commandes sont documentées, non exécutées. Les chemins Windows sont explicitement dépendants de la machine. |
| Tests et chiffres | Les affirmations sont attribuées aux rapports datés. F5D/F5E indique `BUILD SUCCESS`, 168 tests, 0 échec/erreur et 9 ignorés; F5W rapporte un packaging `-DskipTests` réussi sur 7/7 modules. Les résultats F6 ultérieurs, échecs, tests ignorés et crash natif restent distincts; ils ne sont pas agrégés en une validation globale. |
| État opérationnel et dates | Le dernier élément opérationnel consulté est explicitement daté du 6 décembre vers 09:30 WAT. Le journal serveur signale une absence de télémétrie récente pour les six bus au démarrage; le journal broker ne prouve pas une livraison Topic ni la disponibilité actuelle. Le README ne prétend pas que les six trajets ont été effectués. |

## Limites conservées

Le README maintient explicitement les réserves suivantes :

- les six trajets ne sont pas validés individuellement;
- les ACK individuels sont incomplets et aucune preuve de bout en bout n’est archivée pour les six bus;
- l’ETA après départ reste non validée;
- aucun build final frais n’a été relancé;
- les captures présentes sont historiques, et aucune capture actuelle du Launcher n’a été obtenue;
- la capture de console ActiveMQ/Topic `09-activemq-topic.png` manque; la disponibilité de la Web Console et la livraison actuelle du Topic ne sont pas certifiées.

Ces réserves sont cohérentes avec les rapports F5D/F5E, F5W, F6 et les journaux datés cités dans le README. Les valeurs de tests représentent des exécutions séparées, non un résultat de suite courante.

## Modifications exactes effectuées pendant F7

1. Dans le tableau des tests, renommage de la ligne générique en **« Revue documentaire F7 (6 décembre) »**, avec le résultat explicite **0 test, 0 compilation, 0 package** et la précision qu’il s’agit d’une vérification statique sans toucher au code ni aux processus.
2. Mise en forme en code inline des noms de fichiers `08-jms-alerts.png` et `docs/screenshots/09-activemq-topic.png` dans l’avertissement qui distingue l’interface Control Center de la console broker.
3. Suppression des lignes vides terminales superflues et normalisation d’un unique saut de ligne final.

Aucune autre section ou information fonctionnelle n’a été réécrite. Aucun code Java, POM, IDL, fichier de configuration, rapport source ou processus actif n’a été modifié ou manipulé. Aucun build, test, commit ou push n’a été effectué.

## Points encore à vérifier avant une démonstration opérationnelle

Ces éléments ne bloquent pas la remise documentaire, mais restent nécessaires pour lever les réserves techniques :

- obtenir, pendant une session autorisée et datée, les six corrélations bus/course/trames/ACK/positions et états finaux;
- vérifier une ETA après départ avec une télémétrie fraîche;
- vérifier la disponibilité broker et une vraie livraison Topic, puis capturer la console ActiveMQ en lecture seule;
- réaliser le build final dans une fenêtre sûre et archiver son résultat;
- obtenir une capture Launcher actuelle uniquement si une fenêtre autorisée est disponible.

