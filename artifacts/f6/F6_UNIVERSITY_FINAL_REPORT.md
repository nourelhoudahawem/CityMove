# CityMove — Rapport universitaire final (version de travail)

**Projet :** système distribué de gestion et de supervision de bus  
**Établissement :** [à compléter]  
**Formation / cours :** [à compléter]  
**Étudiant(e)s :** [à compléter]  
**Encadrant(e) :** [à compléter]  
**Année universitaire :** [à compléter]  
**Date :** décembre 2026

> Les renseignements d’établissement et d’auteur ne sont pas présents dans les fichiers fournis. Ce rapport décrit le code et les preuves disponibles. Il ne présente pas les six trajets commerciaux comme validés.

## 1. Introduction générale

CityMove est un prototype Java de gestion et de suivi d’un réseau de bus. Il réunit un tableau d’administration, un simulateur de flotte, un centre de contrôle, une interface voyageurs, un serveur intégré, un service de nommage CORBA, ActiveMQ et un Launcher local.

L’architecture sépare la gestion métier, les mises à jour fréquentes de position et la diffusion d’événements. Les coordonnées GPS sont simulées dans un plan schématique; le projet ne communique pas avec des dispositifs GPS réels.

## 2. Problématique

Un réseau de transport doit tenir à jour les véhicules, lignes, stations, horaires et alertes, puis rendre ces informations accessibles à différents utilisateurs. CityMove explore comment relier plusieurs interfaces et un simulateur autour d’un serveur commun, tout en différenciant une heure planifiée d’une estimation calculée à partir d’une position récente.

## 3. Objectifs

- Administrer les bus, lignes, stations et courses planifiées.
- Simuler des positions et les transmettre au serveur.
- Centraliser états et télémétries dans un dépôt mémoire.
- Présenter la flotte et les incidents au centre de contrôle.
- Fournir aux voyageurs lignes, arrêts, horaires et ETA quand les données le permettent.
- Diffuser alertes et incidents de façon asynchrone.
- Simplifier le lancement et la supervision locale des composants.

Ces objectifs décrivent les fonctions du projet; ils ne signifient pas que chaque parcours runtime est validé de bout en bout.

## 4. Présentation générale

CityMove est développé en Java 8 avec Maven multi-module. Les interfaces sont des applications Swing. Les contrats CORBA sont générés depuis IDL. La télémétrie utilise TCP/JSON avec Gson. ActiveMQ fournit les destinations JMS résolues par JNDI. Les données de service sont conservées en mémoire et reseedées au redémarrage; aucune base métier persistante n’est configurée.

## 5. Architecture générale

- Admin Dashboard — appels métier CORBA vers le serveur.
- Control Center — instantanés CORBA et événements JMS.
- Passenger Dashboard — lignes, horaires, arrivées et alertes via CORBA/JMS.
- Bus Simulator — télémétrie JSON vers TCP du serveur.
- Integrated Server — repository mémoire, servants CORBA, réception TCP et producteurs JMS.
- ORBD — registre de noms CORBA.
- ActiveMQ — broker JMS.
- JNDI — résolution de la ConnectionFactory, du topic et de la queue.
- Launcher — supervision des processus locaux.
- citymove-common — modèles, contrats IDL, protocole TCP et configuration JMS.

ORBD est le service de nommage, et non le serveur métier. ActiveMQ est le broker JMS, et non le transport CORBA ou GPS.

## 6. Technologies utilisées et rôle

| Technologie | Rôle dans CityMove |
|---|---|
| Java 8 | Runtime utilisé par le projet et ses outils CORBA |
| Maven | Dépendances, modules, génération IDL, tests et packaging |
| CORBA / IDL | Contrats distants typés pour Admin, Control et Passenger |
| TCP Sockets | Transmission des trames de télémétrie vers le serveur |
| JSON / Gson | Sérialisation du protocole TCP et des messages JMS |
| JMS / ActiveMQ | Diffusion asynchrone d’alertes et d’incidents |
| JNDI | Résolution des ressources JMS |
| Swing / FlatLaf | Interfaces de bureau et thème |
| ORBD | Service de nommage CORBA |

