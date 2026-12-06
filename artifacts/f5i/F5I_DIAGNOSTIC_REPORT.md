# F5I — Diagnostic précis de la colonne « État » et de l’immobilité

**Projet :** `D:\Projects\CityMove`  
**Date du diagnostic :** 4 décembre 2026 (WAT, UTC+01:00)  
**Périmètre :** lecture seule. Aucun code, configuration, horaire, donnée métier ou processus n’a été modifié.

## Verdict

**Cause non démontrable avec les accès disponibles.** Le constat utilisateur est confirmé comme signalement : 101/103/105 affichent `-` et ne progressent pas dans Control Center et Passenger; 102/104/106 progressent avec un état normal. La valeur exacte `-` n’a pas été relue dans les fenêtres pendant cette exécution.

Les sources actuelles inspectées ne rendent pas le même texte d’état dans les deux interfaces : Control Center peut rendre un tiret cadratin si la valeur reçue est nulle ou d’un type inattendu; la colonne Passenger transforme le statut en `Unavailable`, `In service`, `Delayed`, `Breakdown` ou `Out of service`, pas en `-`. Cela rend une différence entre les sources inspectées et le binaire affiché possible, mais les commandes/JAR réellement utilisés par les processus ne sont pas accessibles. Ni l’origine du tiret, ni celle de l’immobilité live, ni leur éventuel lien ne sont prouvés.

## Phase 1 — Composants et chemin exact de la colonne

### Control Center

La flotte du Control Center est le `BusTableModel` interne à `ControlDashboardFrame` (colonnes `Bus`, `Line`, `Status`, `Speed`, `Next station`, `ETA`). `getValueAt(row, 2)` retourne directement `BusDTO.status`. Les deux tables de flotte utilisent `StatusCellRenderer`, configuré avec `this::statusBadge`; le mapper du badge traite l’objet brut comme suit :

| Valeur livrée au mapper `statusBadge(Object)` | Rendu source actuel |
|---|---|
| `BusStatus.EN_SERVICE` | `Active` |
| `BusStatus.EN_RETARD` | `Delayed` |
| `BusStatus.EN_PANNE` | `Broken down` |
| `BusStatus.HORS_LIGNE` | `Offline` |
| `null`, chaîne vide ou objet d’un type autre que `BusStatus` | `—` (tiret cadratin) |
| enum `BusStatus` inconnue | `Offline` (branche par défaut) |

Le type Java/CORBA du champ est une enum, pas une chaîne. Une chaîne vide ne devrait donc pas être livrée dans `BusDTO.status`; elle tomberait dans le cas « type inattendu » seulement si une autre couche remplaçait la valeur avant le renderer.

Les lignes proviennent d’abord de `ControlService.getFleetSnapshot()`. Après connexion, le timer du Control Center réinterroge ce service toutes les 1 200 ms et remplace le modèle avec les nouveaux `BusDTO`. La cellule d’état n’a pas de transformation métier supplémentaire repérée entre `getValueAt` et `statusBadge`.

### Passenger

La colonne indiquée par le constat utilisateur correspond au tableau Swing personnalisé des arrivées de bus, pas à un `JTable` de flotte. `PassengerDashboardFrame.addRealtimeTableHeader()` construit les colonnes `BUS`, `PLANNED`, `SCHED. LEFT`, `ETA`, `EST. ARRIVAL`, `STATUS`, `DELAY`; `arrivalTableRow()` place chaque valeur dans un `JLabel`. La cellule `STATUS` reçoit `PassengerScheduledArrivalDisplay.Row.status` (index 5). Il n’existe pas de `TableCellRenderer` Swing pour cette ligne.

Deux chemins alimentent cette cellule :

1. Pour une course planifiée, `PassengerScheduledArrivalDisplay.create()` utilise `arrival.status` si `arrival.statusAvailable`, sinon le texte `Unavailable`.
2. Pour le complément ETA live, `PassengerScheduledArrivalDisplay.liveEta()` prend le `BusStatus` du bus et le formate avec `PassengerArrivalDisplay.status()`.

Le formatage de statut utilisé par ce tableau donne :

