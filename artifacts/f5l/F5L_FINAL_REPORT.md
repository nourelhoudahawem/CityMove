# F5L — Diagnostic et validation finale CityMove

**Projet :** D:\Projects\CityMove  
**Date/heure :** 2026-12-04 22:38:54 +01:00 (Africa/Lagos, UTC+01:00)  
**Périmètre :** diagnostic source/traces et validations permises sans intervention sur l’environnement partagé.

## Verdict

# CAUSES NON DÉMONTRÉES — AUCUNE CORRECTION

Aucun changement source, de configuration, de POM, d’IDL ou de données n’a été effectué. La logique du Simulator explique une différence observable dans les traces historiques, mais l’état runtime exact n’a pas pu être relié au code examiné. Le tiret signalé dans Passenger reste sans origine runtime démontrée. La compilation et les tests F5L n’ont pas pu être lancés parce que l’accès à Maven a été refusé; aucune correction n’a donc été compilée ou validée en isolé.

## F5L-A — Diagnostic des bus

### Faits sur la logique du Simulator

BusRoute.seededRoutes() initialise BUS-101, BUS-103 et BUS-105 à startIndex=0, la station d’origine de leur ligne. Les BUS-102, BUS-104 et BUS-106 sont respectivement aux index 2, 3 et 2. Le SimulatedBus initialisé avec un horaire positionne alors sa phase à WAITING si le bus est à l’origine, et REPOSITIONING s’il est ailleurs.

Dans SimulatedBus.advanceScheduled() :

1. un bus hors origine est repositionné vers l’index 0 avant le départ prévu;
2. un bus déjà à l’origine entre dans WAITING et ne progresse pas géographiquement tant que 
nowMillis < departureAtMillis;
3. au départ, le simulateur transmet d’abord la position d’origine et ne commence le mouvement qu’à l’étape suivante.

La comparaison historique correspond à ce chemin : les impairs étaient aux coordonnées d’origine (120,520), (150,180), (220,620); les pairs se trouvaient hors origine et leurs coordonnées ont changé. Les horaires archivés indiquaient des départs le lendemain, 06:00 pour les impairs et 06:15 pour les pairs. Cela donne une explication source cohérente à l’immobilité des impairs pendant cet échantillon, sans établir leur état actuel ni démontrer que l’application active exécutait exactement ces sources.

Cette différence semble relever du comportement de repositionnement pré-départ déjà présent. La supprimer en faisant circuler les bus impairs avant leur départ modifierait le respect du planning et n’est pas justifiée. Faire attendre les pairs à leur station initiale n’établirait pas non plus une correction des bus impairs. Aucune modification de logique n’est donc appliquée.

### TCP et ACK

BusFleetSimulator prépare une étape provisoire, envoie la télémétrie, puis ne commet la position qu’après une réponse TCP positive. En cas de réponse négative, l’étape est abandonnée; en cas d’exception réseau, elle reste en attente et le simulateur marque TCP indisponible.

Les preuves historiques F5K montrent des horodatages serveur actualisés pour les six bus pendant les quatre échantillons, avec état EN_SERVICE, mais n’incluent pas les ACK/rejets TCP corrélés bus par bus. Cette donnée est compatible avec la réception d’actualisations; elle ne prouve pas l’acceptation de chaque pas de mouvement. Aucun test TCP F5L n’a été exécuté.

## F5L-B — Correction Simulator

Aucune cause runtime définitivement démontrée permettant une correction minimale sans changer la sémantique des horaires n’a été établie. Aucun fichier n’a été modifié et aucun test de régression n’a été ajouté.

Les tests existants pertinents relevés dans le dépôt comprennent :

- SimulatedBusGpsTest : départ planifié à l’origine, repositionnement, mouvement et commit après ACK;
- SixBusSimulatorTcpIntegrationTest : tests TCP locaux sur serveur lié au port éphémère, incluant le profil accéléré isolé et le heartbeat en attente;
- les tests Passenger de présentation et les tests serveur de DTO/arrivées;
- ProcessSupervisorTest côté Launcher.

Ces tests n’ont pas été exécutés dans cette mission.

## F5L-C — Diagnostic Passenger

### Chaîne et comportement source

- PassengerDashboardFrame.refreshBuses() récupère les BusDTO via PassengerService.getBusesForLine() périodiquement.
- La vue « Available buses » appelle passengerStatus(bus.status) et affiche un StatusBadge.
- Le mapping affiché distingue les états connus : EN_SERVICE → In service, EN_RETARD → Delayed, EN_PANNE → Breakdown, état nul → Unavailable; la branche restante affiche Out of service.
- Le tableau des arrivées planifiées utilise PassengerScheduledArrivalDisplay.create(), qui obtient le statut depuis le champ ScheduledArrivalDTO.status lorsque statusAvailable est vrai, sinon affiche Unavailable.
- PassengerArrivalDisplay.status() applique la même famille de libellés et renvoie Unavailable pour null ou enum non reconnu.

Dans ces chemins source, l’ETA peut contenir — lorsqu’il n’est pas disponible; cela est distinct de la valeur État. Les chaînes et les tests existants ne démontrent pas comment les fenêtres ouvertes rendent le - rapporté pour les trois bus. Le source ne fournit donc pas une correction fonctionnelle justifiée. La version exacte du JAR chargée dans Passenger et le DTO effectivement reçu par ces instances ne sont pas accessibles ici.

Aucune modification de rendu/design n’a été effectuée.

## F5L-D — Java 8, tests et packaging

### Vérification Java

Commande exécutée :

`powershell
& "C:\Program Files\Java\jdk1.8.0_202\bin\java.exe" -version
`

Résultat réellement observé : java version "1.8.0_202", HotSpot 64-Bit Server VM 25.202-b08.

