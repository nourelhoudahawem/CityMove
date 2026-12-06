# F5O — Rapport final de stabilisation CityMove

**Projet :** `D:\Projects\CityMove`  
**Date de validation :** 5 décembre 2026 (Africa/Lagos, UTC+01:00)  
**Verdict : `F5O PARTIELLEMENT VALIDÉ`**

## 1. Résumé exécutif

Le packaging des sept projets Maven a réussi sous Java 8 et Maven 3.9.16. Les tests ciblés exécutés pendant F5O totalisent **46 tests réussis, 0 échec, 0 erreur, 0 ignoré** : Simulator (12), Passenger (9), services Passenger/ETA (15) et Launcher (10 méthodes sans vérification réelle CIM/loopback). Aucun `mvn clean` n’a été utilisé.

Les éléments disponibles ne justifient aucune correction de code : la logique des bus planifiés attend leur départ et ne valide les pas de mouvement qu’après ACK; les formatteurs Passenger inspectés ont des libellés explicites; la supervision Launcher refuse prudemment les identités non vérifiées. Les réserves décisives restent runtime : loopback TCP refusé par Windows, accès CIM refusé, jar actif de Passenger impossible à identifier, et aucune observation directe des six bus aux départs du 5 décembre.

F5F avait démontré dans une copie isolée qu’un scénario planifié synthétique des six bus progresse par TCP avec ACK jusqu’aux terminus et se reflète dans CORBA et les dashboards. Ce résultat valide ce scénario isolé historique; il ne remplace pas une vérification de l’état courant des courses de démonstration dans l’environnement partagé. Les services partagés n’ont pas été démarrés, arrêtés, redémarrés ni sollicités par F5O.

## 2. BUS-101, BUS-103 et BUS-105

### Audit du code et cause du comportement

`BusRoute.seededRoutes()` initialise BUS-101/103/105 à l’index 0, leur station d’origine. BUS-102/104/106 commencent respectivement aux index 2/3/2 et doivent se repositionner. `SimulatedBus` place donc les impairs en `WAITING` et les pairs en `REPOSITIONING` lorsqu’ils ont un départ futur. `advanceScheduled()` respecte le départ prévu. `BusFleetSimulator` envoie le pas provisoire et n’applique la position qu’après une réponse TCP positive; en cas d’exception, l’étape reste en attente. L’ACK est donc une condition effective de progression.

Les rapports F5F–F5N relèvent les courses impaires à 06:00 et paires à 06:15 le 5 décembre 2026 (heure de Tunis, UTC+01:00). À l’heure de rédaction, ces horaires sont passés, mais les services partagés n’ont pas été interrogés; le comportement à l’heure de départ du jour reste **non observé en F5O**. Les données historiques de F5G/F5H/F5K montrent des heartbeats/horodatages actualisés et des coordonnées fixes pour les impairs dans les échantillons archivés, tandis que les pairs avaient bougé; ce ne sont pas des données live ni des ACK corrélés.

| Bus | Ligne / index initial | Départ archivé | Phénomène étayé | Validation runtime du 5 déc. |
| --- | --- | --- | --- | --- |
| BUS-101 | L1 / 0, origine | 06:00 | Attente planifiée cohérente avant départ; mouvement non établi par les anciens échantillons | Non disponible |
| BUS-102 | L1 / 2 | 06:15 | Repositionnement requis depuis une station non origine | Non disponible |
| BUS-103 | L2 / 0, origine | 06:00 | Attente planifiée cohérente avant départ; mouvement non établi par les anciens échantillons | Non disponible |
| BUS-104 | L2 / 3 | 06:15 | Repositionnement requis depuis une station non origine | Non disponible |
| BUS-105 | L3 / 0, origine | 06:00 | Attente planifiée cohérente avant départ; mouvement non établi par les anciens échantillons | Non disponible |
| BUS-106 | L3 / 2 | 06:15 | Repositionnement requis depuis une station non origine | Non disponible |

L’intégration F5F dans `artifacts/f5f/isolated/project` a exercé six courses `F5F-TEST-` isolées : télémétrie acquittée, positions/timestamps évolutifs, lectures CORBA et Control/Passenger cohérentes, ETA et arrivée aux terminus. Il s’agit d’une preuve antérieure sur horaires synthétiques isolés, pas d’une observation du planning partagé du 5 décembre. Aucun changement d’horaires ou de règle métier n’est justifié.

## 3. Tiret dans Passenger

La chaîne examinée est `BusState → CorbaDtoMapper → BusDTO / ScheduledArrivalDTO → PassengerService → refreshBuses() → modèle → passengerStatus()/PassengerArrivalDisplay → StatusBadge ou cellule STATUS`. Le statut de la liste des bus est séparé de l’ETA; la colonne ETA et les arrivées planifiées suivent des chemins distincts.