| Entrée du tableau Passenger | Texte source actuel |
|---|---|
| `EN_SERVICE` / `EN_RETARD` / `EN_PANNE` / `HORS_LIGNE` | `In service` / `Delayed` / `Breakdown` / `Out of service` |
| statut `null` ou `statusAvailable=false` | `Unavailable` |
| valeur enum inconnue | `Unavailable` |
| ETA absente/invalide mais statut présent | le texte du statut reste inchangé; les cellules ETA deviennent indépendamment `ETA unavailable` / `Unavailable` |

`PassengerDashboardFrame.passengerStatus(BusStatus)`, utilisé par les cartes bus et la liste des lignes, suit un chemin distinct : `null` -> `Unavailable`, trois états connus -> libellés connus et toute autre enum -> `Out of service`. Il ne rend pas `-` non plus. Ce badge n’est pas la cellule `STATUS` du tableau signalé.

Passenger rafraîchit sa collection `BusDTO` toutes les 2 000 ms avec `PassengerService.getBusesForLine()` par ligne. La collecte remplace `busById`, puis reconstruit les pages. La requête de statut est CORBA; JMS ne fournit pas le statut. Le tableau utilise le statut des `ScheduledArrivalDTO` quand il affiche les courses planifiées et le statut de `BusDTO` pour les lignes live complémentaires.

### Données partagées et différence de mapping

Les deux clients emploient le type IDL généré `BusDTO`, mais ils ne font pas le même appel CORBA :

- Control Center : `ControlService.getFleetSnapshot()` -> `ControlServiceServant`.
- Passenger : `PassengerService.getBusesForLine(lineId)` -> `PassengerServiceServant`.

Les deux servants consultent le même `NetworkRepository` et utilisent le même `CorbaDtoMapper.toDto(Bus)`. Le mapper copie l’état avec `toDto(bus.getStatus())`; un `BusState` nul devient `BusStatus.HORS_LIGNE`. Les enums valides sont explicitement mappées. Ce chemin statique n’explique donc pas trois valeurs nulles uniquement aux deux clients, à moins que les processus exécutés utilisent un autre binaire, une autre réponse, ou une autre transformation non visible ici.

## Phase 2 — Versions réellement exécutées et artefacts

L’inventaire des applications Windows associe les fenêtres Passenger et Control Center à une entrée Java dont l’identifiant est `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe`. Cela indique l’exécutable Java déclaré par l’inventaire UI, mais pas la ligne de commande, le classpath, le chemin JAR, la classe chargée ni son empreinte.

La lecture ordinaire `Get-CimInstance Win32_Process` a été refusée à 22:12 WAT : `L’accès à une ressource CIM n’était pas disponible pour le client.` Aucun contournement/élévation n’a été tenté. Les fenêtres ne peuvent donc pas être reliées à l’un des JAR/classes locaux.

Artefacts JAR trouvés (ce sont des fichiers présents, pas des preuves d’usage par les fenêtres) :

| Artefact | Modifié | Taille | SHA-256 | Portée connue |
|---|---|---:|---|---|
| `citymove-clients/target/citymove-clients-1.0.0-SNAPSHOT.jar` | 4 déc. 19:56 WAT | 223 079 | `C1089FC89175747BB33C1F131BF7AA8B1F8B3442C8CF682454F9D181C118D39D` | JAR de la copie projet; non relié au processus live |
| `citymove-server/target/citymove-server-1.0.0-SNAPSHOT.jar` | 4 déc. 09:45 WAT | 79 043 | `06395B352FABE8DB40CB3D3CF1D7D418622B0A40A133A8F4D4EE6F9AD0B65161` | JAR de la copie projet; non relié au serveur live |
| `artifacts/f5f/isolated/project/citymove-clients/target/citymove-clients-1.0.0-SNAPSHOT.jar` | 4 déc. 21:45 WAT | 223 120 | `FF10806D0615CC8561398E7315AB5D7F371118270A7FCBF3D518AB6E5DBBEC9B` | Packaging de la copie isolée F5F uniquement |
| `artifacts/f5f/isolated/project/citymove-server/target/citymove-server-1.0.0-SNAPSHOT.jar` | 4 déc. 21:40 WAT | 81 738 | `278BF729ED7C025B034BA29ED3A247B43B89A0FDF4F60469D1C348081A6A8220` | Packaging de la copie isolée F5F uniquement |

