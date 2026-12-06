# CityMove --- Application répartie de transport urbain

**Projet universitaire · Java 8 · LSI3 --- Développement d'applications
réparties**

CityMove est un prototype distribué de gestion et de supervision d'un
réseau de bus. Il associe cinq interfaces Swing à un serveur intégré :
Administration, Bus Simulator, Control Center, Passenger Dashboard et
CityMove Launcher.

Les échanges reposent sur CORBA, TCP/JSON et JMS. JNDI fournit les noms
des ressources JMS. Les données métier sont conservées en mémoire et les
positions sont simulées sur une carte schématique. CityMove ne suit ni
ne commande de véhicules réels.

> **État documentaire --- 6 décembre 2026.** Le dernier élément
> opérationnel consulté est constitué de journaux du 6 décembre vers
> 09:30 (WAT). Le journal serveur consigne `READY CORBA` et TCP/9090 à
> 09:30:38, puis signale qu'aucun des six bus n'a de télémétrie récente.
> Cela ne prouve pas que ces processus sont encore actifs ni qu'un
> trajet a été effectué. Le journal ActiveMQ note un démarrage vers
> 09:29, une récupération KahaDB après un arrêt précédent non propre et
> des connexions clientes interrompues ensuite ; il ne prouve pas une
> livraison d'alerte sur le Topic. Les ACK individuels des six courses,
> l'ETA après départ et un build final frais restent non validés. Les
> captures présentées sont historiques.

------------------------------------------------------------------------

## Sommaire

1. Présentation et objectifs
2. Interfaces de l'application
3. Architecture et communications
4. Technologies, serveurs et services
5. Structure du dépôt
6. Galerie des captures d'écran
7. Prérequis et installation
8. Configuration
9. Démarrage avec CityMove Launcher
10. Parcours de démonstration
11. État des validations
12. Validation et tests
13. Limites connues
14. Conclusion

------------------------------------------------------------------------

## 1. Présentation et objectifs

CityMove illustre la conception d'une application répartie autour d'un
réseau de transport simulé. Le projet met en œuvre :

-   le partage des données du réseau dans un dépôt serveur en mémoire ;
-   la gestion et la consultation des données métier via CORBA ;
-   le transport de télémétrie GPS simulée par TCP/JSON ;
-   la publication asynchrone d'alertes et d'incidents par JMS ;
-   la résolution des ressources JMS par JNDI ;
-   la simulation des trajets, arrêts, retards et pannes ;
-   la supervision locale de processus par un Launcher qui vérifie leur
    identité avant de les gérer.

**Périmètre :** les bus, positions et trajets sont simulés. La carte est
schématique et ne constitue pas un système de navigation ou de suivi de
véhicules réels.

## 2. Interfaces de l'application

  -----------------------------------------------------------------------
  Interface                           Rôle
  ----------------------------------- -----------------------------------
  **CityMove Launcher**               Démarre et supervise ActiveMQ,
                                      ORBD, le serveur, le simulateur et
                                      les trois dashboards. Il distingue
                                      les processus enfants qu'il a
                                      lancés des processus externes et
                                      peut refuser un arrêt si l'identité
                                      n'est pas vérifiable. Fermer sa
                                      fenêtre ne ferme que le Launcher.

  **Administration**                  Gère les bus, lignes, stations,
                                      l'ordre des arrêts et les courses
                                      planifiées via Admin CORBA.

  **Bus Simulator**                   Simule la flotte et envoie la
                                      télémétrie par TCP. Présente l'état
                                      de simulation, la connexion et le
                                      journal d'événements.

  **Control Center**                  Affiche la carte, la flotte, les
                                      lignes et les événements. Les
                                      instantanés et enregistrements
                                      d'incident sont consultés par CORBA
                                      ; les alertes sont consommées
                                      depuis le Topic JMS.

  **Passenger Dashboard**             Présente les lignes, stations,
                                      horaires, carte, arrivées et
                                      estimations fournies par le
                                      serveur, ainsi que les alertes
                                      publiques JMS. Une ETA pertinente
                                      dépend de données valides et
                                      récentes.
  -----------------------------------------------------------------------

