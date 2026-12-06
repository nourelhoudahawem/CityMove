# F5H — Localisation du statut « - » dans Control Center et Passenger

**Projet :** `D:\Projects\CityMove`  
**Date :** 4 décembre 2026  
**Périmètre :** inspection en lecture seule du code, des preuves archivées et des possibilités d’accès live. Aucun fichier source/configuration/POM/IDL/donnée métier n’a été modifié.

## Conclusion

**Cause non démontrable avec les accès disponibles.** Le signalement utilisateur est que BUS-101/103/105 affichent `-` dans Control Center et Passenger, tandis que BUS-102/104/106 affichent leur état. Les valeurs live du serveur, les `BusDTO` effectivement reçus et les composants visibles des deux fenêtres n’ont pas pu être obtenus. Les captures CORBA disponibles sont anciennes et ne contiennent aucune télémétrie/ACK TCP par bus.

L’inspection statique ne révèle pas un même rendu du tiret dans les deux clients :

- Control Center rend explicitement un `BusDTO.status` nul (ou valeur d’un autre type) en `—`; une enum connue a un badge texte et une enum non reconnue retombe sur `Offline`.
- Les composants Passenger examinés ne rendent pas `—` comme statut bus : `null` devient `Unavailable`; les états connus ont un libellé, et une enum non reconnue retombe sur `Out of service` (ou `Unavailable` dans le formateur d’arrivée). Le caractère `-` rapporté dans Passenger n’est donc pas reproduit par ces chemins de rendu standards dans les sources inspectées. Il peut s’agir d’un autre champ/composant ou d’une différence entre l’écran observé et les chemins actuellement inspectés; l’interface n’a pas été lue.

Cela constitue une piste vérifiable, pas la preuve d’une anomalie dans Control Center, Passenger ou le serveur. Le tiret ne doit pas être confondu avec l’absence d’ETA, qui est une donnée séparée dans Passenger.

## Chemin du statut dans le code

### Serveur et CORBA

Le type transmis est le `com.citymove.corba.BusDTO` généré depuis l’IDL; son champ `status` est l’enum `com.citymove.corba.BusStatus`.

- `ControlServiceServant.getFleetSnapshot()` lit `repository.findAllBuses()` et convertit chaque bus avec `CorbaDtoMapper.toDto(...)`.
- `PassengerServiceServant.getBusesForLine(lineId)` lit `repository.findBusesByLine(lineId)` et utilise le même `CorbaDtoMapper.toDto(...)`.
- `CorbaDtoMapper.toDto(Bus)` copie le statut par `toDto(bus.getStatus())`. Un état métier nul est converti en `BusStatus.HORS_LIGNE`; `EN_SERVICE`, `EN_RETARD`, `EN_PANNE` et `HORS_LIGNE` sont explicitement mappés.
- Les deux interfaces partagent donc le type DTO et le mapper serveur. Elles utilisent deux opérations/servants de lecture différents, sur le même repository.

Le code courant ne fournit pas la valeur live reçue pour chaque bus. Une divergence présente dans le processus partagé (code/JAR plus ancien, réponse CORBA différente ou donnée de repository) n’est pas exclue par cette lecture de sources.

### Control Center

La flotte utilise `BusDTO[]` depuis `ControlService.getFleetSnapshot()`. Le modèle conserve les objets DTO; le renderer de la colonne d’état reçoit `bus.status` (via la table de flotte et `StatusCellRenderer`). `statusBadge(Object)` traite les cas ainsi :

| Valeur du DTO | Rendu Control Center |
|---|---|
| `BusStatus.EN_SERVICE` | `Active` |
| `BusStatus.EN_RETARD` | `Delayed` |
| `BusStatus.EN_PANNE` | `Broken down` |
| `BusStatus.HORS_LIGNE` | `Offline` |
| `null` ou valeur qui n’est pas un `BusStatus` | `—` |
| autre valeur enum | `Offline` |

La connexion initiale charge la flotte; ensuite un `javax.swing.Timer` interroge `getFleetSnapshot()` toutes les 1 200 ms et remplace les lignes du modèle. Si un snapshot CORBA échoue, le client passe par son chemin d’erreur/connexion; ce mécanisme n’explique pas à lui seul un tiret isolé à trois bus.

### Passenger