## 7. Composants

### Admin Dashboard
Interface de gestion et de consultation des bus, lignes, stations, ordres d’arrêts et courses planifiées. Elle utilise AdminService via CORBA. Les captures de décembre montraient les six courses et le fuseau Africa/Tunis.

### Bus Simulator
Simule des coordonnées dans le plan défini par le réseau, les phases de course et des positions le long des routes. Il expose la sélection de bus, vitesse, événements et statut TCP. Le GPS est synthétique.

### CityMove Integrated Server
Initialise ORB/POA, publie AdminService, ControlService et PassengerService dans le Naming Service, amorce le repository mémoire, démarre TCP et le moniteur de télémétrie, et relie les événements métier aux producteurs JMS.

### Control Center
Présente statistiques de flotte, carte, positions, statuts, alertes et incidents. Il appelle ControlService et consomme les événements JMS.

### Passenger Dashboard
Présente lignes, stations, horaires, arrivées et alertes publiques. Il lit les données serveur et choisit une ETA seulement quand les champs requis sont disponibles.

### CityMove Launcher
Supervise sept entrées : ActiveMQ, ORBD, Integrated Server, Simulator et les trois dashboards. Il examine ports et identité de processus, ordonne démarrage/arrêt, suit les logs et refuse un arrêt si le processus n’est pas vérifiable. Les tests de processus ont trois échecs dans cet environnement; la fiabilité complète reste à confirmer.

## 8. Communication CORBA

Le contrat partagé citymove-common/src/main/idl/citymove.idl définit DTO, exceptions et trois interfaces :

- Admin : opérations bus, lignes, stations et courses;
- Control : instantané flotte, alertes, statuts et incidents;
- Passenger : lignes, arrêts, bus, ETA et arrivées planifiées.

Maven utilise IDLJ pour générer stubs et skeletons. Le serveur publie les objets dans ORBD. Les interfaces utilisent les stubs pour des appels distants. Les captures antérieures montrent des clients connectés; le test interprocessus CORBA du 5 décembre a échoué au moment d’ouvrir un port loopback sous restrictions Windows.

## 9. Communication TCP

Le Simulator envoie une ligne JSON par trame, de type TELEMETRY ou HEARTBEAT. La télémétrie contient notamment busId, lineId, coordonnées, vitesse, statut, station cible et horodatage; selon la phase elle peut porter tripId et mode de mouvement. Le codec contrôle version, champs requis, nombres finis et vitesse plausible. Le serveur vérifie l’existence du bus, l’affectation, la relation ligne/station et la fraîcheur; il met à jour le dépôt puis renvoie ACK ou ERROR.

L’interface Simulator montrait une connexion TCP et un compteur global élevé. Les journaux conservés ne contiennent pas d’ACK corrélé pour les six véhicules. Une intégration six bus plus ancienne a cinq échecs de timeout; l’intégration loopback a été perturbée par l’environnement Windows. La preuve des six trajets en direct reste donc incomplète.

## 10. Communication JMS et JNDI

JNDI est configuré dans citymove-common/src/main/resources/jndi.properties vers tcp://localhost:61616, une ConnectionFactory, le topic citymove.alerts et la queue citymove.incidents. Les alertes sont diffusées au topic; les incidents sont placés en queue. Les producteurs utilisent une outbox mémoire avec réessais; les consommateurs s’abonnent aux destinations.

ActiveMQ a été affiché RUNNING et les interfaces ont montré des événements. Un test privé a réussi dans un rapport antérieur; un autre fork a subi un crash natif Java 8/Windows dans un thread ActiveMQ Transport Server. Les logs contiennent aussi des connexions interrompues. Le broker partagé n’a pas été testé en lui envoyant des messages durant l’audit. Les topics sont non durables et l’outbox en mémoire est perdue lors d’un arrêt brutal.

