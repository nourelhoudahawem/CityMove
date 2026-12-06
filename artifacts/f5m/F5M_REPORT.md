# F5M — Diagnostic Maven et chaîne d’affichage Passenger

**Projet :** `D:\Projects\CityMove`  
**Date/heure du rapport :** 2026-12-04 22:54:26 +01:00 (Africa/Lagos, UTC+01:00)

## Verdicts

- **MAVEN ACCESSIBLE — VALIDATIONS ÉCHOUÉES** : Maven 3.9.16 s’exécute sous JDK 8 et le packaging des sept unités réussit; des tests d’intégration ciblés échouent.
- **CAUSE PASSENGER NON DÉMONTRABLE** : le source et le JAR fraîchement empaqueté n’expliquent pas le tiret observé dans la fenêtre actuelle; la valeur effectivement reçue et rendue par cette instance n’a pas été capturée.

Aucune correction applicative n’a été appliquée.

## A. Diagnostic d’accès Maven

### Environnement observé

- `JAVA_HOME` du processus au début de la vérification : `C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot\`.
- `MAVEN_HOME` : `D:\Apache\Maven\apache-maven-3.9.16`.
- `M2_HOME` : vide/non défini.
- `PATH` contient le `bin` Maven deux fois et le `bin` Java 8 après le JDK 17.
- `MAVEN_OPTS` : `-Dmaven.repo.local=D:\MavenCache\repository -Djava.io.tmpdir=D:\Temp`.
- `where.exe mvn` a retourné `D:\Apache\Maven\apache-maven-3.9.16\bin\mvn` et `...\mvn.cmd`.
- `Get-Command mvn -All` a résolu les deux fichiers, avec `mvn.cmd` prioritaire.
- Le répertoire Maven et `bin\mvn.cmd`/`bin\mvn` existent. Les ACL consultées autorisent le compte courant comme membre des utilisateurs authentifiés à lire/exécuter; aucun changement de permission n’a été tenté.
- Aucun `mvnw.cmd`, script wrapper ou répertoire `.mvn` du projet n’a été trouvé. Aucun `mavenrc_pre/post` utilisateur n’a été trouvé.

### Java et Maven réellement vérifiés

Commande Java :

```powershell
& 'C:\Program Files\Java\jdk1.8.0_202\bin\java.exe' -version
```

Résultat : Java `1.8.0_202`, HotSpot 64-bit build `25.202-b08`.

Commande Maven avec l’environnement courant : `mvn -version`. Elle a indiqué Maven `3.9.16`, Java `17.0.21.1`, et s’est terminée avec code 0.

Puis, pour imposer Java 8 uniquement dans l’environnement de la commande (sans changer les variables système), `JAVA_HOME` et le début du `PATH` du processus PowerShell ont été dirigés vers `C:\Program Files\Java\jdk1.8.0_202`; la commande explicite `D:\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd -version` a indiqué Maven `3.9.16`, Java `1.8.0_202`, runtime `...\jdk1.8.0_202\jre`, code retour 0.

### Origine du « Accès refusé » de F5L

Le texte exact **« Accès refusé. »** apparaît encore en préambule à la sortie de l’invocation explicite de `mvn.cmd`, y compris lorsque Maven poursuit, affiche sa version ou exécute le réacteur avec succès. Dans ces exécutions, le code retour appartient à Maven (0 pour version/packaging, 1 pour les commandes de tests qui rencontrent des échecs), et le message n’empêche pas le démarrage de Maven.

La commande/path interne responsable de ce préambule n’est pas indiquée par Windows dans la sortie. Les scripts Mavenrc, `.mvn` et les lanceurs sont présents/absents comme indiqué ci-dessus; aucune cause précise supplémentaire n’a pu être attribuée. Le refus F5L n’est donc **pas reproductible comme un échec d’accès à Maven lui-même** : l’installation est actuellement accessible. Aucune tentative de contournement, d’élévation ou de changement de permission n’a été faite.

## B. Tests et packaging Java 8

### Commandes lancées

1. Un premier essai ciblé a utilisé un argument `-D` non protégé par guillemets; PowerShell l’a transmis comme phase Maven `.failIfNoSpecifiedTests=false`. Maven s’est arrêté au parent avec `Unknown lifecycle phase`, avant les tests. Cette erreur de ligne de commande a été corrigée pour le second essai.
2. Tests ciblés (environnement de commande Java 8) :

```powershell
mvn.cmd -B -pl citymove-simulator,citymove-clients,citymove-server,citymove-launcher -am `
  '-Dtest=SimulatedBusGpsTest,SixBusSimulatorTcpIntegrationTest,PassengerArrivalDisplayTest,PassengerScheduledArrivalDisplayTest,PassengerScheduledArrivalsTest,PassengerEtaTest,ProcessSupervisorTest' `
  '-Dsurefire.failIfNoSpecifiedTests=false' test
