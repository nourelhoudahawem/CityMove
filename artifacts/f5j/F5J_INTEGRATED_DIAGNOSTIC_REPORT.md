# F5J — Diagnostic intégré final des six bus dans l’environnement partagé CityMove

**Projet :** `D:\Projects\CityMove`  
**Date :** 4 décembre 2026  
**Périmètre :** lecture seule; seules les fenêtres et archives déjà existantes ont été examinées. Aucun changement de code/configuration/données ou d’état de service.

## 1. Résumé exécutif

L’inventaire UI voit les trois fenêtres CityMove demandées (Simulator, Control Center, Passenger), mais aucune valeur de leur contenu n’a été obtenue : Simulator et Passenger renvoient `window is minimized`; Control Center ne fournit pas d’état accessible et la capture associée ne représente pas CityMove. Les fenêtres n’ont pas été restaurées, activées, déplacées ou fermées.

Les preuves applicatives live du serveur ne sont pas disponibles. La dernière sonde CORBA enregistrée, lors de F5I à 22:13:22 WAT, a échoué à se connecter à `localhost:1050` avec `java.net.SocketException: Permission denied: connect`. La dernière requête CIM enregistrée, à 22:12 WAT, a été refusée car la ressource CIM n’était pas disponible pour le client. Il n’y a donc pas de statut brut courant, de `BusDTO` reçu, de dernière télémétrie ni d’ACK courant pour les six bus.

Les observations utilisateur de BUS-101/103/105 immobiles avec `-`, et BUS-102/104/106 en mouvement avec état normal, sont consignées comme signalement confirmé par l’utilisateur, pas comme nouvelle mesure indépendante.

**Verdict : CAUSE NON DÉMONTRABLE AVEC LES ACCÈS DISPONIBLES.** Les archives prouvent un contraste similaire à 12:16–12:17, avec départs planifiés ultérieurs pour les six bus. Elles ne prouvent ni la cause du phénomène live courant, ni l’origine du tiret dans les versions effectivement ouvertes, ni si les deux phénomènes ont une cause commune.

## 2. Fenêtres et processus observables

L’inventaire UI du 4 décembre retourne les fenêtres suivantes sous l’application identifiée `process:C:\Program Files\Java\jdk1.8.0_202\bin\java.exe` :

- `CityMove | Bus Simulator` — fenêtre existante, état minimisé; contenu refusé par « window is minimized ».
- `CityMove | Control Center` — fenêtre existante; état d’accessibilité indisponible; la capture renvoyée montre une autre application (WhatsApp), pas Control Center.
- `CityMove | Passenger` — fenêtre existante, état minimisé; contenu refusé par « window is minimized ».

Cela permet d’identifier les titres de fenêtres et l’exécutable Java indiqué par l’inventaire, mais pas les PID, la ligne de commande, le classpath, le JAR chargé ou l’état interne. Aucun PID historique n’est repris comme PID courant. Aucun état TCP, compteur, phase Simulator, vitesse ou contenu de ligne n’a été lisible.

## 3. Tableau des six bus — valeurs live demandées

`NON OBTENU` signifie qu’aucune valeur live de cette couche n’a été lue pendant F5J. La colonne d’état affiché reprend le signalement de l’utilisateur; son texte n’a pas été recapturé indépendamment.

| Bus | Statut CORBA brut | DTO Control | DTO Passenger | État affiché | Dernière télémétrie | Dernier ACK | Position évolutive |
|---|---|---|---|---|---|---|---|
| BUS-101 | NON OBTENU | NON OBTENU | NON OBTENU | `-` / `-` selon le signalement utilisateur | NON OBTENU | NON OBTENU | Immobile selon le signalement; valeurs live NON OBTENUES |
| BUS-102 | NON OBTENU | NON OBTENU | NON OBTENU | Normal / normal selon le signalement; libellé exact NON OBTENU | NON OBTENU | NON OBTENU | Avance selon le signalement; positions live NON OBTENUES |
| BUS-103 | NON OBTENU | NON OBTENU | NON OBTENU | `-` / `-` selon le signalement utilisateur | NON OBTENU | NON OBTENU | Immobile selon le signalement; valeurs live NON OBTENUES |
| BUS-104 | NON OBTENU | NON OBTENU | NON OBTENU | Normal / normal selon le signalement; libellé exact NON OBTENU | NON OBTENU | NON OBTENU | Avance selon le signalement; positions live NON OBTENUES |
| BUS-105 | NON OBTENU | NON OBTENU | NON OBTENU | `-` / `-` selon le signalement utilisateur | NON OBTENU | NON OBTENU | Immobile selon le signalement; valeurs live NON OBTENUES |
| BUS-106 | NON OBTENU | NON OBTENU | NON OBTENU | Normal / normal selon le signalement; libellé exact NON OBTENU | NON OBTENU | NON OBTENU | Avance selon le signalement; positions live NON OBTENUES |

Aucune valeur inconnue n’a été remplacée par une supposition. Les ACK/TCP par bus ne sont pas présents dans les journaux locaux consultés.

## 4. Preuves historiques conservées — à ne pas confondre avec F5J live