## 11. Simulator, horaires et états des courses

Les bus en WAITING attendent l’heure planifiée. Les bus REPOSITIONING rejoignent une origine sans être engagés dans la course commerciale. Le code fixe une grâce de 5 000 ms après l’heure prévue; le démarrage de course doit recevoir un ACK avant que le pas GPS soit considéré comme accepté. Le statut générique EN_SERVICE ne signifie pas, à lui seul, que le départ a eu lieu.

Au relevé Admin du 5 décembre, les six départs visibles étaient le 6 décembre en Africa/Tunis : 06:00 pour BUS-101/103/105 et 06:15 pour BUS-102/104/106. Les départs étaient encore futurs. Les phases d’arrivée au terminus et COURSE_MISSED n’ont pas été observées en runtime.

## 12. ETA et retards

L’ETA utilise géométrie du réseau, arrêts dans leur ordre déclaré, position, vitesse et station cible. Le serveur refuse une estimation si le bus n’est pas en service/en retard, si la vitesse est invalide, si l’affectation ou la cible ne concorde pas ou si la position n’est pas sur le segment attendu. La distance restante est convertie en durée via la vitesse et arrondie vers le haut.

Le retard est un écart signé entre arrivée estimée et heure planifiée pour le même bus, course, ligne et station. Si l’ETA, le statut ou les identifiants sont absents, Passenger montre « indisponible ». Un bus en attente avant l’heure de départ n’obtient pas une ETA fictive. Le moniteur marque hors ligne après 30 secondes de télémétrie obsolète, avec un contrôle toutes les cinq secondes.

## 13. Alertes et incidents

Les changements de statut métier alimentent le réseau d’événements, publiés par JMS. Le Control Center montre alertes/incidents et fournit les opérations prévues par l’IDL. Passenger peut afficher les alertes publiques. Aucune fausse alerte n’a été injectée durant l’audit. Un topic non durable ne rejoue pas à un client déconnecté les événements qu’il a manqués.

## 14. Interfaces utilisateur

Les trois dashboards et le Simulator partagent les composants de thème/carte du module UI. Captures observées : Admin connecté avec courses, Control Center avec carte et flotte, Passenger avec lignes/horaires et ETA indisponible avant départ, Simulator avec six bus et indicateurs réseau. L’ergonomie après départ et après incidents reste à filmer lorsque les données sont disponibles.

## 15. Organisation Maven

Le reactor compte sept entrées dont le parent et six modules : common, server, ui, simulator, clients et launcher. Common porte modèles et contrats partagés. Server dépend de common. Les applications clientes utilisent common et ui; les dépendances serveur/clients nécessaires aux tests sont en scope test. Launcher agrège les applications et inclut un JAR shaded. Les POMs ciblent source/target 1.8.

## 16. Tests et validations

Les rapports Surefire sont de dates différentes; ils ne forment pas une exécution finale unique.

| Module / catégorie | Résultat documenté | Réserve |
|---|---|---|
| common | 19 tests récents réussis | Tests unitaires, pas preuve globale |
| server | Tests servants/unitaires rapportés réussis; TCP 7/7 dans un rapport existant | Fork JMS crashé; rapports de dates différentes |
| ui | 9 tests récents réussis | Ergonomie non entièrement automatisée |
| clients | 42 tests ciblés réussis; 1 test CORBA d’intégration échoué | Permission socket loopback |
| simulator | GPS 12, planification 9 et serveur intégré 2 réussis dans les rapports; 1 test ignoré en smoke UI | Six-bus TCP : 5 échecs historiques |
| launcher | 11/14 réussis; 3 échecs | REFUSED_UNVERIFIED et probe port |
| JAR | Six artefacts présents; packaging antérieur réussi pendant F5W | Pas de packaging final F6 |

