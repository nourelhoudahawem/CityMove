# Revue finale qualité de README.md — CityMove

**Date de revue :** 6 décembre 2026  
**Verdict : VALIDÉ AVEC RÉSERVES**

## 1. Syntaxe Markdown et structure

- Aucun antislash d’échappement Markdown superflu n’a été détecté. Les antislashs conservés dans les commandes et chemins Windows servent de séparateurs réels.
- Titres, sommaire et niveaux de titres contrôlés; ancres locales cohérentes.
- Tableaux contrôlés par bloc; nombres de colonnes cohérents.
- Bloc Mermaid présent et clôturé. Le graphe reflète le trajet Simulator→TCP→serveur/dépôt, CORBA via ORBD, Topic/Queue ActiveMQ et résolution JNDI.
- Liens locaux du README : tous présents lors du contrôle; les 7 images Markdown référencées existent.

## 2. Images et distinction 08 / 09

- `08-jms-alerts.png` existe : capture d’archive du 4 décembre montrant les alertes dans l’interface Control Center. La légende précise que c’est une vue côté client, non une trace broker.
- `09-activemq-topic.png` est absent. Aucune image console ActiveMQ correspondante n’a été trouvée dans `docs/screenshots` ou les archives d’images du projet. Le README distingue explicitement la capture 08 de la capture broker attendue 09 et ne réutilise pas l’image 08 comme substitut.
- Le journal ActiveMQ du 6 décembre indique que sa Web Console était annoncée à `127.0.0.1:8161` au démarrage. Cela ne fournit ni capture de la console, ni observation actuelle de sa disponibilité, ni preuve de livraison sur le Topic.
- Les autres 6 images affichées (02 à 07) et les 5 JPEG historiques préservés ont des fichiers présents. Les JPEG d’origine sont identiques octet pour octet à leurs archives sources.

## 3. Modules, interfaces et architecture

- POM parent : six modules confirmés (`common`, `server`, `ui`, `simulator`, `clients`, `launcher`).
- README : cinq interfaces cohérentes avec les entrées Java (`CityMoveLauncher`, `AdminDashboard`, `ControlDashboard`, `PassengerDashboard`, `SimulatorDashboard`).
- CORBA : services Admin/Control/Passenger liés via Naming Service ORBD, conforme au serveur et aux clients.
- TCP/JSON : télémétrie Simulator vers le récepteur intégré; le protocole répond ACK/ERROR. L’ACK d’une trame n’est pas présenté comme validation d’un trajet.
- JMS Topic : alertes vers Control Center et Passenger.
- JMS Queue : publication d’incidents et consommateur console séparé `IncidentQueueConsumer`; le README précise que Control Center lit les enregistrements d’incident via CORBA.
- JNDI : ConnectionFactory et destinations référencées dans `jndi.properties`; aucune infrastructure JNDI distincte n’est affirmée.
- Le Mermaid concorde avec cette séparation, notamment entre 08 (interface alertes) et 09 (console broker non disponible).

## 4. Tests, chiffres et réserves

Les chiffres du README correspondent aux rapports consultés et sont présentés comme des résultats datés distincts :

- F5D/F5E : `BUILD SUCCESS`, 168 tests, 0 échec, 0 erreur, 9 ignorés.
- F5W : package reactor `mvn package -DskipTests`, 7/7 entrées `SUCCESS`; tests non relancés par cette commande.
- F6 : 0 test et 0 build/package exécuté.
- Rapports F6 existants : common 19; ui 9; clients 42 ciblés réussis et 1 échec CORBA loopback; Simulator GPS 12, planification 9 et serveur intégré 2 réussis, smoke UI 1 ignoré et 5 échecs d’une ancienne intégration TCP six bus; Launcher `ProcessSupervisorTest` 10/13 et `LauncherSmokeTest` 1/1; run server non globalement certifiable après crash natif d’un fork JMS.
- Les résultats de dates et invocations différentes ne sont pas additionnés comme un run unique.
- Les réserves sur ACK individuels des six bus, ETA post-départ et build final sont conservées.

## 5. Commandes Java/Maven

Vérification statique des POM, versions de plugins, classes `main`, arguments du serveur et nom du JAR Launcher : les exemples sont cohérents avec le projet et avec le prérequis `mvn install`. Le port ORBD `1050`, TCP `9090`, bind loopback et quatrième argument facultatif du serveur sont cohérents avec `AppConfig` et `CityMoveIntegratedServer`. Les chemins JDK/ActiveMQ codés dans le Launcher restent signalés comme spécifiques à cette machine.

Aucune commande Maven/Java n’a été exécutée pendant la revue; aucun processus ou service n’a été touché.

## 6. Dates et éléments opérationnels récents

Des fichiers de log du 6 décembre, plus récents que les rapports F6 du 5 décembre, ont été consultés en lecture seule :

- Le log ActiveMQ rapporte son démarrage vers 09:29 WAT, une récupération KahaDB après arrêt précédent non propre, l’annonce de la Web Console sur le port 8161 et ensuite des avertissements de connexions clientes interrompues. Cela prouve un démarrage consigné dans ce fichier, pas l’état actuel du broker ni une livraison d’alerte Topic.
- Le log serveur consigne `READY CORBA` avec TCP/9090 à 09:30:38 WAT, puis des avertissements « aucune télémétrie récente » pour BUS-101 à BUS-106. `BusCommunicationMonitor` n’émet ce message qu’après détection de télémétrie obsolète. Cette trace ne prouve ni l’état actuel des processus ni la réalisation des départs/trajets.
- Aucune trace récente de départ, d’ACK individuel par bus/course, d’ETA post-départ ou de build final n’a été trouvée parmi les rapports et journaux consultés. Ces critères restent non validés; aucun trajet n’est supposé accompli.

Le README a été mis à jour pour distinguer la date de revue (6 décembre) du contenu des dernières traces. Les captures illustrées restent historiques des 1er, 3 et 4 décembre.

## 7. Corrections réalisées

- Actualisation de l’encadré de statut au 6 décembre en citant précisément les traces du serveur et du broker, sans affirmer que les processus fonctionnent encore ni que les bus ont circulé.
- Ajout d’une section indiquant l’absence de `09-activemq-topic.png`, le rôle différent de 08, et la procédure de capture future en lecture seule.
- Mise à jour du tableau JMS Topic et de la ligne des six courses pour refléter les journaux récents sans conclure à une livraison ou à un trajet.
- Mise à jour de la conclusion; réserves ACK, ETA et build conservées.
- Aucun changement de code, POM, IDL, configuration ou donnée métier; aucun test/build, redémarrage, arrêt ou commit.

## Verdict

**VALIDÉ AVEC RÉSERVES.** La structure et les affirmations vérifiables sont cohérentes, et chaque image réellement intégrée existe. La capture broker 09 manque; les logs du 6 décembre montrent des démarrages et une télémétrie absente pour les six bus à 09:30, mais ne valident ni l’état actuel des services, ni les trajets, ACK individuels ou ETA post-départ. Le build final reste non exécuté.