```

3. Tests Launcher, exécutés séparément après l’arrêt du premier réacteur en échec :

```powershell
mvn.cmd -B -pl citymove-launcher -am '-Dtest=ProcessSupervisorTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

4. Packaging sans clean :

```powershell
mvn.cmd -B -DskipTests package
```

L’appel de packaging a réussi avec code 0. Aucun `mvn clean` n’a été lancé.

### Résultats des tests ciblés

| Module/classe | Résultat réellement observé |
| --- | --- |
| Serveur — `PassengerEtaTest` | 8 réussis, 0 échec/erreur/ignoré |
| Serveur — `PassengerScheduledArrivalsTest` | 7 réussis, 0 échec/erreur/ignoré |
| Clients — `PassengerArrivalDisplayTest` | 4 réussis, 0 échec/erreur/ignoré |
| Clients — `PassengerScheduledArrivalDisplayTest` | 5 réussis, 0 échec/erreur/ignoré |
| Simulator — `SimulatedBusGpsTest` | 12 réussis, 0 échec/erreur/ignoré |
| Simulator — `SixBusSimulatorTcpIntegrationTest` | 5 échecs, tous par expiration d’attente; 0 erreur/ignoré. Les scénarios concernés incluent attente planifiée, reconnexion TCP, commandes de statut/télémétrie, mode accéléré isolé et mouvement des six bus. |
| Launcher — `ProcessSupervisorTest` | 13 exécutés : 10 réussis, 3 échecs, 0 erreur/ignoré. Deux résultats attendus `EXITED_NATURALLY`/`TERMINATED_BY_DESTROY` sont `REFUSED_UNVERIFIED`; la détection d’un port local ouvert attendait `true`, a reçu `false`. |

**Total des classes sélectionnées : 54 tests, 46 réussis, 8 échecs, 0 erreur et 0 ignoré.** Aucun test JMS contre le broker partagé n’a été sélectionné.

Lors du premier réacteur ciblé, le compilateur a également écrit des diagnostics `[ERROR] ... unmappable character for encoding UTF-8` sur plusieurs sources Java générées par IDL. Malgré ces lignes, le réacteur a marqué Common `SUCCESS` et a poursuivi les modules. Le packaging final n’a pas recompilé Common (`Nothing to compile`), puis s’est terminé `BUILD SUCCESS`. Cette incohérence de diagnostics est consignée comme réserve; elle n’a pas été corrigée et ne doit pas être confondue avec un test Surefire échoué. Les tests TCP ouvrent un serveur sur port local éphémère; aucun endpoint CityMove partagé n’a été ciblé. Les expirations et refus suggèrent une restriction de sockets/processus de l’environnement d’exécution, mais le test n’expose pas l’exception système sous-jacente : cette attribution reste une hypothèse, pas un fait prouvé.

Les tests Launcher comprennent des `ChildMain` de fixture pour tester la supervision. Les assertions de fin de vie échouent en `REFUSED_UNVERIFIED`; l’inventaire CIM read-only après ces tests a lui-même été refusé (`CimException: L’accès à une ressource CIM n’était pas disponible pour le client`). La présence ou l’absence éventuelle de fixtures restantes n’a donc pas pu être confirmée. Aucun processus n’a été arrêté manuellement.

### Packaging et JAR

`mvn -B -DskipTests package` a réussi pour les sept projets du réacteur : parent POM, Common, Server, Shared Swing UI, Clients, Simulator et Launcher. Tests ignorés dans cette étape; les compilations des sources principales et de test ont été effectuées par le cycle Maven. L’IDL était déjà à jour. Le Launcher a été empaqueté en JAR ombré; Maven a signalé des ressources/manifests/classes `module-info` en chevauchement, sans faire échouer le packaging.

