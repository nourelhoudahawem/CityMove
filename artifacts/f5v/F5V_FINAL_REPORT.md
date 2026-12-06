# F5V — Diagnostic du Simulator en exécution

**Date de validation :** 5 décembre 2026, 20:21 (+01:00)  
**Fuseau des horaires :** `Africa/Tunis` (UTC+01:00 à cette date)  
**Verdict : `PASS AVEC RÉSERVES`

## Résultat

Les trois bus signalés ne sont pas bloqués par une anomalie démontrée. Ils attendent leurs prochains départs planifiés. Le Simulator affiche `Simulation running`, `TCP connected`, `Telemetry Transmitting`, six bus sélectionnés et six courses chargées depuis Admin. À 20:21 le 5 décembre, des départs à 06:00 et 06:15 du jour suivant sont encore futurs. La règle des cinq secondes n’est donc pas en cause et n’a pas été modifiée.

Le serveur a émis son avertissement de démarrage « Aucune telemetrie recente » à 19:21:34 pour les six bus. La simulation a démarré à 19:22:19. `DataSeeder.seedDemonstrationTrips` calcule le prochain départ à 06:00 dans `Africa/Tunis`; si 06:00 est passé, il avance au jour suivant, puis affecte BUS-101/103/105 à 06:00 et BUS-102/104/106 à 06:15. Pour un serveur démarré le 5 décembre après 06:00, cela donne le 6 décembre 2026. Les événements visibles du Simulator confirment les `tripId` et l’état `Waiting for scheduled course` pour les six courses. La date du 6 décembre est calculée à partir de cette logique et de l’heure du serveur; elle n’a pas été relue dans la vue Scheduled Trips d’Admin pendant cette session.

## Séquence observée

| Bus | Course affichée | Départ attendu, heure locale | État Simulator observé | Position / télémétrie | ACK serveur |
| --- | --- | --- | --- | --- | --- |
| BUS-101 | `DEMO-L1-101` | 2026-12-06 06:00 | `WAITING`, événement à 19:22:19 | Dernier envoi global Simulator : 20:21:19; coordonnée actuelle individuelle non relevée | Oui, événement `Telemetry acknowledged by server` à 19:22:19 |
| BUS-102 | `DEMO-L1-102` | 2026-12-06 06:15 | `WAITING`, événement visible à 19:45:06 | Dernier envoi global Simulator : 20:21:19; coordonnée individuelle non relevée | Connexion TCP globale confirmée; ACK individuel non capturé |
| BUS-103 | `DEMO-L2-103` | 2026-12-06 06:00 | `WAITING`, événement à 19:22:19 | Dernier envoi global Simulator : 20:21:19; coordonnée individuelle non relevée | Connexion TCP globale confirmée; ACK individuel non capturé |
| BUS-104 | `DEMO-L2-104` | 2026-12-06 06:15 | `WAITING`, événement visible à 19:43:12 | Dernier envoi global Simulator : 20:21:19; coordonnée individuelle non relevée | Oui, événement `Telemetry acknowledged by server` à 19:22:19 |
| BUS-105 | `DEMO-L3-105` | 2026-12-06 06:00 | `WAITING`, événement visible à 19:22:19 et 19:33:03 | Dernier envoi global Simulator : 20:21:19; coordonnée individuelle non relevée | Connexion TCP globale confirmée; ACK individuel non capturé |
| BUS-106 | `DEMO-L3-106` | 2026-12-06 06:15 | Carte du bus focalisé : `WAITING`, position `(220.0, 620.0)`, cible « Place Republique » | Dernier envoi global Simulator : 20:21:19 | Connexion TCP globale confirmée; ACK individuel non capturé |

Le Simulator indiquait 17 552 messages transmis lors de la dernière capture et le compteur continuait d’augmenter. Ce compteur est global; il ne prouve pas un ACK pour chaque bus. Les événements observés distinguent le repositionnement initial sans `tripId` du démarrage d’une course. Aucun des états visibles ne signalait `COURSE_MISSED`, `ACTIVE` ou `COMPLETE` pour les trajets encore futurs.

## Identité et santé de l’instance

- La fenêtre réelle `CityMove | Bus Simulator` est ouverte. L’inventaire des applications de Windows l’associe à `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe`.
- Le Launcher affichait Simulator `RUNNING · MANAGED`, PID 11152, « CORBA + TCP 9090 », vérifié à 20:19:25. Son état global était `RUNNING`.
- La vue Simulator affichait `TCP connected`, `localhost:9090`, `Telemetry Transmitting` et une dernière position envoyée à 20:21:19.
- `Get-CimInstance Win32_Process` a échoué avec « L’accès à une ressource CIM n’était pas disponible pour le client. » `Get-NetTCPConnection` a également échoué via son fournisseur CIM. Aucun contournement n’a été tenté.
- Le chemin du JAR actif, la ligne de commande complète et les classes chargées ne peuvent donc pas être associés au processus réel. Le JAR Simulator local daté de 19:12:15 a été vérifié dans le précédent rapport F5V/F5U, mais il n’est pas prouvé que l’instance ouverte charge ce binaire.

## Décision et changements

Aucun défaut de planification n’est prouvé. Le comportement `WAITING` est cohérent avec les horaires du prochain jour de service. Aucun code, horaire, date, course partagée, délai de grâce ou configuration de service n’a été modifié. Aucun processus ni composant n’a été démarré, arrêté ou redémarré; `Start All` n’a pas été utilisé. Aucune télémétrie artificielle ni aucun message JMS n’a été publié.

La correction F5U du chargement Admin reste présente dans le dépôt. Les tests F5U antérieurs sont consignés dans [F5U_FINAL_REPORT.md](../f5u/F5U_FINAL_REPORT.md); aucun test de code n’a été relancé pour F5V, car aucun code n’a été modifié.

## Limites restantes

La fenêtre actuelle prouve le chargement de six courses et le mouvement d’émission TCP, mais elle ne fournit pas les six coordonnées/timestamps individuels ni six ACK corrélés. La date du 6 décembre est déduite du code de seed et de l’heure de démarrage du serveur; une lecture actuelle des six heures dans Admin reste à obtenir. L’identité du JAR actif et les classes réellement chargées demeurent invérifiables sous la restriction CIM.

**Verdict F5V : `PASS AVEC RÉSERVES`.**
