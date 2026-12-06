# Mission 2 ter — Validation CORBA isolée et orchestration du Launcher

**Date :** 4 décembre 2026 (WAT, UTC+01:00)  
**Projet :** `D:\Projects\CityMove`  
**Décision : PASS AVEC RÉSERVES**  
**F5F : non commencée. Aucun service CityMove partagé n’a été redémarré.**

## 1. Préservation et état initial/final

Les rapports Mission 2 bis, F5D/F5E et F5B/F5C ont été consultés. L’inventaire Windows final (après les essais) confirme toujours les PID historiques, leurs lignes de commande et les mêmes ports partagés :

| Composant | PID | Parent | Commande/rôle | Port final |
|---|---:|---:|---|---|
| ActiveMQ | 23980 | 27064 | JDK 8, `activemq.jar start` | 61616, LISTEN |
| ORBD | 208 | 21944 | JDK 8, `orbd.exe -ORBInitialHost localhost -ORBInitialPort 1050` | 1049 et 1050, LISTEN |
| Serveur intégré | 20396 | 15132 | JDK 8/Maven, `CityMoveIntegratedServer localhost 1050 9090` | 60042 et 9090, LISTEN |
| Administration | 26876 | 13648 | JDK 8/Maven, `AdminDashboard` | Interface existante |
| Simulator | 18492 | 21668 | JDK 8/Maven, `SimulatorDashboard` | Interface existante |
| Control Center | 11204 | 14600 | JDK 8/Maven, `ControlDashboard` | Interface existante |
| Passenger | 23320 | 21228 | JDK 8/Maven, `PassengerDashboard` | Interface existante |

Exécutable Java des processus actifs : `C:\Program Files\Java\jdk1.8.0_202\bin\java.exe`. État final des listeners partagés : `61616 → 23980`, `1049/1050 → 208`, `60042/9090 → 20396`. Les dashboards sont restés présents. Aucun processus de fixture (`CityMoveCorbaServer`, probe CORBA ou `ProcessSupervisorTest$ChildMain`) n’était présent à la vérification finale. Les ports temporaires 1150/1151 étaient libérés.

Aucune configuration globale Windows, pare-feu, POM, IDL, protocole ou code Passenger n’a été modifié. Aucun `mvn clean`, événement ActiveMQ réel, ni opération sur les données métier. Les seules sources modifiées sont le superviseur Launcher et son test, décrits en section 5.

## 2. Fixture CORBA JDK 8

### Préparation et piège de port constaté

Java utilisé : Oracle JDK `1.8.0_202`; Maven `3.9.16`. La plage a été sondée par bind local avant lancement. Le test final a utilisé :

- ORBD initial/Naming Service : `localhost:1150`.
- Port d’activation ORBD : `1151`, fixé explicitement avec `-port 1151`.
- Serveur CORBA CityMove sans couche JMS : `CityMoveCorbaServer localhost 1150`, dépôt en mémoire.
- Adresse d’annonce pour ORBD et serveur : `-J-Dcom.sun.CORBA.ORBServerHost=127.0.0.1` / `-Dcom.sun.CORBA.ORBServerHost=127.0.0.1`.

Un premier essai n’avait déplacé que `-ORBInitialPort`; ORBD a alors tenté de prendre son port d’activation par défaut 1049, occupé par l’ORBD partagé, et s’est arrêté avec `BindException: Address already in use`. Cette tentative n’a pas affecté le PID 208. La documentation JDK 8 expose bien `-port` séparément de `-ORBInitialPort`; le deuxième essai a donc fixé les deux ports temporaires distincts. Le serveur intégré n’a pas été démarré comme fixture, afin de ne pas connecter ses producteurs JMS au vrai broker.

### Résultats CORBA directs

Probe client JDK 8, sans modification/réécriture d’IOR :