### Maven

La résolution/l’accès à mvn a retourné **« Accès refusé. »** avant de fournir une version ou d’exécuter Maven. Conformément à la consigne de ne pas contourner un refus Windows, aucune autre voie d’exécution Maven n’a été tentée.

Par conséquent, F5L n’a pas exécuté :

- la suite de tests Simulator, Passenger, serveur ou Launcher;
- les tests intégrés isolés;
- le packaging/construction des sept unités annoncées (parent plus six modules);
- une vérification de dépendances ou JAR générés par cette exécution.

Aucun résultat de tests antérieurs ou historique n’est présenté comme un résultat F5L.

## Tableau des six bus

| Bus | Route/index Simulator source | Départ archivé | Données historiques F5K | Statut Passenger actuel | Conclusion |
| --- | --- | --- | --- | --- | --- |
| BUS-101 | L1, index 0, origine | 05-12-2026 06:00 | Coordonnées fixes à (120,520) durant quatre échantillons; EN_SERVICE, horodatages progressifs | Non disponible runtime; source transforme un état connu en libellé | WAITING pré-départ cohérent avec source; ACK de mouvement non disponible |
| BUS-102 | L1, index 2, hors origine | 05-12-2026 06:15 | Position évolutive dans les mêmes échantillons; EN_SERVICE | Non disponible runtime; source transforme un état connu en libellé | Repositionnement historique cohérent avec source |
| BUS-103 | L2, index 0, origine | 05-12-2026 06:00 | Coordonnées fixes à (150,180); EN_SERVICE, horodatages progressifs | Non disponible runtime; source transforme un état connu en libellé | WAITING pré-départ cohérent avec source; cause runtime non prouvée |
| BUS-104 | L2, index 3, hors origine | 05-12-2026 06:15 | Position évolutive dans les mêmes échantillons; EN_SERVICE | Non disponible runtime; source transforme un état connu en libellé | Repositionnement historique cohérent avec source |
| BUS-105 | L3, index 0, origine | 05-12-2026 06:00 | Coordonnées fixes à (220,620); EN_SERVICE, horodatages progressifs | Non disponible runtime; source transforme un état connu en libellé | WAITING pré-départ cohérent avec source; cause runtime non prouvée |
| BUS-106 | L3, index 2, hors origine | 05-12-2026 06:15 | Position évolutive dans les mêmes échantillons; EN_SERVICE | Non disponible runtime; source transforme un état connu en libellé | Repositionnement historique cohérent avec source |

Les données F5K du tableau datent du 4 décembre vers 12:16–12:17. Ce ne sont pas des observations live au moment de F5L.

## Fichiers consultés

- citymove-simulator/src/main/java/com/citymove/simulator/SimulatedBus.java
- citymove-simulator/src/main/java/com/citymove/simulator/BusFleetSimulator.java
- citymove-simulator/src/main/java/com/citymove/simulator/BusRoute.java
- citymove-simulator/src/main/java/com/citymove/simulator/SimulationPace.java
- citymove-simulator/src/test/java/com/citymove/simulator/SimulatedBusGpsTest.java
- citymove-simulator/src/test/java/com/citymove/simulator/SixBusSimulatorTcpIntegrationTest.java
- citymove-server/src/main/java/com/citymove/server/repository/DataSeeder.java
- citymove-server/src/test/java/com/citymove/server/corba/PassengerScheduledArrivalsTest.java
- citymove-clients/src/main/java/com/citymove/clients/passenger/PassengerDashboardFrame.java
- citymove-clients/src/main/java/com/citymove/clients/passenger/PassengerArrivalDisplay.java
- citymove-clients/src/main/java/com/citymove/clients/passenger/PassengerScheduledArrivalDisplay.java
- citymove-clients/src/test/java/com/citymove/clients/passenger/PassengerArrivalDisplayTest.java
- citymove-clients/src/test/java/com/citymove/clients/passenger/PassengerScheduledArrivalDisplayTest.java
- citymove-launcher/src/test/java/com/citymove/launcher/ProcessSupervisorTest.java
- pom.xml, et les rapports/traces antérieurs F5K nécessaires à la comparaison historique.

Commandes de lecture principales : g -n, g --files, Get-Content, Get-ChildItem, Get-Date. Vérification Java 8 effectuée avec le chemin explicite ci-dessus. mvn -version a été refusé par l’environnement.

## Modifications et environnement partagé

- **Fichiers source/configuration/données modifiés :** aucun.
- **Tests ajoutés :** aucun.
- **Rapport créé :** rtifacts/f5l/F5L_FINAL_REPORT.md.
- **Services CityMove partagés, ActiveMQ, Simulator et fenêtres :** non touchés; aucun démarrage, arrêt ou redémarrage effectué.
- **JMS, TCP, CORBA live :** aucun message, télémétrie ou appel de sonde envoyé dans l’environnement partagé pendant F5L.
- **Start All / Stop Managed Services / Start-Pause-Stop Simulator :** non utilisés.
- **Mode accéléré partagé, mvn clean, commit et push :** non utilisés.

## Actions restantes

1. Réexécuter les tests ciblés et le packaging Java 8 lorsque l’exécution Maven sera accessible par la voie autorisée.
2. Pour prouver l’origine du tiret, capturer dans un diagnostic autorisé la valeur de BusDTO.status/ScheduledArrivalDTO.status reçue et le libellé transmis au composant UI, puis associer le code aux JAR réellement chargés.
3. N’envisager une correction du comportement des bus qu’après décision explicite sur le comportement métier attendu avant l’heure prévue. Toute intervention nécessitant rechargement/redémarrage des fenêtres partagées doit attendre une autorisation.