Pendant F6-B, le serveur a marqué les six bus sans télémétrie récente à 21:35:21 le 5 décembre. L’événement est réel mais n’identifie pas si le Simulator a cessé d’envoyer, si TCP a été coupé ou si les trames ont été rejetées. Les départs commerciaux du 6 décembre restent à observer.

Aucun nouveau test/build n’a été lancé durant cette finalisation, car les interfaces actives utilisent des classes du workspace et Maven pourrait réécrire ces classes. Une erreur NoClassDefFoundError a déjà été consignée lors d’une ancienne session d’applications ouvertes.

## 17. Difficultés rencontrées

- Restrictions Windows/CIM et sockets loopback empêchant certains tests d’identifier les processus ou d’ouvrir des ports.
- Rapports Surefire d’âges et de profils différents.
- Crash natif Java 8 dans un fork ActiveMQ de test, sans dump natif complet.
- Absence d’ACK individuels bruts dans les logs Simulator/Server disponibles.
- Départs commerciaux encore futurs au moment des relevés.
- Impossible d’associer de façon indépendante les JAR présents aux processus ouverts.

## 18. Solutions réellement appliquées

Les rapports antérieurs documentent une correction F5U qui rend la lecture du planning Admin obligatoire avant le démarrage planifié et bloque le lancement si le planning est absent/incomplet; le mode local sans planning demande une sélection explicite. F5V/F5W ont observé le chargement des six courses. Les rapports F5X ont expliqué l’attente des bus impairs et le repositionnement non commercial des pairs, tout en gardant une réserve sur certains événements historiques.

Aucune correction source n’a été faite durant l’audit F6. Aucun défaut du trajet commercial n’est confirmé avant l’observation des départs.

## 19. Limites connues

- Données métier en mémoire, réinitialisées au démarrage.
- Positions GPS simulées, sans dispositif réel.
- CORBA/TCP sans authentification/chiffrement; loopback recommandé.
- Alertes topic non durables; outbox volatile et limitée.
- ETA indisponible sans course et télémétrie concordantes.
- Tests de port/processus limités par l’environnement Windows.
- JAR actif et progression réelle par bus non certifiés.
- Aucun critère de notation/remise fourni; suivre les exigences réelles du cours.

## 20. Conclusion et perspectives

CityMove présente une architecture distribuée implémentée, six modules Maven, des interfaces connectées et des artefacts Java 8 existants. Les éléments de démonstration sont préparés. Toutefois, les logs du 5 décembre marquent les six bus sans télémétrie récente à 21:35, alors que les départs planifiés sont le lendemain matin. Les ACK par bus et les ETA après départ ne sont pas prouvés. La supervision Launcher et les tests JMS présentent aussi des réserves.

Le projet peut être présenté honnêtement comme un prototype dont les interfaces et contrats sont implémentés, mais le statut « six trajets opérationnels » ne doit être revendiqué qu’après une validation individualisée. Ce rapport ne déclare donc pas les six courses validées.

## Captures d’écran nécessaires avant remise

1. Launcher avec états vérifiés, date/heure et sans commande de démarrage ambiguë.
2. Admin avec les six affectations, dates et fuseau.
3. Simulator montrant chaque bus, course, phase, coordonnées et ACK individuel.
4. Deux positions commerciales successives par bus ou preuve équivalente.
5. Control Center affichant les mêmes coordonnées et statut serveur.
6. Passenger avant départ avec ETA indisponible, puis après départ avec ETA fraîche.
7. Événement JMS réel si un tel événement se produit.
8. Résultat de build Java 8 et rapport de tests final lorsque le build est sûr.

## Sources

README.md et POM parent/modules; citymove-common/src/main/idl/citymove.idl; sources server, simulator, clients et launcher; rapports F5U/F5V/F5W/F5X et rapports F6 sous artifacts.