`artifacts/f5_stabilization_2quater/live-observation.txt` contient un relevé CORBA du 4 décembre, échantillons 12:16:26 à 12:17:21 WAT, soit quatre captures espacées d’environ 18–20 secondes. Au dernier sample :

| Bus | Statut archivé | Position archivée | Cible archivée | `lastUpdated` archivé | Coordonnées entre samples |
|---|---|---:|---|---|---|
| BUS-101 | EN_SERVICE | (120.0, 520.0) | ST-2 | 12:17:21.657 | Fixes |
| BUS-102 | EN_SERVICE | (566.73, 244.86) | ST-3 | 12:17:21.659 | Changeantes |
| BUS-103 | EN_SERVICE | (150.0, 180.0) | ST-10 | 12:17:21.657 | Fixes |
| BUS-104 | EN_SERVICE | (652.75, 508.54) | ST-7 | 12:17:21.657 | Changeantes |
| BUS-105 | EN_SERVICE | (220.0, 620.0) | ST-2 | 12:17:21.657 | Fixes |
| BUS-106 | EN_SERVICE | (806.19, 354.47) | ST-12 | 12:17:21.659 | Changeantes |

Les mêmes captures associent les BUS-101/103/105 à des départs le 5 décembre 2026 à 06:00, et BUS-102/104/106 à des départs à 06:15. Les données historiques placent les impairs à leurs positions d’origine; les profils de simulation archivés placent les pairs à des index de route différents. C’est compatible avec une attente des impairs et un repositionnement des pairs pendant cet ancien échantillon. La capture ne donne pas de vitesse échantillonnée ni d’ACK individuels et ne permet pas d’expliquer l’état F5J actuel.

Le log serveur `server-1796407271617.log` à 19:01:42 signale l’absence de télémétrie récente pour les six bus pendant ce lancement archivé. Le log Simulator correspondant est vide (0 octet). Ni l’un ni l’autre n’est une preuve de la chaîne TCP actuelle; ils ne détaillent aucun ACK ou rejet individuel.

## 5. CORBA, DTO et rendus (résumé de l’inspection source précédente)

La dernière sonde CORBA existante exécutée pendant F5I (22:13:22 WAT) a échoué avant `listAllBuses()` et avant toute lecture des servants : `COMM_FAILURE` causé par `Permission denied: connect`. Les méthodes `ControlService.getFleetSnapshot()` et `PassengerService.getBusesForLine()` n’ont pas retourné de DTO pendant F5J.

Dans les sources actuellement présentes :

- Control Center prend la valeur `BusDTO.status` de `BusTableModel.getValueAt(row, 2)` et la passe à `StatusCellRenderer`, puis à `statusBadge(Object)`. Les enums reconnues deviennent `Active`, `Delayed`, `Broken down` ou `Offline`; `null`/objet d’un type non `BusStatus` devient un tiret cadratin `—`; une enum inconnue retombe sur `Offline`.
- Passenger construit la ligne Swing personnalisée du tableau d’arrivées. Sa colonne `STATUS` reçoit `PassengerScheduledArrivalDisplay.Row.status`, formaté depuis `ScheduledArrivalDTO.status` / `BusDTO.status`. Les statuts connus deviennent `In service`, `Delayed`, `Breakdown`, `Out of service`; null/indisponible ou enum inconnue devient `Unavailable`. Cette source ne produit pas `-` comme statut dans cette colonne.
- Les deux clients utilisent le type IDL `BusDTO` mais deux appels CORBA distincts. Le serveur consulté statiquement utilise le même `CorbaDtoMapper.toDto(Bus)`, où un `BusState` nul est converti en `HORS_LIGNE`.
- Control Center actualise sa flotte à environ 1,2 s; Passenger lit les bus par ligne environ toutes les 2 s. JMS transporte des alertes et ne détermine pas le statut des lignes de bus.

Ce décalage entre le texte utilisateur confirmé et le comportement des sources présentes est un indice d’investigation, pas la preuve que les fenêtres exécutent ces sources. Le renderer, le DTO live et le code réellement chargé n’ont pas été observés.

## 6. TCP, horaires et cause du mouvement

Pour le F5J live, la phase du Simulator, les affectations de course, les heures prévues, les télégrammes émis, les ACK/rejets serveur et les positions avant/après sont **NON OBTENUS**. Aucun message ou déplacement de test n’a été généré.

Les archives de 12:16–12:17 montrent simultanément des timestamps progressifs pour les six bus, des coordonnées fixes pour 101/103/105 et changeantes pour 102/104/106. Cette distinction rappelle qu’un heartbeat récent n’est pas un déplacement et ne prouve pas un ACK individuel. Les horaires du 5 décembre et les positions d’origine peuvent expliquer cet instant historique, mais l’affectation, la phase du moteur et la communication TCP au moment de F5J sont inconnues. Il n’est donc pas établi si les trois bus actuels attendent, ne transmettent pas, sont rejetés, ou rencontrent une autre condition.

## 7. Versions et JAR trouvés