JARs observés après packaging :

| Artefact | Taille | Date/heure locale |
| --- | ---: | --- |
| `citymove-common-1.0.0-SNAPSHOT.jar` | 130 675 octets | 04-12-2026 22:48:49 +01:00 |
| `citymove-server-1.0.0-SNAPSHOT.jar` | 81 738 octets | 04-12-2026 22:48:51 +01:00 |
| `citymove-ui-1.0.0-SNAPSHOT.jar` | 68 434 octets | 03-12-2026 19:35:46 +01:00 (artefact existant; pas régénéré durant ce package) |
| `citymove-clients-1.0.0-SNAPSHOT.jar` | 223 120 octets | 04-12-2026 22:48:53 +01:00 |
| `citymove-simulator-1.0.0-SNAPSHOT.jar` | 82 776 octets | 04-12-2026 22:48:56 +01:00 |
| `citymove-launcher-1.0.0-SNAPSHOT.jar` (ombré) | 4 791 329 octets | 04-12-2026 22:49:02 +01:00 |

Empreintes SHA-256 vérifiées après packaging :

- Clients : `CA1792ECFC1662A07D888F1EB17B780AAE8DFD73D1032220ADCB7504CE839030`.
- Server : `8A24CD3D06A5B21D61CBEA5B1915ED886FA902831C06B9AD7E42F95D61F48981`.
- Simulator : `5D32568AF4E3A04446104629832A440B81836B8E3E8D5D9D0270033E8F17074D`.
- Launcher ombré : `DF4952631BE0A3C6E9778E745F39CDC8CC2596B32F97AD34D2453A15FE222F61`.

Les JARs générés sous `target` et les rapports Surefire ont été créés/mis à jour par les validations. Aucun code, configuration, POM, IDL, planning ou donnée métier n’a été modifié.

## C. Diagnostic Passenger approfondi

### Chaîne de données

```text
BusState dans le dépôt serveur
  → CorbaDtoMapper.toDto(Bus)
  → BusDTO.status de l’IDL (enum BusStatus)
  → PassengerServiceServant.getBusesForLine(lineId)
  → CORBA PassengerService.getBusesForLine()
  → PassengerDashboardFrame.refreshBuses() / busById
  → availableBuses() appelle passengerStatus(bus.status)
  → StatusBadge reçoit et peint le libellé transmis
```

Le chemin des arrivées planifiées est distinct :

```text
Bus/Trip du dépôt
  → PassengerServiceServant.getScheduledArrivals(stationId)
  → CorbaDtoMapper.toDto(trip, stop, bus, ...)
  → ScheduledArrivalDTO.statusAvailable + ScheduledArrivalDTO.status (BusStatus)
  → PassengerDashboardFrame remplit la ligne de tableau
  → PassengerScheduledArrivalDisplay.create()
  → PassengerArrivalDisplay.status(status)
  → arrivalTableRow() place la chaîne dans la cellule STATUS
  → JLabel affiche cette chaîne sans renderer de substitution
```

Pour une course planifiée dont le bus est absent, le mapper met `statusAvailable=false` et la valeur enum de repli `HORS_LIGNE`; le formatteur Passenger montre alors `Unavailable` parce que `statusAvailable` est faux. Pour un `BusDTO` dont le statut est nul, le mapper serveur actuel retourne `HORS_LIGNE`; la vue Passenger mappe un status nul reçu en `Unavailable`. Les enums connus deviennent `In service`, `Delayed`, `Breakdown` ou `Out of service`. Une valeur enum inconnue tombe dans la branche de repli, pas dans `-`.

L’IDL contient quatre valeurs `BusStatus` (EN_SERVICE, EN_RETARD, EN_PANNE, HORS_LIGNE). `BusDTO.status` et `ScheduledArrivalDTO.status` sont des enums; `ScheduledArrivalDTO` ajoute le booléen `statusAvailable`. L’état n’est pas une chaîne libre où un `-` pourrait provenir directement du serveur via la conversion d’un champ texte.

### Colonnes concernées et tirets