- Naming Service local : accessible sur 1150; **3 bindings** présents : `CityMoveAdminService`, `CityMoveControlService`, `CityMovePassengerService`.
- Les trois services ont été résolus et narrowed directement. Les IOR des trois objets ont annoncé `127.0.0.1`.
- `AdminService.listAllBuses()` a répondu **SUCCESS, 6 entrées** : BUS-101 à BUS-106.
- Aucun `10.26.15.19` dans les IOR des servants de cette fixture; l’appel métier a fonctionné depuis l’IOR normal.
- Le port d’activation ORBD était distinct du Naming Service (1151 contre 1150). L’ORB du serveur a ouvert son endpoint IIOP local dynamique; l’appel distant au servant confirme que ce port était joignable.

La preuve texte du probe est conservée dans `artifacts/f5_stabilization_2ter/probe-result.log`; source du client dans `CorbaDirectFixtureProbe.java`. Le journal ORBD garde également la première erreur de bind par défaut, séparée du résultat final réussi.

Comparaison avec l’état réel : la Mission 2 bis avait capturé l’IOR NameService et Admin contenant l’adresse `10.26.15.19`, non présente sur les interfaces actuelles, et avait démontré un appel Admin réussi seulement après substitution en mémoire vers une interface locale. La fixture actuelle prouve qu’avec l’annonce forcée à 127.0.0.1, les trois bindings sont utilisables sans substitution manuelle. Elle ne prouve pas encore le redémarrage ni le comportement des PID partagés.

Le test isolé n’a pas refait un serveur temporaire annonçant volontairement une adresse injoignable : le cas en échec reste étayé par la sonde sur l’IOR des vrais services historiques et les sockets `SYN_SENT`/timeouts de la mission précédente.

## 3. Durée de vie et nettoyage des fixtures

Les seuls services temporaires furent ORBD sur 1150/1151, `CityMoveCorbaServer` sans JMS sur le classpath compilé, le probe client et les enfants Java de tests Launcher. Après l’appel CORBA, le serveur fixture a reçu son arrêt propre `stop`; ORBD a été arrêté par l’option `-terminate` avec port d’initialisation fixture après validation de son identité. Les sockets temporaires 1150/1151 ne sont plus en écoute. Aucun processus de test ne restait; tous les PID/ports partagés listés en section 1 demeuraient actifs.

## 4. Plan préparatoire de rechargement partagé — aucune action exécutée

La correction est confirmée en fixture mais **elle n’est pas déployée**. Les commandes actuelles relevées :

```text
ORBD actuel:
C:\Program Files\Java\jdk1.8.0_202\bin\orbd.exe -ORBInitialHost localhost -ORBInitialPort 1050

Serveur actuel:
mvn -pl citymove-server org.codehaus.mojo:exec-maven-plugin:3.5.0:java
  -Dexec.mainClass=com.citymove.server.CityMoveIntegratedServer
  "-Dexec.args=localhost 1050 9090"
```

Commandes proposées pour une fenêtre autorisée :

```text
ORBD corrigé:
C:\Program Files\Java\jdk1.8.0_202\bin\orbd.exe -port 1049 -ORBInitialHost localhost -ORBInitialPort 1050 -J-Dcom.sun.CORBA.ORBServerHost=127.0.0.1

Serveur corrigé:
Session PowerShell locale avec JAVA_HOME=C:\Program Files\Java\jdk1.8.0_202,
MAVEN_OPTS contenant -Dcom.sun.CORBA.ORBServerHost=127.0.0.1, puis la commande Maven serveur actuelle ci-dessus.
```

Le fixture Java a confirmé la propriété `com.sun.CORBA.ORBServerHost` directement sur ORBD et sur le processus serveur. La propagation de cette propriété par l’environnement Maven `MAVEN_OPTS` de la commande intégrée devra être vérifiée dans la fenêtre de rechargement (ou passée comme propriété JVM équivalente) avant de considérer le déploiement réussi.

### Pourquoi ORBD et le serveur sont concernés