Les enums connus sont rendus comme `In service`, `Delayed`, `Breakdown` et `Out of service`. Les chemins de statut indisponible/null rendent `Unavailable` (le mapper serveur convertit aussi un état bus nul en `HORS_LIGNE`). Aucun formatteur/passager inspecté n’émet `-` pour l’état. Les tirets/`—` repérés servent à d’autres données, notamment ETA/temps/identifiants. Les tests Passenger exécutés en F5O couvrent les deux affichages ciblés : 9 tests, tous réussis.

La cause exacte du tiret affiché n’est **pas localisée** : aucun DTO live reçu, texte de cellule live, ni contenu de la fenêtre active n’a été observé. Il n’y a donc pas de correction de rendu démontrée à appliquer.

### JAR réellement chargé

L’empreinte du JAR construit prouve le contenu d’un artefact présent, pas son chargement par une fenêtre existante. Les rapports F5M/F5N indiquent que l’interrogation CIM read-only a été refusée et que les traces disponibles ne donnent pas le PID/classpath Passenger. Le JAR réellement actif demeure **inconnu**; aucune conclusion sur une ancienne version active n’est tirée.

## 4. TCP Simulator et restriction loopback

Les cinq tests `SixBusSimulatorTcpIntegrationTest` consignés en F5M expirent avant leurs assertions de mouvement/ACK : aucun rafraîchissement attendu n’est reçu. La sonde F5N, utilisant un listener loopback local et son client, a réussi le bind puis reçu le refus Windows « accès à un socket de manière interdite par ses autorisations ». Cette preuve relie les expirations au blocage d’environnement; elle ne démontre pas un défaut du protocole ou des trajectoires.

F5O n’a pas relancé ces tests TCP. Il n’existe pas de session TCP autorisée accessible dans ce contexte. Les cinq vérifications sont classées **BLOQUÉES PAR L’ENVIRONNEMENT** pour la validation F5O, et non réussies. Les assertions de reconnexion, pause/reprise et états retard/panne/reprise n’ont donc pas été validées par ces tests dans cette session. Aucun contournement Windows, changement de pare-feu, message JMS ou télémétrie vers l’environnement partagé n’a été effectué.

## 5. Launcher, identité et CIM

`WindowsProcessInspector` dépend de PowerShell/CIM pour le PID, parent, date de création, exécutable, ligne de commande, token et propriétaires des ports surveillés. `ProcessSupervisor` n’assimile pas une identité inaccessible à une sortie : il conserve un résultat non vérifié et refuse l’arrêt (`REFUSED_UNVERIFIED`). Cette conséquence est nécessaire à la distinction MANAGED/EXTERNAL et à la protection contre l’arrêt d’un PID non authentifié.

F5N a documenté le refus d’accès CIM et les deux tests de cycle de vie retournant `REFUSED_UNVERIFIED`; la sonde de port ouvert échouait également car elle exige une connexion cliente loopback. F5O a exécuté dix méthodes Launcher sûres : démarrage/ordre/rollback avec fixtures contrôlées, anti-doublon, identités simulées, refus d’identité incertaine, conflit de port et commandes Java 8. Résultat : **10/10 réussis**. Les méthodes qui exigent l’inspection réelle d’un enfant ou une connexion loopback n’ont pas été relancées. Aucune API Windows alternative autorisée et testable n’a été établie dans les preuves disponibles; le comportement sécurisé est conservé.

L’état CIM des processus et ports courants, ainsi que l’état final des éventuelles fixtures antérieures mentionnées en F5N, reste **non vérifié**. Les fixtures des tests F5O ont été gérées par le harness de test; aucun processus n’a été arrêté manuellement.

## 6. Tests et validations F5O

| Sélection fraîche sous Java 8 | Réussis | Échecs | Erreurs | Ignorés |
| --- | ---: | ---: | ---: | ---: |
| `SimulatedBusGpsTest` | 12 | 0 | 0 | 0 |
| Passenger `PassengerArrivalDisplayTest`, `PassengerScheduledArrivalDisplayTest` | 9 | 0 | 0 | 0 |
| Serveur `PassengerEtaTest`, `PassengerScheduledArrivalsTest` | 15 | 0 | 0 | 0 |
| Launcher `ProcessSupervisorTest` (10 méthodes sûres sélectionnées) | 10 | 0 | 0 | 0 |
| **Total des tests frais F5O** | **46** | **0** | **0** | **0** |

Commandes de test : sélection Maven par modules/classes (Simulator, Clients, Server avec leurs dépendances, puis Launcher), avec `-Dsurefire.failIfNoSpecifiedTests=false`. Les cinq tests TCP et les trois méthodes Launcher déjà bloquées par loopback/CIM ont été exclus. Les anciens rapports Surefire des tests TCP ou Launcher ne sont pas comptés dans ces 46 tests frais.