Les JAR de la copie isolée contiennent des changements F5F spécifiques à l’isolation et ne sont pas les JAR des applications partagées. Les tailles/hachages différents entre JAR projet et JAR isolés prouvent qu’il s’agit de fichiers distincts, pas lequel tourne dans les processus présents. La possibilité d’une version d’exécution plus ancienne ou différente reste ouverte, non démontrée. Les JAR n’ont pas été lancés ni modifiés durant F5I.

## Phase 3 — Valeurs bus réellement accessibles

### Snapshot live F5I

La tentative read-only de la sonde existante `LiveCorbaProbe` vers le Naming Service `localhost:1050`, à 22:13:22 WAT, a échoué avant tout appel de service : `java.net.SocketException: Permission denied: connect`, cause d’un `org.omg.CORBA.COMM_FAILURE`. Aucune valeur live brute CORBA/DTO n’a été obtenue.

La lecture UI a renvoyé ces limitations : Passenger -> `window is minimized`; Control Center -> `Accessibility state unavailable` et capture de la fenêtre WhatsApp au lieu de CityMove. Aucun clic/activation/restauration n’a été effectué. Le texte des cellules observées uniquement par l’utilisateur reste un signalement, pas une lecture indépendante.

| Bus | Statut brut CORBA actuel | `BusDTO.status` reçu | Valeur envoyée au renderer | Texte actuel Control Center | Texte actuel Passenger | Position / `lastUpdated` actuels | Télémétrie / dernier ACK actuels |
|---|---|---|---|---|---|---|---|
| BUS-101 | Non obtenu | Non obtenu | Non obtenu | `-` selon le constat utilisateur | `-` selon le constat utilisateur | Non obtenus | Non obtenus |
| BUS-102 | Non obtenu | Non obtenu | Non obtenu | État normal selon l’utilisateur; libellé exact non disponible | État normal selon l’utilisateur; libellé exact non disponible | Non obtenus | Non obtenus |
| BUS-103 | Non obtenu | Non obtenu | Non obtenu | `-` selon le constat utilisateur | `-` selon le constat utilisateur | Non obtenus | Non obtenus |
| BUS-104 | Non obtenu | Non obtenu | Non obtenu | État normal selon l’utilisateur; libellé exact non disponible | État normal selon l’utilisateur; libellé exact non disponible | Non obtenus | Non obtenus |
| BUS-105 | Non obtenu | Non obtenu | Non obtenu | `-` selon le constat utilisateur | `-` selon le constat utilisateur | Non obtenus | Non obtenus |
| BUS-106 | Non obtenu | Non obtenu | Non obtenu | État normal selon l’utilisateur; libellé exact non disponible | État normal selon l’utilisateur; libellé exact non disponible | Non obtenus | Non obtenus |

### Dernières données archivées, séparées du live

La capture CORBA archivée `artifacts/f5_stabilization_2quater/live-observation.txt` a quatre échantillons autour de 12:16:26–12:17:21 WAT. Au dernier échantillon : BUS-101 `EN_SERVICE` à (120,520), cible ST-2, `lastUpdated` 12:17:21.657; BUS-102 `EN_SERVICE` à (566.73,244.86), ST-3, 12:17:21.659; BUS-103 `EN_SERVICE` à (150,180), ST-10, 12:17:21.657; BUS-104 `EN_SERVICE` à (652.75,508.54), ST-7, 12:17:21.657; BUS-105 `EN_SERVICE` à (220,620), ST-2, 12:17:21.657; BUS-106 `EN_SERVICE` à (806.19,354.47), ST-12, 12:17:21.659. Les trois premiers impairs (101/103/105) étaient fixes dans ces quatre échantillons; les pairs avaient des coordonnées changeantes. Ces statuts/cibles/timestamps sont historiques, pas F5I live.