Passenger charge et rafraîchit les bus sous forme de `BusDTO` avec `PassengerService.getBusesForLine()` pour chaque ligne, puis remplace `busById`. Le rafraîchissement des bus est périodique (2 000 ms). Les ETA et arrivées planifiées sont chargées séparément par station; l’état du bus ne provient pas du message JMS.

| Valeur du DTO/statut d’arrivée | Rendu Passenger inspecté |
|---|---|
| `BusStatus.EN_SERVICE` | `In service` |
| `BusStatus.EN_RETARD` | `Delayed` |
| `BusStatus.EN_PANNE` | `Breakdown` |
| `BusStatus.HORS_LIGNE` | `Out of service` |
| `null` | `Unavailable` |
| enum non reconnue | `Out of service` dans le badge bus; `Unavailable` dans le formateur d’arrivée |
| statut connu mais ETA absente/non valide | l’état garde son libellé; ETA indiquée indisponible (`—`/`ETA —` selon le composant) |

Dans `PassengerScheduledArrivalDisplay`, `statusAvailable=false` donne l’état textuel `Unavailable`; `etaAvailable=false` conduit séparément à `ETA unavailable`. Il ne remplace pas l’état bus par `—`.

## Actualisation et données communes

- **Donnée serveur :** un même `Bus` du repository est sérialisé par le même mapper serveur dans les chemins Control et Passenger.
- **DTO client :** même classe IDL `BusDTO`; chaque client garde son propre snapshot local. Control interroge `ControlService.getFleetSnapshot()`; Passenger interroge `PassengerService.getBusesForLine()` par ligne.
- **Transformation/rendu :** pas de transformation du statut dans les modèles de données identifiée; les libellés sont appliqués par les renderers/badges respectifs. Control traite null différemment de Passenger. Passenger a en outre un affichage des arrivées planifiées et ETA distinct du badge d’état des bus.
- **Abonnement :** les messages JMS servent aux alertes publiques/incidents et ne sont pas la source de la valeur `BusDTO.status`. Les chemins d’état bus sont des lectures CORBA périodiques.
- **Déplacement :** le renderer ne commande pas le déplacement. La progression est produite par `BusFleetSimulator` et le protocole TCP; le serveur commit les positions reçues. La cause d’une immobilité nécessite de comparer plan/phase Simulator, les paquets reçus et leurs ACK, indépendamment du texte d’état rendu.

## Preuves live et refus d’accès

La sonde `LiveCorbaProbe` existante a été tentée durant le diagnostic F5G précédent à 22:01 WAT. La connexion au Naming Service `localhost:1050` a échoué avant toute lecture avec `java.net.SocketException: Permission denied: connect` et `org.omg.CORBA.COMM_FAILURE`. Aucun `listAllBuses()` ni statut/DTO live n’a été retourné. Je n’ai pas élevé les permissions ni essayé une voie de contournement.

Les requêtes `Get-CimInstance Win32_Process` et `Get-NetTCPConnection` avaient été refusées pour indisponibilité de la ressource CIM. Elles ne fournissent donc ni identité de serveur/clients ni ports/connexions actuels.

L’inventaire UI recensait les fenêtres Java CityMove. L’arbre accessible pour Passenger et Control Center n’exposait que les éléments de barre de titre. Les captures des deux fenêtres ont montré la surface Codex, pas leur contenu. « CityMove | Scheduled Trips » était minimisée. Aucun contrôle n’a été cliqué et aucune fenêtre n’a été restaurée/activée. Les textes réellement affichés ne peuvent donc pas être vérifiés visuellement dans cette exécution.

## Tableau obligatoire — état par bus

Les colonnes « Live F5H » indiquent les preuves disponibles à cette exécution. Les valeurs de rendu « - » du groupe impair sont le signalement utilisateur, pas une capture indépendante. Pour les bus pairs, l’utilisateur signale un état normal, sans fournir le libellé exact.