- La liste « Available buses » montre un `StatusBadge` issu de `BusDTO.status`; la chaîne de badge ne peut être ni vide ni nulle et le composant peint exactement son texte.
- Le tableau des arrivées planifiées a une colonne intitulée `STATUS`; elle reçoit `Row.status`, et le composant crée un `JLabel` avec la valeur reçue.
- `PassengerScheduledArrivalDisplay` renvoie `Unavailable` pour un statut absent/non disponible. `PassengerArrivalDisplay.status()` renvoie `Unavailable` pour null et enum inconnu.
- Les `—` littéraux repérés dans Passenger sont des espaces réservés pour ETA, temps planifié, station, ligne, identifiant ou données manquantes. Les `-N min` de retard peuvent contenir un signe négatif, mais ce n’est pas la cellule État/Status.
- Aucun chemin d’état source examiné ne produit le caractère ASCII `-` comme texte de statut.

### Comparaison source / JAR

Après le packaging, `citymove-clients-1.0.0-SNAPSHOT.jar` contient `PassengerDashboardFrame.class`, `PassengerArrivalDisplay.class` et `PassengerScheduledArrivalDisplay.class`. `javap -c -p` sur le JAR actuel confirme que le formatteur contient les chaînes `Unavailable`, `In service`, `Delayed`, `Breakdown` et `Out of service`, et non un tiret comme valeur d’état. Les tailles, dates et empreintes des JAR courants figurent plus haut.

Cela compare le source au JAR fraîchement construit pendant F5M. Cela **ne prouve pas** que la fenêtre Passenger ouverte utilise ce JAR; aucun PID/classpath/JAR actif n’a été associé à la fenêtre. La sonde CIM read-only a été refusée, et aucun contrôle de fenêtre/capture n’a été fait.

### Localisation du premier `-`

La première étape où le statut devient littéralement `-` n’est **pas localisable** avec les preuves disponibles. Dans la chaîne source/JAR inspectée, cette transformation n’existe pas. Les hypothèses restantes (version d’application différente, autre colonne/chemin UI, donnée visible non équivalente au champ source) ne sont pas démontrées. Ne pas substituer arbitrairement `EN_SERVICE` ou remplacer les tirets d’ETA.

## D. Décision et prochaine correction recommandée

### Simulator

Le source explique l’asymétrie pré-départ par les indices de départ différents : bus impairs déjà à l’origine donc en attente; pairs hors origine donc en repositionnement. Les traces F5K correspondent à cette logique. En revanche, les tests TCP intégrés F5M n’ont pas confirmé le transport dans cet environnement; aucune correction de déplacement ne doit être appliquée sur la seule base de cette explication historique. La correction minimale recommandée est **aucune pour l’instant**; d’abord confirmer le comportement pré-départ attendu et obtenir une exécution des tests isolés où loopback est autorisé.

### Passenger

Aucune correction source minimale n’est justifiée. Prochaine étape probante : lorsque l’accès normal le permettra, identifier le JAR déjà chargé par la fenêtre existante et relever simultanément le champ `BusDTO.status`/`ScheduledArrivalDTO.status`, `statusAvailable`, la chaîne renvoyée par `PassengerArrivalDisplay.status()`/`PassengerScheduledArrivalDisplay.Row.status` et le texte de la cellule. Une correction limitée au chemin effectivement fautif pourra alors être testée; aucune modification de design n’est proposée.

## Changements et sécurité

- **Sources/configuration/IDL/planning/données métier modifiés :** aucun.
- **Tests ajoutés :** aucun.
- **Artefacts de build mis à jour :** sorties `target` (classes/JAR/rapports Surefire) lors des tests et du package.
- **Services partagés, ActiveMQ, ORBD, serveur CityMove, fenêtres :** aucun démarrage, arrêt, redémarrage ou changement effectué.
- **Broker JMS partagé, TCP partagé :** aucun message ou télémétrie de test envoyé.
- **Mode accéléré partagé, `mvn clean`, commit, push, Start All :** non utilisés.
- **Limitation de processus :** le test Launcher a utilisé ses fixtures `ChildMain`; leur statut après nettoyage n’a pu être vérifié car CIM a refusé la requête. Aucun arrêt manuel ou contournement n’a été tenté.

**Conclusion :** Maven est accessible et le packaging Java 8 des sept unités réussit. Les validations automatisées ciblées échouent sur les cinq tests TCP et trois assertions Launcher liées aux sockets/identités; Passenger et les tests unitaires de logique ciblés réussissent. La cause runtime du tiret reste non démontrable; aucune correction applicative n’est justifiée à ce stade.