- Le **serveur** publie les IOR Admin/Control/Passenger; PID 20396 doit donc être relancé avec l’adresse locale.
- L’IOR du **Naming Service ORBD** lui-même était aussi publié avec `10.26.15.19`; redémarrer uniquement le serveur laisserait les clients incapables de narrow le NameService. Le redémarrage ORBD PID 208 est donc requis pour corriger cette référence, puis les clients doivent obtenir un nouveau contexte Naming.
- ActiveMQ PID 23980 ne nécessite pas de redémarrage.

### Ordre conseillé et effet

1. Prévenir les utilisateurs et suspendre la simulation; préparer les consoles de lancement/arrêt.
2. Relever de nouveau PID et sockets. Demander un arrêt gracieux du serveur 20396 avec sa console (`stop`), puis vérifier la libération de ses endpoints CORBA et TCP.
3. Arrêter ORBD 208 via `orbd ... -terminate` sur son couple actuel 1050/1049; vérifier la disparition de ces listeners.
4. Lancer ORBD corrigé sur les mêmes ports 1050/1049; vérifier l’IOR NameService et un narrow direct sur localhost.
5. Lancer le serveur corrigé avec `localhost 1050 9090`; vérifier les trois bindings, `AdminService.listAllBuses`, 9090/60042 et le nouvel IOR d’Admin.
6. Relancer Simulator, Administration, Control Center et Passenger afin qu’ils ne gardent aucune référence Naming obsolète; valider TCP, CORBA, JMS/JNDI, ETA BUS-103, ETA arrivée réelle à 0, planning et infobulle Admin.
7. Conserver ActiveMQ actif durant toute l’opération et vérifier ensuite qu’aucun port temporaire n’est resté ouvert.

**Interruption estimée :** 2 à 5 minutes pour CORBA/TCP jusqu’à la remise en service, plus le temps de relance et validation des quatre interfaces. Les clients auront une coupure CORBA; le Simulator perdra sa connexion TCP et reprendra après relance; les consommateurs Control/Passenger pourront se reconnecter à JMS une fois lancés. ActiveMQ restera démarré.

**Risque données :** le serveur intégré crée un nouveau `NetworkRepository` en mémoire et appelle `DataSeeder.seedIfEmpty`. Le redémarrage peut donc perdre les positions courantes, statuts et évolutions récentes non persistés, et repartir des données de démo. Le risque concerne les données en mémoire du serveur; aucun effacement de stockage n’est prévu. Les files/tables gérées par ActiveMQ ne sont pas redémarrées par ce plan.

**Retour arrière :** si les contrôles post-démarrage échouent, arrêter gracieusement uniquement le nouveau serveur/ORBD identifiés, relancer leurs commandes précédentes sur 9090/1050/1049, puis vérifier les ports et les bindings. Ce retour remettrait aussi l’IOR erroné si l’ancienne propriété d’annonce est restaurée; il rétablit la disponibilité baseline, pas la correction. Le Simulator et les autres clients seraient relancés une fois les services décidés.

Rechargement Administration distinct : après le serveur et ORBD stabilisés, fermer puis ouvrir seulement Administration PID 26876 avec les classes clients compilées actuelles, et vérifier l’infobulle complète. Passenger ETA est côté serveur : relancer Passenger seul ne charge pas le correctif; il faut que PID 20396 soit déjà rechargé. Aucun de ces arrêts n’a été exécuté.

## 5. Launcher — changement et essais isolés

Un défaut de cycle partiel a été confirmé à la lecture du chemin `Start All`: à l’échec d’un composant, les processus nouvellement lancés précédemment restaient actifs. Le superviseur réalise maintenant un rollback inverse limité aux processus gérés créés par cet appel; les services déjà présents/externe ne sont pas ajoutés à la liste. L’arrêt conserve les vérifications d’identité existantes et refuse toujours un enfant si son identité n’est pas confirmée.

Un seam `RuntimeAdapter` package-private permet de fournir inventaire, disponibilité, commande, santé et identité synthétiques pour les tests; le constructeur de production garde l’inspecteur et commandes Windows par défaut. Pas de changement d’interface graphique, dépendance, POM, IDL ou configuration.

Résultats sous Java 8 :