### Packaging des sept projets

Commande : `mvn.cmd -B -DskipTests package`, exécutée avec `C:\Program Files\Java\jdk1.8.0_202` et Maven `D:\Apache\Maven\apache-maven-3.9.16`. Résultat : `BUILD SUCCESS`, code retour 0, les sept projets du réacteur `SUCCESS` (Parent, Common, Server, Shared Swing UI, Clients, Simulator, Launcher). `mvn clean` n’a pas été exécuté. Shade a émis des avertissements de chevauchement META-INF/module-info sans échec. Le préambule `Accès refusé.` apparaît avant les logs Maven, mais Maven s’exécute et termine avec succès; son origine n’est pas attribuée.

| JAR présent après packaging | Octets | Modifié (heure locale) | SHA-256 |
| --- | ---: | --- | --- |
| `citymove-common/target/citymove-common-1.0.0-SNAPSHOT.jar` | 130675 | 2026-12-04 22:48:49 +01:00 | `75C98299ECE0F191D3EF9092075562A5F45C4940E31B38D9D3A7A8FB017B5197` |
| `citymove-server/target/citymove-server-1.0.0-SNAPSHOT.jar` | 81738 | 2026-12-04 22:48:51 +01:00 | `8A24CD3D06A5B21D61CBEA5B1915ED886FA902831C06B9AD7E42F95D61F48981` |
| `citymove-ui/target/citymove-ui-1.0.0-SNAPSHOT.jar` | 68434 | 2026-12-03 19:35:46 +01:00 | `A117F98B7A3C45590141E3986E6815767B8459FB5F516E01E27D03391171BCBF` |
| `citymove-clients/target/citymove-clients-1.0.0-SNAPSHOT.jar` | 223120 | 2026-12-05 06:12:30 +01:00 | `E67B02FC6C7AFE47E45F26E09FEC6D0765DB8B143C38EB25E7C09FA365392B2E` |
| `citymove-simulator/target/citymove-simulator-1.0.0-SNAPSHOT.jar` | 82776 | 2026-12-04 22:48:56 +01:00 | `5D32568AF4E3A04446104629832A440B81836B8E3E8D5D9D0270033E8F17074D` |
| `citymove-launcher/target/citymove-launcher-1.0.0-SNAPSHOT.jar` (ombré) | 4791329 | 2026-12-05 06:12:38 +01:00 | `26F6B362690DD8CAC6E19AFDD7B95B840182052A8559631CD5EFAF73DC21D01A` |

Les horodatages de certains JARs antérieurs sont conservés par le build incrémental; ils ne sont pas présentés comme recompilés pendant F5O. Passenger et Launcher ont été recompilés/empaquetés pendant le package frais.

## 7. Changements, fichiers et état Git

- **Code, POM, IDL, horaires et règles métier modifiés : aucun.** Aucune correction n’était justifiée par une cause démontrée.
- **Rapport créé :** `artifacts/f5o/F5O_FINAL_REPORT.md`.
- **Sorties de build/test :** les étapes Maven ont recompilé des classes/tests et actualisé des rapports Surefire/JARs sous les répertoires `target` concernés; l’inventaire fichier-par-fichier des sorties générées n’est pas revendiqué.
- **État Git :** impossible à établir : `D:\Projects\CityMove` ne contient pas de métadonnées `.git`, et `git status` répond « not a git repository ». Aucun reset, clean Git, commit ou push n’a été fait.

## 8. Limites, services et recommandations de démonstration

- Services CityMove et ActiveMQ partagés : aucune connexion ou action F5O; leur état runtime courant n’a pas été inventorié.
- Bus : validation isolée F5F antérieure réussie sur des horaires de test; progression réelle des courses planifiées du 5 décembre non relue.
- Passenger : chaîne source et tests ciblés cohérents, mais tiret constaté non expliqué runtime et JAR actif non identifié.
- TCP : cinq tests bloqués par l’autorisation loopback Windows; aucun résultat n’est compté comme succès.
- Launcher : tests contrôlés réussis; contrôle réel de PID/CIM indisponible, protections conservées et état des processus externes inconnu.
- Les services de démonstration déjà ouverts n’ont pas été touchés. Avant de revendiquer une stabilisation complète, refaire la validation dans un bac à sable autorisé où loopback fonctionne et où l’observation CIM/processus est permise; observer les six bus autour de leurs horaires; relever le statut DTO et le texte réel Passenger; identifier le JAR via les preuves de lancement ou un PID inspectable.

**Conclusion : `F5O PARTIELLEMENT VALIDÉ`.** Le build et les tests unitaires ciblés réussissent; les réserves runtime énumérées ci-dessus empêchent une validation complète. Aucune modification de code n’a été effectuée et aucune conclusion de succès n’est attribuée aux contrôles bloqués.
