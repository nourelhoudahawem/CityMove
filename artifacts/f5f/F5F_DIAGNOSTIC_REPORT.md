# F5F — Diagnostic historique et technique CityMove

**État du diagnostic : 2026-12-04 20:55 WAT**  
**Périmètre :** lecture des rapports F4I (incluant F4I-W), F5A, F5B/F5C, F5D/F5E et F5 final, puis inspection statique des règles de planification et de déplacement. Aucun processus, service, fenêtre ou commande du Simulator n’a été manipulé. Aucun code n’a été modifié.

## Verdict du diagnostic

**Aucune régression de départ des BUS-101, BUS-103 et BUS-105 n’est démontrée par les preuves disponibles.** Leur immobilité à l’observation F5 est cohérente avec les horaires planifiés futurs et leur position initiale à la station d’origine. BUS-102/104/106 étaient initialement hors origine et ont donc une phase de repositionnement avant leur course commerciale. Les rapports historiques F4I-W et F5A montrent déjà cette même différence de phase. Le mécanisme de départ automatique est présent dans le code, mais aucune preuve live n’a été recueillie à l’heure de départ exacte pendant cette mission.

Cela ne permet pas de conclure que toute attente est toujours normale : un ancien instantané F4I-V a documenté un intervalle de télémétrie complètement figé. Cette panne de fraîcheur était distincte d’une attente planifiée avec des timestamps continuellement renouvelés.

## Preuves historiques examinées

### F4I et F4I-W

Le rapport F4I documente une observation du 4 décembre vers 00:06–00:08 WAT : les coordonnées des BUS-101/103/105 sont restées à leurs origines, leurs phases Simulator étaient `WAITING`, et leurs `lastUpdated` CORBA ont progressé à chaque échantillon. BUS-102/104/106 changeaient de coordonnées en phase `REPOSITIONING`. Les départs indiqués étaient ultérieurs (06:00/06:15). Le rapport conclut explicitement à des heartbeats acceptés sans mouvement commercial pour les impairs et à un repositionnement réel pour les pairs.

Le même rapport conserve un épisode antérieur séparé, F4I-V, où les timestamps et coordonnées de l’ensemble des six bus étaient figés. Cette observation avait été qualifiée de télémétrie périmée, pas d’attente normale. Elle ne démontre pas que l’algorithme de départ planifié actuel est en échec.

### F5A

Le relevé F5A du 4 décembre vers 09:07 indique les courses impaires prévues le 5 décembre à 06:00. BUS-101/103/105 étaient à leur origine, `WAITING`, coordonnées stables et timestamps renouvelés; BUS-102/104/106 avaient des coordonnées changeantes. Le rapport signale séparément le défaut d’ETA live `0 min` de BUS-103 en attente, corrigé ensuite dans F5B. Cette anomalie d’ETA n’est pas une preuve d’un défaut de départ ou de déplacement.

### F5B/F5C

Les snapshots vers 09:50 le 4 décembre confirment que les six timestamps progressaient mais que les coordonnées étaient alors toutes stables. Les bus pairs avaient regagné leur origine et attendaient eux aussi leur prochain départ du 5 décembre. Le rapport précise qu’aucun déplacement nouveau n’était démontré pendant cette fenêtre. Cela cadre avec la fin du repositionnement puis l’attente du prochain service.

### F5D/F5E et F5 final

F5D/F5E ne revendique pas de mesure live nouvelle des déplacements. Le rapport final F5 documente pour le 4 décembre vers 20:30 les événements `Waiting for scheduled course` sur les trois courses impaires, les départs du 5 décembre à 06:00, ainsi que des événements de repositionnement/attente pour les courses paires. Simulator affichait `Simulation running`, `TCP connected`, `Telemetry Transmitting`, et un compteur global croissant avec ACK. Control Center et Passenger affichaient les six bus actifs, mais leurs vues ne fournissaient pas les timestamps individuels des six bus. La clôture F5 est `PASS AVEC RÉSERVES`, pas une validation sans réserve.

Les comptes rendus antérieurs de circulation libre et les scénarios de test ne suffisent pas à établir que le même jeu de courses planifiées, aux mêmes dates et avec le même état initial, faisait avancer les six bus sans attente. Les tests d’un bus sans `ScheduledTripPlan` exercent au contraire le chemin cyclique `UNSCHEDULED`, différent du service planifié réel.

## Cause étayée par le code

1. `DataSeeder.seedDemonstrationTrips` crée le prochain service à 06:00 dans `Africa/Tunis`. Si l’heure de service du jour est déjà passée, la date est avancée au lendemain. Les bus 101/103/105 reçoivent l’heure de départ 06:00; les bus 102/104/106, 06:15.
2. `BusRoute.seededRoutes` initialise les bus 101/103/105 à l’index d’origine `0`; 102/104/106 commencent respectivement aux indices `2`, `3`, `2`.
3. `SimulatedBus.advanceScheduled` maintient un bus à `WAITING` tant que `nowMillis < departureAtMillis`, après le repositionnement éventuel. À l’heure prévue, il passe à `ACTIVE`, émet une première télémétrie de départ à l’origine avec le `tripId`, puis commence le mouvement sur les ticks suivants après ACK.
4. `BusFleetSimulator` génère un candidat de mouvement, l’envoie par TCP, puis ne commit le déplacement et l’état du plan qu’après une réponse serveur positive. Une absence de mouvement après un refus/une panne TCP est donc une autre cause possible, qui nécessite ses propres preuves d’ACK par bus.
5. Le mode cyclique existe pour les flottes sans horaires. Il ne constitue pas un mode accéléré compatible avec les courses actuellement assignées : `NetworkRepository` rejette `UNSCHEDULED` pour un bus affecté à une course planifiée.

