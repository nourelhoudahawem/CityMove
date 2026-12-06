# F6-F — Plan de démonstration vidéo CityMove (7 min 30)

**État :** plan prêt; aucune vidéo enregistrée. Filmer les séquences live seulement après reprise de F6-B et preuves par bus. Aucune séquence ne doit laisser croire que le compteur global vaut ACK individuel.

## Préconditions de tournage

- Utiliser un environnement où Java 8, ORBD, ActiveMQ et CityMove sont vérifiés.
- Relever d’abord le statut déjà présent. Ne pas lancer Start All si les composants tournent déjà.
- Avant de filmer une progression commerciale, obtenir pour les six bus une transition et des ACK corrélés; sinon expliquer la limite et montrer l’horaire planifié, sans simuler de mouvement.
- N’utiliser que des alertes/incidents effectivement générés par un événement réel. Aucun faux GPS ou faux JMS.
- Garder l’affichage de l’heure locale et du fuseau visibles lorsque le planning est présenté.

## Déroulé chronométré et texte oral

| Temps | Interface / éléments | Action | Texte oral simple | Technologie et preuve | Limite à annoncer |
|---|---|---|---|---|---|
| 0:00–0:35 | Diapositive d’ouverture / schéma | Présenter le nom et le besoin | « CityMove est un prototype de supervision d’un réseau de bus. Il sépare l’administration, la simulation, la supervision et l’information voyageurs. » | Architecture réellement présente : six modules Maven et un parent | Les données opérationnelles sont en mémoire |
| 0:35–1:05 | Launcher | Montrer les sept lignes et l’état, sans presser Start All si déjà démarré | « Le Launcher supervise ActiveMQ, ORBD, le serveur et les quatre applications. Il distingue les processus qu’il gère de ceux qui lui sont externes. » | ProcessSupervisor; état affiché et horodaté | Le statut GUI ne prouve pas à lui seul l’identité Windows; tests Launcher ont trois échecs sous cet environnement |
| 1:05–1:50 | Admin Dashboard | Présenter aperçu, bus, lignes/stations, puis courses planifiées | « L’Admin permet de consulter les bus et le réseau. Ici, je montre les courses chargées, leurs affectations et les heures dans Africa/Tunis. » | CORBA AdminService; listes et courses réelles visibles | Ne pas appeler les horaires une preuve de départ |
| 1:50–2:45 | Bus Simulator | Montrer les six bus, courseId, phase et statut TCP | « Le Simulator produit des positions GPS synthétiques. Chaque trame contient le bus, la ligne, l’heure, la position et la course quand elle a commencé. Le serveur répond par ACK ou erreur. » | TCP JSON; montrer un ACK individuel avec busId/tripId et deux coordonnées distinctes | Une connexion TCP ou un compteur global ne prouve pas six ACK; montrer uniquement les captures effectivement obtenues |
| 2:45–3:35 | Control Center | Montrer carte, bus sélectionné, position horodatée, statut/incident | « Control Center reçoit les instantanés du serveur. Je compare les positions au Simulator et distingue attente, repositionnement et service commercial. » | CORBA ControlService; données bus et alertes/incidents | Ne pas confondre statut EN_SERVICE et course commencée |
| 3:35–4:25 | Passenger Dashboard | Montrer lignes/stations, horaires, prochain passage, ETA si disponible | « Avant le départ, l’écran garde l’horaire mais laisse l’ETA indisponible. Après une télémétrie valide, le serveur peut estimer le temps restant sur l’itinéraire. » | PassengerService; géométrie ordonnée, vitesse, position, statut et course concordants | Ne pas afficher une ETA si bus hors ligne, vitesse invalide ou données anciennes |
| 4:25–5:05 | Control puis Passenger | Montrer une alerte réelle déjà présente; expliquer topic/queue | « Les alertes sont publiées sur le topic JMS pour les tableaux abonnés; les incidents sont transmis sur la queue. JNDI fournit la fabrique et les destinations. » | ActiveMQ, JMS, JNDI; montrer un événement métier véritable | Aucun message de démonstration inventé; abonnements topic non durables |
| 5:05–6:30 | Schéma + code/diagramme | Expliquer les trois voies de communication | « CORBA transporte les appels métier structurés. TCP transporte les trames de télémétrie. JMS diffuse les événements de façon asynchrone. JNDI retrouve les objets JMS. » | IDL commun, codec TCP, producers/consumers JMS | Pas d’authentification/chiffrement; rester sur loopback |
| 6:30–7:05 | Passenger / documentation | Résumer l’ETA, les horaires et les limites | « L’ETA est calculée seulement avec un bus exploitable, une course et une position cohérentes. Les positions sont simulées, pas fournies par un GPS réel. » | NetworkGeometry et PassengerService | L’ETA après départ et les six trajets restent à montrer seulement après validation réelle |
| 7:05–7:30 | Écran conclusion | Conclusion concise | « CityMove réunit administration, simulation, supervision et information voyageurs dans une architecture distribuée. Les preuves affichées correspondent à l’état réel de cette exécution. » | Rappeler les preuves réellement filmées | Mentionner explicitement les tests et trajectoires non validés |