- `ProcessSupervisorTest` + `LauncherSmokeTest` : **12 tests, 0 échec/erreur**.
- Le scénario Start All démarre sept véritables processus enfants Java fixtures dans l’ordre ActiveMQ → ORBD → serveur → Simulator → Administration → Control → Passenger, puis un deuxième Start All ne crée pas de doublon. Stop Managed Services termine les enfants en ordre inverse.
- L’échec prématuré au milieu du démarrage interrompt Start All et déclenche le rollback inverse des nouveaux enfants gérés; aucun service externe n’est inclus.
- Le port de fixture occupé bloque le lancement; le test de sonde de port ouvre réellement un ServerSocket temporaire. Un processus Simulator EXTERNAL de fixture demeure actif après Stop Managed Services et fermeture du superviseur.
- Si l’adaptateur de fixture refuse l’identité d’un processus pourtant démarré, l’arrêt est refusé; après rétablissement de l’identité, le processus appartenant au test s’arrête proprement.
- Les tests historiques `ownedChildCanBeObservedAndStoppedWithoutTouchingExternalProcesses` et `processDestroyFallbackIsDistinguishedFromNaturalExit` utilisent toujours le véritable `WindowsProcessInspector` pour le PID/exécutable/commande/date de création et couvrent l’arrêt gracieux et le fallback.

**Réserve de représentativité :** le test d’orchestration utilise de vrais enfants Java mais un inventaire/identité synthétiques injectés; il n’exécute pas les vraies commandes ActiveMQ/ORBD/serveur/UI ni leurs ports de production. Les contrôles Windows d’identité sont testés séparément par les deux tests directs, et le probe de port réel est couvert séparément. Une fermeture puis réouverture complète du Launcher avec transfert d’ownership entre instances n’a pas de test dédié. Aucun service réel n’a servi de fixture.

## 6. Vérification technique

- `PassengerEtaTest` sous JDK 8 : **8 tests, 0 échec/erreur**.
- Launcher final : **12 tests, 0 échec/erreur**; les tentatives CORBA de fond des anciens superviseurs default-constructor affichent l’échec attendu vers l’IOR partagé `10.26.15.19` et ne sont pas des fixtures échouées.
- `mvn -pl citymove-launcher -am package -DskipTests` : **BUILD SUCCESS**, réacteur des sept modules, JAR Launcher ombré produit.
- Aucun `mvn clean`. Le code client compilé inclut Passenger sans changement de design.
- Les suites complètes CORBA intégrées et tous les tests de tous les modules n’ont pas été rejoués dans cette mission. Le test de fixture couvre les bindings/servants, mais pas JMS ni TCP intégré.

## 7. Réserves et décision

1. Les PID partagés conservent l’IOR non local `10.26.15.19`; la correction ne sera active qu’après une autorisation de coupure coordonnée, redémarrage ORBD + serveur et relance des clients.
2. La valeur `MAVEN_OPTS` de propagation de la propriété serveur n’a pas été testée sur le processus intégré, seulement la propriété JVM directe sur le serveur fixture.
3. Les positions/statuts actuels du dépôt en mémoire peuvent être réinitialisés par le redémarrage; l’autorisation devra prendre en compte cette perte.
4. L’ETA Passenger et l’infobulle Administration sont vérifiés par source/build/tests, pas encore en direct; le design Passenger n’a pas été touché.
5. Pas de tests de toutes les suites du réacteur, ni de redémarrage complet d’un Launcher sur des services partagés.

**Décision : PASS AVEC RÉSERVES.** La correction CORBA est validée isolément avec les trois références et un appel métier direct; l’orchestration Launcher et le rollback fonctionnent sur processus fixtures; Passenger ETA et le package sept modules passent. Les services CityMove partagés sont restés intacts et actifs. La prochaine étape nécessite l’autorisation explicite de couper ORBD 208, serveur 20396 et les interfaces clientes (26876, 18492, 11204, 23320) pendant la fenêtre planifiée. ActiveMQ 23980 restera actif. F5F n’a pas commencé.