**Cause du symptôme observé dans les captures disponibles :** l’attente des impairs avant leur départ planifié du lendemain, et non une anomalie de mouvement démontrée. **Différence entre les groupes :** les pairs avaient besoin de se repositionner depuis des stations non origines; les impairs étaient déjà à l’origine. Les timestamps en progression établissent la réception de heartbeats, mais ne prouvent pas un déplacement.

## Décision technique avant changement

Aucune correction du mode normal n’est justifiée par ces preuves. Modifier les horaires, l’initialisation métier ou le test de départ risquerait de décaler les courses réellement planifiées et ne serait pas une correction minimale étayée.

L’audit statique ne trouve pas de commande ou de facteur d’accélération distinct. Le mode sans horaires déjà présent ne peut pas être employé contre le serveur partagé pour les six bus assignés : le serveur le refuse par règle métier. Une accélération de départ produisant des télémétries `SCHEDULED_TRIP` avant l’horaire serait également rejetée par la validation temporelle du serveur. Un mode complet nécessitant des courses décalées et leur acceptation côté serveur aurait donc un périmètre plus large que le Simulator et pourrait modifier l’état partagé.

**Proposition minimale et sûre :** conserver le mode normal inchangé et concevoir un mode d’essai explicitement activé, isolé du service partagé, avec horloge/courses synthétiques et assertions locales six bus. Il pourra vérifier départ, progression, stations, ETA et retards sans toucher aux horaires réels ni publier vers ActiveMQ. La validation intégrée TCP/CORBA/JMS et l’affichage des dashboards exigeraient un environnement isolé ou une autorisation explicite de changer l’état du Simulator et du serveur partagé. Aucun mode accéléré n’est déclaré prêt à ce stade.

## Tests et validations

- **Exécuté dans cette mission :** recherches textuelles des rapports F4I, F5A, F5B/F5C, F5D/F5E et F5 final; lecture des sections relatives aux déplacements, horaires et réserves; inspection en lecture seule de `DataSeeder`, `BusRoute`, `SimulatedBus`, `BusFleetSimulator` et des règles de validation `NetworkRepository`.
- **Résultats historiques uniquement :** tests Java 8, tests Simulator/TCP/CORBA/JMS et packaging sont ceux rapportés dans les documents F4I/F5 précédents. Ils n’ont pas été relancés pendant ce diagnostic.
- **Non exécuté :** tests, packaging, sondes de services, capture de nouvelles données live, vérification à l’heure de départ, validation d’ETA/retard sur six bus, inspection des fenêtres et test intégré. Aucune de ces validations ne peut être revendiquée ici.
- **Limites d’accès déjà consignées en F5 :** les commandes Windows CIM/sockets ont été refusées et les probes loopback CORBA/JMS ont reçu `Permission denied: connect`. Ces limitations d’accès ne constituent pas en elles-mêmes des défauts fonctionnels.

## État des changements et suite

Aucun fichier source, configuration, horaire, donnée métier, POM, IDL, processus ou service n’a été modifié. Start All, les contrôles du Simulator, les messages JMS métier, `mvn clean` et les commits n’ont pas été exécutés.

**Correction du symptôme : aucune — régression non démontrée.** Le mode accéléré n’est pas présent et n’est pas déclaré prêt. Avant de réaliser un test intégré exigeant une activation du Simulator ou une modification d’état serveur, l’autorisation explicite demandée par la mission reste nécessaire. Le rapport final `F5F_FINAL_REPORT.md` n’est pas créé, faute de correction réalisée et de validation complète des six bus.

## Addendum F5F — mode accéléré isolé et validation intégrée (2026-12-04 21:46 WAT)

Depuis la rédaction de ce diagnostic, l’utilisateur a explicitement autorisé la préparation et l’exécution dans une copie isolée. Le mode `SimulationPace.ACCELERATED_TEST` et le contrôle explicite depuis Simulator ont été implémentés, avec désactivation par défaut et refus fermé vers les ports/broker partagés. Le détail des modifications et des preuves est dans [F5F_FINAL_REPORT.md](F5F_FINAL_REPORT.md).

Le test intégré final a démarré les fenêtres Simulator, Control Center et Passenger dans le processus de test isolé. Il a confirmé la case accélérée décochée au départ, puis l’a activée explicitement. Les six courses `F5F-TEST-` ont progressé via TCP avec ACK positifs, positions/timestamps cohérents dans CORBA et les deux dashboards, ETA disponibles, événement de retard/incident reçu sur le broker privé, puis arrivée aux terminus. Résultat `IntegratedServerProcessTest`: 2 tests, 0 failure, 0 error, `BUILD SUCCESS`. Le packaging Java 8 des sept modules a également réussi sans `mvn clean`.

La suite complète antérieure a produit 180 réussites et deux échecs du superviseur Launcher (`REFUSED_UNVERIFIED` dans deux tests d’identité de processus); les tests des modules fonctionnels ont réussi. L’inspection CIM des processus/ports de l’environnement partagé est restée refusée et n’a pas été contournée. Aucune nouvelle observation live des services partagés n’est revendiquée.

**Conclusion actualisée :** aucune régression d’horaire n’est démontrée; le mode accéléré est prêt uniquement pour l’environnement isolé; validation F5F **PASS AVEC RÉSERVES**. La suite intégrée et le packaging ne modifient aucun service partagé.