## Réponses aux questions probables

- **Pourquoi CORBA ?** Le projet expose un contrat IDL commun et des services distants nommés pour les opérations Admin, Control et Passenger. Cela donne des appels métier typés entre JVM Java.
- **Pourquoi TCP ?** Les positions sont des mises à jour fréquentes et compactes. Une connexion socket échange une trame JSON et une réponse ACK/ERROR, sans détourner le service métier CORBA.
- **Pourquoi JMS ?** Les alertes et incidents sont des événements asynchrones consommés par plusieurs vues; l’émetteur n’a pas à appeler chaque écran.
- **Différence CORBA/TCP ?** CORBA appelle des méthodes distantes à partir d’interfaces générées; TCP transporte ici un protocole applicatif JSON défini par CityMove.
- **Rôle d’ActiveMQ ?** Broker qui reçoit et distribue messages JMS Topic et Queue.
- **Rôle de JNDI ?** Résoudre la ConnectionFactory et les destinations déclarées dans `jndi.properties`.
- **Comment les positions sont transmises ?** Simulator encode busId/lineId, coordonnées, vitesse, statut, station cible, timestamp et données de course en JSON, puis le serveur valide la trame et répond.
- **Traitement serveur ?** Vérifier version/type/champs, existence du bus, affectation et cohérence de position/horodatage, appliquer la télémétrie, puis ACK ou erreur.
- **Calcul ETA ?** Distance restante le long de la séquence de stations divisée par la vitesse, en unités de carte définies par le réseau; le service refuse des positions/stats non cohérents.
- **Détection des retards ?** Compare une arrivée estimée à l’arrivée planifiée pour la même course, bus, ligne et station; si les données nécessaires manquent, délai indisponible.
- **Rôle du Launcher ?** Gérer l’ordre des services et superviser seulement des processus dont l’identité est vérifiée; il refuse l’arrêt ambigu.
- **Comment les composants communiquent-ils ?** Admin/Control/Passenger ↔ serveur par CORBA; Simulator → serveur par TCP; serveur ↔ clients par événements JMS via ActiveMQ/JNDI.
- **Limites ?** Positions synthétiques, repository mémoire, topic non durable, réseau local non chiffré, absence actuelle de preuve runtime ACK par bus et tests environnementaux qui échouent.

## Captures à préparer

1. Schéma distribué.
2. Launcher avec états et horodatage.
3. Admin avec six affectations et heures/fuseau.
4. Simulator montrant un bus par busId et ACK, plus deux positions en service commercial.
5. Control Center sur le même bus et horodatage.
6. Passenger avant départ avec ETA indisponible, puis après départ avec données fraîches uniquement si vérifié.
7. Événement JMS réel affiché dans les interfaces.
8. Écran final avec limites et résultats de tests honnêtes.

**Aucun enregistrement ni aucune manipulation de fenêtre n’a été réalisé pendant la préparation du plan.**