L’inventaire UI associe les fenêtres à une entrée `java.exe` sous `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe`; l’accès aux PID/commandes via CIM est refusé. Il n’a pas été possible de vérifier les JAR/classpaths réellement employés.

JAR présents dans le projet (métadonnées déjà relevées dans F5I) :

- `citymove-clients/target/citymove-clients-1.0.0-SNAPSHOT.jar`, modifié le 4 décembre à 19:56 WAT, 223 079 octets, SHA-256 `C1089FC89175747BB33C1F131BF7AA8B1F8B3442C8CF682454F9D181C118D39D`.
- `citymove-server/target/citymove-server-1.0.0-SNAPSHOT.jar`, modifié le 4 décembre à 09:45 WAT, 79 043 octets, SHA-256 `06395B352FABE8DB40CB3D3CF1D7D418622B0A40A133A8F4D4EE6F9AD0B65161`.

JAR présents dans la copie isolée F5F (non preuve qu’ils soient utilisés par l’environnement partagé) : clients `223 120` octets, modifié 21:45 WAT; serveur `81 738` octets, modifié 21:40 WAT. Leurs tailles diffèrent des JAR de la copie projet. Aucun JAR n’a été exécuté pendant F5J. Une version ancienne ou différente peut être envisagée, mais n’est pas démontrée.

## 8. Diagnostic et corrections proposées

### Immobilité

**Cause live non identifiée.** Proposition minimale : lorsque des accès normaux seront disponibles, comparer par bus course/phase dans Simulator, timestamp et coordonnées du dernier candidat TCP, ACK ou rejet associé, puis relire immédiatement les deux opérations CORBA. Ne modifier les horaires ni la logique de déplacement qu’après avoir identifié la première rupture de cette chaîne.

### Tiret de la colonne État

**Cause live non identifiée.** Proposition minimale : relever pour les mêmes six identifiants l’enum brute des réponses CORBA et la valeur juste avant chaque rendu, puis comparer le texte de cellule. Si les enums valides arrivent mais qu’un tiret apparaît, identifier le binaire chargé et corriger uniquement le mapper/rendu réellement exécuté. Si les valeurs divergent dès le serveur, comparer les deux servants et les DTO. Pas de changement proposé avant cette preuve.

Une cause commune aux deux symptômes n’est ni prouvée ni exclue. Le rendu ne pilote pas le mouvement; les couches doivent être corrélées sans assimiler un statut affiché ou un heartbeat à une progression.

## 9. Accès refusés et limites

- UI : Simulator et Passenger minimisés; Control Center inaccessible via l’arbre d’accessibilité et capture non ciblée. Pas d’activation/restauration autorisée dans cette mission.
- CORBA : dernier refus documenté 22:13:22 WAT, `Permission denied: connect` vers `localhost:1050`.
- Processus/ports : dernier refus documenté 22:12 WAT via CIM (`ressource CIM n’était pas disponible pour le client`). Aucune élévation ni méthode de contournement utilisée.
- TCP/ACK : aucun relevé actuel ni ACK individuels dans les journaux historiques consultés.
- Capture : aucune capture CityMove exploitable n’a été créée.

## 10. Fichiers consultés et créés

Fichiers lus directement pendant F5J :

- `C:\Users\msi\.codex\attachments\5923d31f-21fe-490d-94ab-ed43256bf956\Texte collé.txt`
- `artifacts/f5i/F5I_DIAGNOSTIC_REPORT.md`
- `artifacts/f5g/F5G_DIAGNOSTIC_REPORT.md`
- `artifacts/f5_stabilization_2quater/live-observation.txt`
- `artifacts/f5d_f5e/logs/server-1796407271617.log`
- `artifacts/f5d_f5e/logs/simulator-1796407281418.log`

Métadonnées des JAR consultées dans F5I, réutilisées ici sans exécution :

- `citymove-clients/target/citymove-clients-1.0.0-SNAPSHOT.jar`
- `citymove-server/target/citymove-server-1.0.0-SNAPSHOT.jar`
- `artifacts/f5f/isolated/project/citymove-clients/target/citymove-clients-1.0.0-SNAPSHOT.jar`
- `artifacts/f5f/isolated/project/citymove-server/target/citymove-server-1.0.0-SNAPSHOT.jar`

Fichier créé par cette mission :

- `artifacts/f5j/F5J_INTEGRATED_DIAGNOSTIC_REPORT.md`

Aucun autre fichier n’a été modifié.

## 11. Sécurité et verdict final

Aucun service/processus n’a été démarré, arrêté, tué ou redémarré. Aucun Start/Pause/Stop, Start All, mode accéléré, message JMS ou télémétrie n’a été utilisé. Aucune fenêtre n’a été restaurée, déplacée ou fermée. Aucun `mvn clean`, commit ou changement de checkpoint.

**CAUSE NON DÉMONTRABLE AVEC LES ACCÈS DISPONIBLES.** L’état live des six DTO et la progression TCP restent inconnus; les sources présentes ne rendent pas le même tiret Passenger que celui rapporté, et les JAR actifs n’ont pas pu être identifiés. Les preuves nécessaires pour attribuer l’immobilité ou le tiret à une première couche manquent.