La capture ne consigne ni vitesse échantillonnée ni ACK TCP par bus. Le journal serveur disponible de 19:01:42 signale une absence de télémétrie récente pour les six bus; il ne contient pas de comparaison ACK/rejet par bus. Le journal Simulator correspondant est vide. Ce sont les dernières preuves locales consultées, pas une mesure de l’état actuel.

## Phase 4 — Immobilité et cause commune

Les archives d’horaires associent les impairs à des départs du 5 décembre à 06:00 et les pairs à 06:15. L’instantané pré-redémarrage positionne les impairs à leurs origines; les profils historiques de Simulator donnent aux pairs un index de départ différent, compatible avec du repositionnement avant la course. Les quatre échantillons de 12:16–12:17 montrent les impairs fixes avec timestamps qui progressent, ce qui est compatible avec des heartbeats pendant une attente, tandis que les pairs se déplacent. Cette explication ne peut pas être attribuée à la session live F5I sans affectation/phase actuelle et réponse TCP.

Aucune preuve ne fournit actuellement les états internes du Simulator, ses courses courantes, les derniers paquets par bus, les ACK/rejets serveur ou les positions successives récentes. On ne peut donc distinguer pour l’immobilité actuelle une attente de départ, un moteur Simulator qui n’avance pas, un refus TCP ou une autre cause. Un texte d’état mal rendu ne prouverait pas à lui seul l’absence de progression. Le cas d’affichage et le cas de mouvement restent deux problèmes distincts à instrumenter; leur cause commune n’est pas démontrée.

## Recommandations minimales (aucune correction appliquée)

1. Quand les accès normaux sont disponibles, lire au même instant les six `BusDTO` via `ControlService.getFleetSnapshot()` et `PassengerService.getBusesForLine()` et enregistrer pour chaque ID `status.value()`, `x`, `y`, `speedKmh`, `targetStationId` et `lastUpdated`.
2. Dans les deux clients existants, relever la classe/valeur juste avant le rendu : Control `getValueAt(row,2)` puis entrée de `statusBadge`; Passenger `ScheduledArrivalDTO.status/statusAvailable` ou `BusDTO.status`, puis `Row.status` et cellule 5 de `arrivalTableRow`. Comparer au texte effectivement visible. Cela localisera la première divergence sans changer les données.
3. Si les deux réponses serveur ont une enum valide mais les cellules affichent un tiret, identifier d’abord le binaire réellement chargé; corriger uniquement le formatter réellement exécuté si nécessaire. Si les réponses CORBA divergent déjà, comparer les deux RPC/repository et le mapper serveur avant de changer le mapping.
4. Pour le mouvement, inspecter la course/phase de chaque bus, puis les journaux d’émission Simulator et les ACK/rejets TCP correspondants. Corriger seulement la première couche où les six traces divergent; conserver les horaires normaux.

## Sécurité et périmètre effectué

- Consultations de sources, rapports/logs et métadonnées de JAR seulement; JAR ni exécutés ni modifiés.
- Sonde CORBA existante exécutée en lecture seule, refusée par le système; aucune élévation ni route alternative utilisée.
- Requête CIM normale refusée; aucune tentative de contournement.
- Inventaire et captures UI uniquement; aucune fenêtre restaurée/activée et aucun bouton utilisé.
- Aucun service/processus arrêté, démarré, tué ou redémarré; aucun message JMS/TCP de test; aucun changement de source, configuration, horaire ou donnée; aucun `mvn clean`.
- Le seul fichier créé est ce rapport : `artifacts/f5i/F5I_DIAGNOSTIC_REPORT.md`.

## Conclusion catégorielle

**Cause non démontrable avec les accès disponibles.** Le code explique quels textes les sources actuelles devraient rendre, mais les `BusStatus` bruts, les DTO clients, la valeur au renderer, les textes visuels indépendants et les versions chargées par les processus n’ont pas pu être lus. La cause de l’immobilité live n’est pas davantage déterminée. Aucune correction ne doit être appliquée sur la base des seules archives ou du seul signalement visuel.
