# F5X — Rapport final d’audit Control Center + Passenger Dashboard

Date : 5 décembre 2026 (Africa/Lagos)
Projet : `D:\Projects\CityMove`

## Résultat

**PASS AVEC RÉSERVES.** L’audit des sources/tests ne démontre pas de défaut fonctionnel reproductible dans les dashboards. Le runtime déjà ouvert présente en revanche des erreurs de chargement de classes et une fenêtre Control Center blanche. Les fenêtres n’ont pas été redémarrées et aucun service partagé n’a été arrêté. Aucun fichier source n’a été modifié : il n’y avait pas de correction source justifiée par une anomalie reproductible.

## Audit runtime en lecture seule

- **Control Center :** fenêtre blanche, état désactivé à l’observation. Le journal contient des `NoClassDefFoundError`/`ClassNotFoundException` pour `ControlDashboardFrame$18`, `NetworkMapPanel$MapCanvas$PassengerBusLabel`, `com.formdev.flatlaf.util.LoggingFacade` et `org.apache.activemq.util.JMSExceptionSupport`.
- **Passenger Dashboard :** interface visible avec 3 lignes et 6 bus actifs, badge « Live data », ETA affichées « — ». Le journal contient `PassengerDashboardFrame$9` introuvable et l’erreur ActiveMQ `JMSExceptionSupport`.
- Les classes anonymes/nichées correspondant aux sources actuelles existent dans `citymove-clients/target/classes`. Le JAR assemblé contient également les classes FlatLaf, ActiveMQ, Control Center et Passenger. L’ensemble est cohérent avec une instance ouverte utilisant un classpath/JAR différent ou devenu divergent après compilation; l’identité du JAR réellement chargé n’a pas pu être vérifiée à cause des restrictions CIM Windows. Cela ne prouve pas une régression des sources.
- Les horaires de courses du 6 décembre à 06:00 et 06:15 (Africa/Tunis), et les attentes avant départ déjà documentées dans F5V/F5W restent compatibles avec des ETA absentes tant qu’aucune télémétrie valide ne permet un calcul. Aucune télémétrie, alerte JMS ou donnée de course n’a été injectée ou modifiée pendant F5X.
- Les fenêtres ouvertes ne permettent pas une comparaison complète, bus par bus, des coordonnées et timestamps entre Admin, Simulator, serveur, Control Center et Passenger. Aucune affirmation de validation runtime complète n’est donc faite.

## Sources examinées

- `ControlDashboardFrame`: connexions et actualisations asynchrones, consommation d’alertes JMS avec reconnexion, fermeture des ressources.
- `PassengerDashboardFrame`: récupération CORBA, actualisation des bus et ETA, reconnexion, horaires programmés, états/indisponibilité, cartes et alertes.
- `NetworkMapPanel` et les composants de données de carte: association et rendu des marqueurs.
- Tests ciblés de Control Center, Passenger, carte, horaires, ETA et Swing.

Les appels distants des dashboards sont exécutés via `SwingWorker`; les tests de rendu et de modèle ciblés n’ont révélé ni duplication de marqueurs ni calcul d’ETA incorrect. Les données brutes et les six positions GPS réelles n’ont pas pu être comparées à travers tous les composants à partir des seules fenêtres disponibles.

## Tests et intégration

- Suite ciblée clients/UI : **42 tests, 0 échec, 0 erreur**, couvrant `ControlDashboardFrameTest`, `NetworkMapPanelTest`, `PassengerOfflineStartupTest`, affichage ETA et horaires, compatibilité calendrier, modèle de courses et smoke tests Swing.
- `CorbaProcessIntegrationTest` : échec d’environnement avant liaison du service, `SocketException: Permission denied: connect` sur loopback (`127.0.0.1`, ORBD éphémère). Il n’a pas validé ni invalidé le backend CityMove. Le test n’a pas touché aux processus partagés.
- Un premier passage non filtré `-am test` a aussi échoué au démarrage du fork Surefire de `citymove-server`/`JmsIntegrationTest` (« Accès refusé »). Les tests ciblés clients/ui ont ensuite passé.
- Aucun `mvn clean` n’a été exécuté.

## Packaging

`mvn package -DskipTests=true` : **BUILD SUCCESS**, reactor **7/7** : parent, common, server, UI, clients, simulator et launcher. Les six JAR modules existent. Le JAR Launcher assemblé contient `LoggingFacade`, `JMSExceptionSupport`, `ControlDashboardFrame` et `PassengerDashboardFrame`.

## Limite et suite recommandée

L’instance déjà ouverte n’a pas été stoppée ni redémarrée. Les erreurs de linkage et l’écran blanc persistent donc comme constat runtime non résolu dans cette exécution. Pour confirmer la cause et valider les écrans après rechargement, il faut autoriser une fermeture/reouverture contrôlée des seuls clients Control Center et Passenger (sans redémarrer serveur, ORBD ou ActiveMQ), puis comparer les données par bus. Le test CORBA d’intégration nécessite aussi une exécution autorisée à ouvrir un port loopback éphémère.

Aucun commit ou push n’a été fait. Launcher et Simulator n’ont pas été modifiés.