## 3. Architecture et communications
![Description de l'image](images/mermaid-diagram.png)
### 3.1 Rôle des protocoles

-   **CORBA --- services distribués :** l'Integrated Server publie
    `AdminService`, `ControlService` et `PassengerService` dans le
    Naming Service ORBD. Les clients résolvent ces noms puis effectuent
    des appels distants. Control Center consulte les enregistrements
    d'incident par CORBA.
-   **TCP/JSON --- télémétrie :** Simulator envoie des lignes JSON de
    type `TELEMETRY` ou `HEARTBEAT`. Les champs comprennent notamment le
    bus, la ligne, les coordonnées, la vitesse, l'état, la station cible
    et l'horodatage. Selon le mode, la trame contient également la
    course et le type de mouvement. Le serveur valide la trame, la
    relation bus/ligne, sa date et la proximité des coordonnées avec le
    segment visé avant la mise à jour du dépôt.
-   **ACK TCP --- réponse de protocole :** après traitement d'une trame,
    le serveur répond `ACK` ou `ERROR`. Le Simulator peut afficher un
    événement d'acquittement. Cela ne prouve pas un trajet complet ni la
    validation des six bus : il faut corréler chaque bus, course, trame
    et réponse.
-   **JMS Topic `citymove.alerts` --- diffusion des alertes :** le
    serveur publie les alertes ; Control Center et Passenger s'abonnent
    au Topic. Les abonnements sont non durables : une interface
    déconnectée ne rejoue pas les alertes manquées.
-   **JMS Queue `citymove.incidents` --- messages d'incident :** le
    serveur publie les messages dans la file. `IncidentQueueConsumer`
    les affiche dans une console. Control Center lit ses enregistrements
    d'incident via CORBA ; il ne consomme pas directement cette Queue.
-   **JNDI --- résolution JMS :**
    `citymove-common/src/main/resources/jndi.properties` mappe
    `connectionFactory`, `CityMoveAlerts` et `CityMoveIncidents` aux
    ressources ActiveMQ. Il s'agit du contexte JNDI utilisé par
    l'application, pas d'un serveur JNDI distinct.
-   **Launcher --- supervision locale :** il démarre et contrôle des
    composants locaux. Ce lien n'est pas un protocole métier.

Le TCP écoute sur `127.0.0.1` par défaut. CORBA et TCP ne fournissent
pas d'authentification ni de chiffrement dans cette configuration de
démonstration.

## 4. Technologies, serveurs et services

### 4.1 Technologies

  -----------------------------------------------------------------------
  Technologie             Version / configuration Utilisation dans
                          relevée                 CityMove
  ----------------------- ----------------------- -----------------------
  Java                    Oracle JDK 8u202 (audit Langage et
                          antérieur)              environnement
                                                  d'exécution, notamment
                                                  pour ORBD/CORBA.

  Maven                   3.9.16 (audit           Build multi-module et
                          antérieur)              lancement Exec.

  Swing / FlatLaf         FlatLaf 3.5.4           Interfaces graphiques
                                                  de bureau.

  Gson                    2.15.0                  Sérialisation et
                                                  désérialisation JSON.

  CORBA / IDLJ            Plugin IDLJ 1.2.2       Contrats IDL et
                                                  services distants sous
                                                  JDK 8.

  ActiveMQ Classic        5.16.8                  Broker de messagerie
                                                  JMS.

  JMS / JNDI              Configuration dans      Alertes, messages
                          `citymove-common`       d'incident et
                                                  résolution des
                                                  ressources.

  SLF4J / Logback         1.7.36 / 1.2.13         Journalisation de
                                                  l'application.

  JUnit Jupiter           5.11.4                  Tests présents dans les
                                                  modules.

  Plugins Maven           Compiler 3.11.0,        Compilation Java 8,
                          Surefire 3.2.5, Shade   tests, assemblage du
                          3.5.3, Exec 3.5.0       Launcher et lancement
                                                  des classes.
  -----------------------------------------------------------------------

Les versions Java et Maven proviennent d'audits antérieurs ; elles n'ont
pas été recontrôlées lors de la finalisation documentaire.

### 4.2 Serveurs et infrastructures

  -----------------------------------------------------------------------
  Composant                           Fonction
  ----------------------------------- -----------------------------------
  **CityMove Integrated Server**      Serveur métier central. Il héberge
                                      le dépôt mémoire, les services
                                      CORBA, le récepteur TCP et les
                                      producteurs JMS.

  **ORBD**                            Naming Service CORBA permettant aux
                                      clients de retrouver les objets
                                      distants enregistrés par le
                                      serveur.

  **ActiveMQ Broker**                 Broker de messagerie qui transporte
                                      les messages JMS vers les Topics et
                                      Queues.

  **Récepteur TCP intégré**           Composant du serveur central qui
                                      reçoit et traite les trames de
                                      télémétrie envoyées par le
                                      simulateur.

  **JNDI**                            Mécanisme de résolution des
                                      ressources JMS configurées. Dans
                                      cette architecture, ce n'est pas un
                                      broker ni un serveur indépendant.
  -----------------------------------------------------------------------

### 4.3 Services applicatifs

  -----------------------------------------------------------------------
  Service                             Fonction
  ----------------------------------- -----------------------------------
  Admin CORBA                         Gestion des bus, lignes, stations,
                                      arrêts et courses.

  Control CORBA                       Consultation de la flotte, des
                                      informations réseau et des
                                      enregistrements d'incident.

  Passenger CORBA                     Consultation des lignes, stations,
                                      horaires, arrivées et estimations
                                      ETA.

  TCP Telemetry                       Réception et validation des
                                      messages `TELEMETRY` et
                                      `HEARTBEAT`.

  TCP ACK                             Retour `ACK` ou `ERROR` après
                                      traitement d'une trame.

  JMS Topic                           Diffusion des alertes publiques
                                      vers les abonnés Control Center et
                                      Passenger.

  JMS Queue                           Distribution des messages
                                      d'incident vers un consommateur de
                                      démonstration en console.

  Launcher                            Démarrage et supervision locale des
                                      composants dont l'identité de
                                      processus est vérifiée.
  -----------------------------------------------------------------------

Les services décrits ci-dessus correspondent à l'architecture
documentée. Leur présence dans le code ne signifie pas que leur
fonctionnement opérationnel actuel est intégralement validé.

## 5. Structure du dépôt

``` text
CityMove/
├── pom.xml                         # Parent Maven : six modules
├── citymove-common/
│   └── src/main/{idl,java,resources}
├── citymove-server/
│   └── src/main/{java,resources}
├── citymove-ui/
│   └── src/main/{java,resources}
├── citymove-simulator/
│   └── src/main/java
├── citymove-clients/
│   └── src/main/{java,resources}
├── citymove-launcher/
│   └── src/main/java
├── docs/
│   └── screenshots/
└── artifacts/
    ├── f5w/
    ├── f6/
    └── f7/
```

  -----------------------------------------------------------------------
  Module Maven                        Contenu principal
  ----------------------------------- -----------------------------------
  `citymove-common`                   Modèles, DTO, contrats IDL, codec
                                      TCP/JSON, configuration JNDI et
                                      clients JMS communs.

  `citymove-server`                   `CityMoveIntegratedServer`, dépôt
                                      mémoire, TCP, servants CORBA,
                                      surveillance des bus, publication
                                      Topic/Queue et consommateurs
                                      console.

  `citymove-ui`                       Thème, composants Swing, cartes,
                                      navigation et éléments partagés.

  `citymove-simulator`                `SimulatorDashboard`, flotte
                                      simulée, état des courses et client
                                      TCP.

  `citymove-clients`                  `AdminDashboard`,
                                      `ControlDashboard`,
                                      `PassengerDashboard` et leurs vues.

  `citymove-launcher`                 `CityMoveLauncher`, garde Java 8 et
                                      supervision des processus enfants.
  -----------------------------------------------------------------------

## 6. Galerie des captures d'écran

### 6.1 --- Capture 01 : CityMove Launcher

![Description de l'image](images/M1.png)

### 6.2 --- Capture 02 : Administration --- bus, lignes et stations
![Description de l'image](images/Admin.png)
#### Gestion des bus
![Description de l'image](images/bus.png)
#### Gestion des lignes
![Description de l'image](images/lignes.png)

### 6.3 --- Capture 03 : Control Center --- carte et supervision
![Description de l'image](images/control.png)
#### Alertes et incidents
![Description de l'image](images/incident.png)

### 6.4 --- Capture 04 : Bus Simulator --- flotte et télémétrie
![Description de l'image](images/s.png)

### 6.5 --- Capture 05 : Passenger Dashboard --- horaires et estimations
![Description de l'image](images/pa.png)

### 6.6 --- Capture 06 : Passenger --- arrivées et ETA
![Description de l'image](images/planing.png)

### 6.7 --- Capture 07 : Journal TCP --- exemple d'acquittement
![Description de l'image](images/tcp.png)
### 6.8 --- Capture 09 : Console ActiveMQ --- Topic `citymove.alerts`
La console Web ActiveMQ affiche le Topic `citymove.alerts`,
avec 2 consommateurs, 12 messages enqueued et 18 messages dequeued.
Ces compteurs témoignent d'une activité du Topic au moment de la capture.
![Description de l'image](images/alerts.png)

## 7. Prérequis et installation

### 7.1. Prérequis

Pour utiliser CityMove, l'environnement suivant est nécessaire :

- **Système d'exploitation :** Windows.
- **Java :** JDK 8, nécessaire pour l'exécution de CORBA/ORBD.
- **ActiveMQ Classic :** version 5.16.8, pour la communication JMS.

**Maven 3.9.16** est nécessaire uniquement pour compiler, tester ou modifier le projet. Il n'est pas nécessaire pour lancer l'application déjà préparée.

### 7.2. Lancement de l'application

Le lancement normal de CityMove s'effectue à travers l'interface **CityMove Launcher**.

1. Vérifier que le service ActiveMQ est démarré.
2. Ouvrir CityMove Launcher.
3. Cliquer sur **Start All** pour démarrer les composants gérés par le Launcher.
4. Vérifier l'état des composants dans l'interface.
5. Accéder aux différentes interfaces de CityMove.

### 7.3. Compilation pour le développement

Pour les développeurs souhaitant compiler le projet, utiliser JDK 8 et Maven 3.9.16 depuis le répertoire racine :

```powershell
mvn install
```

Cette commande lance également les tests configurés. Elle doit être exécutée lorsque les applications n'utilisent pas les fichiers compilés dans `target/classes`.
## 8. Configuration

  Paramètre                Valeur par défaut ou fichier
  ------------------------ ------------------------------------------------------
  Naming Service CORBA     `localhost:1050`
  TCP télémétrie           Port `9090`, bind `127.0.0.1`
  ActiveMQ                 `tcp://localhost:61616`
  JNDI ConnectionFactory   `connectionFactory`
  JNDI Topic               `CityMoveAlerts` → `citymove.alerts`
  JNDI Queue               `CityMoveIncidents` → `citymove.incidents`
  Timeout télémétrie       30 s, vérification toutes les 5 s
  Fichier JNDI             `citymove-common/src/main/resources/jndi.properties`

`CityMoveIntegratedServer` accepte jusqu'à quatre arguments positionnels
: `hostORBD portORBD portTCP adresseBindTCP`. Les trois premiers sont
ceux des commandes ci-dessous ; le quatrième est facultatif. La
propriété `-Dcitymove.tcp.bindAddress=...` peut aussi fixer l'adresse.

TCP et CORBA n'étant pas chiffrés ni authentifiés dans cette
configuration, ne pas les exposer à un réseau non fiable.

Chemins Windows du Launcher relevés dans `ProcessSupervisor.java` :

-   JDK : `C:\Program Files\Java\jdk1.8.0_202`
-   ActiveMQ : `D:\Apache\ActiveMQ\apache-activemq-5.16.8`

La racine du projet est recherchée depuis le répertoire courant ou les
classes ; `-Dcitymove.project.dir=...` est facultatif. Ces chemins
dépendent de la machine.

## 9. Démarrage avec CityMove Launcher

Après un packaging qui produit le JAR ombré, depuis la racine du projet
:

``` powershell
Set-Location 'D:\Projects\CityMove'
& 'C:\Program Files\Java\jdk1.8.0_202\bin\java.exe' -jar '.\citymove-launcher\target\citymove-launcher-1.0.0-SNAPSHOT-shaded.jar'
```

Ce nom de JAR assemblé est documenté après le packaging F5W ; le POM
configure son manifeste et Shade pour
`com.citymove.launcher.CityMoveLauncher`. La commande n'a pas été
exécutée durant cette mission. Le Launcher exige Java 8 et les chemins
locaux ci-dessus.

Il supervise sept composants : ActiveMQ, ORBD, serveur, simulateur,
Administration, Control Center et Passenger. Ne pas démarrer une copie
d'un service déjà actif. Les composants externes/non gérés ne sont pas
nécessairement connectés.

`Stop Managed Services` vise seulement les enfants dont l'identité est
vérifiable ; ne pas contourner un refus `REFUSED_UNVERIFIED`. Exit ferme
uniquement la fenêtre Launcher.

### Arrêt manuel et actions de contrôle

Dans le terminal du serveur intégré, saisir `stop` pour l'arrêter
proprement ; fermer ensuite les dashboards. Arrêter ORBD par `Ctrl+C`,
puis ActiveMQ depuis son répertoire avec `.\bin\activemq.bat stop`.

Si le Launcher a démarré un composant, utiliser uniquement l'action
gérée correspondante lorsque son identité est vérifiée ; son bouton Exit
ne stoppe pas les processus enfants. Dans Control Center, les alertes
peuvent être acquittées et les incidents résolus selon les actions de
l'interface.

Les vues carte/flotte se rafraîchissent périodiquement depuis le serveur
(environ 1,2 à 1,4 seconde selon la vue auditée). Les catalogues de
lignes et stations sont rechargés lors de la connexion ou d'un
rafraîchissement explicite.

## 10. Parcours de démonstration

1.  Démarrer les services nécessaires : ActiveMQ, ORBD et le serveur   central..
2.  Ouvrir CityMove Launcher et démarrer les composants de l'application.
3.  Consulter le tableau de bord Admin pour visualiser les bus, les lignes et les courses.
4.  Connecter le simulateur et observer l'évolution des positions des bus.
5.  Consulter Control Center pour suivre les bus sur la carte et visualiser les incidents et les alertes..
6. Consulter Passenger pour afficher les informations destinées aux voyageurs, notamment les horaires et les estimations d'arrivée (ETA).
7.  Observer les échanges entre les composants à travers les communications TCP, CORBA et JMS.

Remarque : la carte représente le réseau local défini dans CityMoveNetworkDefinition. Une unité correspond à 100 mètres. Les distances et les ETA sont des estimations et ne constituent pas un service de navigation GPS réel.

## 11. État des validations

  ---------------------------------------------------------------------------------------------------------------------------------------------------------------
  Élément             Fonctionnalité           État                Preuve                                                               Limite
  ------------------- ------------------------ ------------------- -------------------------------------------------------------------- -------------------------
  `citymove-common`   Modèles, DTO, codecs,    **Testé en          F6 : 19 tests réussis                                                Rapport antérieur ; pas
                      types CORBA et           isolation**                                                                              de rerun ici.
                      configuration                                                                                                     

  Administration      Bus, lignes, stations,   **Observé en        F5W : interface connectée ; archive 6 bus, 3 lignes, 12 stations     Aucune observation
                      arrêts et courses via    fonctionnement**                                                                         fraîche ; jeux de données
                      CORBA                                                                                                             variables.

  Control Center      Carte/flotte/incidents   **Observé ;         F5W rapporte serveur connecté et alertes ; code sépare sources       Santé broker courante non
                      CORBA ; alertes Topic    intégration finale  incident/alerte                                                      certifiée ; fenêtre
                      JMS                      non validée**                                                                            minimisée.

  Passenger           Lignes, stations,        **Implémenté ; ETA  Code et vues historiques inspectés                                   Aucune ETA post-départ
                      horaires/ETA CORBA ;     après départ non                                                                         avec télémétrie fraîche
                      alertes publiques JMS    validée**                                                                                en F6.

  Simulator           Trajets simulés et       **Testé en          GPS simulé 12/12 ; F5W observait TCP et deux ACK (BUS-101/104) ;     Pas d'ACK individuel
                      émission TCP/JSON        isolation et        archive montre BUS-101                                               archivé pour les six ;
                                               observé ; six bus                                                                        tous hors ligne dans la
                                               non validés**                                                                            dernière observation F6.

  TCP serveur         Validation de trame et   **Testé en          `TcpTelemetryServerTest` 7/7 dans un rapport antérieur ;             Ancienne intégration 6
                      réponse ACK/ERROR        isolation ; six     codec/récepteur inspectés                                            bus : 5 timeouts ; cause
                                               trajets live non                                                                         de l'état F6 inconnue.
                                               validés**                                                                                

  CORBA / ORBD        Nommage et services      **Observé ; test    Clients connectés en F5W ; `IntegratedServerProcessTest` 2/2         Test CORBA loopback F6
                      distants                 isolé variable      récemment                                                            échoué sous restriction
                                               selon                                                                                    socket ; pas de
                                               l'environnement**                                                                        revalidation live F6.

  JMS Topic           Alertes vers Control     **Implémenté et     F5W rapporte des alertes réelles visibles ; journal ActiveMQ du 6    Ces avertissements ne
                      Center et Passenger      observé ; réserves  décembre note le démarrage du broker vers 09:29 puis des             prouvent ni une panne ni
                                               de validation**     avertissements de connexions interrompues                            une livraison du Topic ;
                                                                                                                                        santé actuelle et
                                                                                                                                        messages publiés non
                                                                                                                                        vérifiés. Un fork JMS de
                                                                                                                                        test a crashé en natif.

  JMS Queue           Publication et           **Implémenté ; test Producer/consumer présents ; test d'intégration couvre               Pas de preuve de
                      consommation console     isolé rapporté ;    résolution/livraison                                                 consommation live ;
                      d'incidents              runtime actuel non                                                                       Control Center n'utilise
                                               validé**                                                                                 pas directement cette
                                                                                                                                        Queue.

  JNDI                Résolution               **Testé en          `jndi.properties` et test                                            Ne certifie pas la
                      ConnectionFactory, Topic isolation**         `shouldResolveConnectionFactoryTopicAndQueueThroughInitialContext`   connexion actuelle au
                      et Queue                                                                                                          broker.

  Launcher            Orchestration locale et  **Implémenté ;      Code/POM et interface historique inspectés ; smoke test 1/1          `ProcessSupervisorTest`
                      arrêt limité aux enfants fiabilité complète                                                                       10/13 ; cycle Start
                      vérifiés                 non validée**                                                                            All/Stop Managed non
                                                                                                                                        certifié.

  Six courses         Départ, télémétrie, ACK  **Non validé**      F6 : courses planifiées le 6 décembre ; journal serveur vers         Aucun départ ni ACK
                      et progression par bus                       09:30:38 signalant une absence de télémétrie récente pour les six    individuel post-départ ;
                                                                   bus                                                                  ne pas revendiquer six
                                                                                                                                        trajets.

  Build et JAR actifs Compilation fraîche et   **Non validé en     F5W : package `-DskipTests` réussi sur 7/7 entrées reactor           Pas de build F6 ; JAR
                      identification runtime   F6**                                                                                     réellement chargé par
                                                                                                                                        processus inconnu.
  ---------------------------------------------------------------------------------------------------------------------------------------------------------------

## 12. Validation et tests

Le projet CityMove a fait l'objet de plusieurs campagnes de tests et de validations portant sur les différents modules : serveur, interfaces, simulateur, clients et Launcher.

Les résultats détaillés, les tests réussis, les anomalies identifiées et les limites de validation sont conservés dans les rapports techniques du dossier `artifacts/`.

**Remarque :** les résultats des différentes campagnes correspondent à des exécutions distinctes et ne doivent pas être considérés comme un unique test global. Le fonctionnement complet des six courses en conditions réelles reste à confirmer.
## 13. Limites connues

-   Les données opérationnelles sont en mémoire et
    réinitialisées/reseedées au redémarrage ; aucune base métier
    persistante n'est configurée.
-   Les positions GPS sont simulées. Une panne suspend le déplacement ;
    la suspension de télémétrie laisse le bus simulé avancer, mais
    arrête l'envoi de positions.
-   Le serveur utilise un timeout de 30 s et un contrôle toutes les 5 s
    ; une télémétrie absente fait passer un bus hors ligne.
-   Les Topics JMS sont non durables ; les abonnés déconnectés ne
    reçoivent pas l'historique des alertes manquées.
-   Les producteurs possèdent des outboxes mémoire séparées, limitées à
    1 000 messages. Une file pleine rejette et journalise le nouvel
    envoi tandis que l'événement reste dans le dépôt. Les tentatives
    reprennent par délai exponentiel de 500 ms à 30 s ; une fermeture
    JVM abrupte peut perdre les messages en attente. Une confirmation
    broker incertaine peut produire une redélivrance ; l'arrêt propre
    tente une courte vidange.
-   CORBA et TCP ne sont ni chiffrés ni authentifiés dans cette
    configuration. Garder ces services sur loopback ou un réseau de
    confiance.
-   Le Launcher s'appuie sur l'inspection des processus Windows. Un état
    externe/non géré n'indique pas si l'application est connectée, et un
    refus d'arrêt ne doit pas être contourné.
-   L'affichage et l'ergonomie nécessitent une validation humaine ; tous
    les comportements graphiques ne sont pas automatisés.
-   Audit F6 : aucun dépôt Git détecté. Les répertoires `target`, bases
    `orb.db`, rapports de crash JVM et journaux de runtime sont des
    artefacts locaux ; ne pas les confondre avec les sources à remettre.
-   Les captures sont historiques ; elles ne remplacent pas une
    vérification de santé avant démonstration.

## 14. Conclusion

CityMove rassemble un serveur Java 8 multi-protocole, six modules Maven et cinq interfaces de démonstration. Le projet illustre l'utilisation de CORBA, TCP/JSON, JMS et JNDI dans une application répartie de supervision d'un réseau de transport simulé.

Cette documentation distingue les fonctionnalités décrites dans le code, les tests isolés, les observations et les validations d'intégration.

Les captures illustrent des sessions antérieures. Le fonctionnement complet des six trajets, les ACK individuels, l'ETA après départ et un build final frais restent à confirmer.

CityMove constitue un prototype pédagogique de communication et de supervision réparties, avec des limites de validation clairement identifiées.