| Bus | Statut brut CORBA live | Statut dans DTO live | Texte Control Center live | Texte Passenger live | Dernière mise à jour live | Dernière télémétrie / ACK live | Preuve serveur archivée (non live) |
|---|---|---|---|---|---|---|---|
| BUS-101 | Non obtenu | Non obtenu | `-` selon le signalement | `-` selon le signalement | Non obtenue | Non obtenus | 12:17:21.657; EN_SERVICE; (120.0, 520.0); immobile dans 4 échantillons; pas d’ACK par bus |
| BUS-102 | Non obtenu | Non obtenu | État normal selon le signalement; libellé exact non fourni | État normal selon le signalement; libellé exact non fourni | Non obtenue | Non obtenus | 12:17:21.659; EN_SERVICE; (566.73, 244.86); coordonnées changeantes; pas d’ACK par bus |
| BUS-103 | Non obtenu | Non obtenu | `-` selon le signalement | `-` selon le signalement | Non obtenue | Non obtenus | 12:17:21.657; EN_SERVICE; (150.0, 180.0); immobile dans 4 échantillons; pas d’ACK par bus |
| BUS-104 | Non obtenu | Non obtenu | État normal selon le signalement; libellé exact non fourni | État normal selon le signalement; libellé exact non fourni | Non obtenue | Non obtenus | 12:17:21.657; EN_SERVICE; (652.75, 508.54); coordonnées changeantes; pas d’ACK par bus |
| BUS-105 | Non obtenu | Non obtenu | `-` selon le signalement | `-` selon le signalement | Non obtenue | Non obtenus | 12:17:21.657; EN_SERVICE; (220.0, 620.0); immobile dans 4 échantillons; pas d’ACK par bus |
| BUS-106 | Non obtenu | Non obtenu | État normal selon le signalement; libellé exact non fourni | État normal selon le signalement; libellé exact non fourni | Non obtenue | Non obtenus | 12:17:21.659; EN_SERVICE; (806.19, 354.47); coordonnées changeantes; pas d’ACK par bus |

À l’échantillon archivé, les courses affectées étaient `DEMO-L1-101`, `DEMO-L2-103`, `DEMO-L3-105` (départs le 5 décembre à 06:00), et les courses 102/104/106 (départs à 06:15). Les logs disponibles ne consignent pas de dernière télémétrie ni d’ACK par bus. Ils signalent une absence de télémétrie pour **les six** bus au lancement de 19:01:42; le log Simulator correspondant est vide. Ces fichiers ne répondent pas à l’état actuel signalé.

## Cause et correction minimale proposée (non appliquée)

Aucune des quatre causes catégoriques ne peut être retenue sur la seule base du code statique : serveur, mapping DTO, rendu commun aux deux interfaces ou rendus distincts. Les sources montrent une différence de comportement des renderers pour null, mais aucune valeur live ne prouve que les trois DTO ont `status == null` ou une enum inconnue. En outre, le rendu Passenger de statut bus inspecté ne produit pas littéralement un tiret.

**Conclusion requise : cause non démontrable avec les accès disponibles.**

Correction minimale proposée, à appliquer uniquement après localisation : prendre au même instant le statut enum brut des six réponses CORBA, journaliser la classe/valeur immédiatement avant le modèle client, puis vérifier le composant exact à l’écran. Si le statut est déjà nul/incohérent à la réponse CORBA, corriger le mapping/donnée côté serveur; si les deux clients reçoivent un statut reconnu mais un seul rend `-`, corriger son renderer; si Control reçoit null mais Passenger reçoit un statut reconnu, comparer les deux RPC et objets de service avant toute modification. Aucune correction n’est appliquée dans cette mission.

## Fichiers consultés et sécurité

Fichiers principaux inspectés :

- `citymove-server/src/main/java/com/citymove/server/corba/ControlServiceServant.java`
- `citymove-server/src/main/java/com/citymove/server/corba/PassengerServiceServant.java`
- `citymove-server/src/main/java/com/citymove/server/corba/CorbaDtoMapper.java`
- `citymove-clients/src/main/java/com/citymove/clients/control/ControlDashboardFrame.java`
- `citymove-clients/src/main/java/com/citymove/clients/passenger/PassengerDashboardFrame.java`
- `citymove-clients/src/main/java/com/citymove/clients/passenger/PassengerArrivalDisplay.java`
- `citymove-clients/src/main/java/com/citymove/clients/passenger/PassengerScheduledArrivalDisplay.java`
- `artifacts/f5_stabilization_2quater/live-observation.txt`
- `artifacts/f5_stabilization_2quater/LiveCorbaProbe.java`
- `artifacts/f5d_f5e/logs/server-1796407271617.log` et `simulator-1796407281418.log`

Aucun code/configuration/donnée métier n’a changé. Aucun service redémarré/arrêté, aucune télémétrie ni publication JMS, aucun clic Simulator, aucun `mvn clean`. Le seul fichier créé est ce rapport.
