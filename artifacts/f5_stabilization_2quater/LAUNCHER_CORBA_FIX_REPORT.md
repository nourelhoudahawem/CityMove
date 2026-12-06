# Rapport — Correction CORBA du CityMove Launcher

**Date :** 4 décembre 2026  
**Verdict : PASS AVEC RÉSERVES**  
**Sécurité d’exécution :** aucun Start All, service CityMove ou dashboard n’a été démarré par cette mission. Aucun processus n’a été arrêté, ActiveMQ n’a pas été touché, F5F non lancée et aucun `mvn clean` exécuté.

## Fichiers concernés

Sources modifiées :

- `citymove-launcher/src/main/java/com/citymove/launcher/ProcessSupervisor.java` — commandes ORBD/serveur, chemin JDK fixé, jeton géré extrait dans un helper effectivement utilisé au lancement, et garde Java 8 avant les démarrages global et unitaire.
- `citymove-launcher/src/main/java/com/citymove/launcher/CityMoveLauncher.java` — message d’erreur Swing et sortie sans démarrage quand le Launcher tourne hors Java 8.
- `citymove-launcher/src/test/java/com/citymove/launcher/ProcessSupervisorTest.java` — tests des commandes générées, paramètres, ordre JVM, clients, jetons et refus d’une JVM incompatible.
- `citymove-launcher/src/main/java/com/citymove/launcher/Java8RuntimeGuard.java` — nouveau garde-fou version Java et message explicite.

Rapport créé : `artifacts/f5_stabilization_2quater/LAUNCHER_CORBA_FIX_REPORT.md`.

Le packaging a mis à jour les répertoires `target` des sept modules reactor, notamment `citymove-launcher/target/citymove-launcher-1.0.0-SNAPSHOT.jar` (JAR shaded). Aucune source métier, IDL, configuration ActiveMQ ou interface métier n’a été modifiée.

## Anciennes et nouvelles commandes

Le Launcher insère toujours un jeton UUID unique après l’exécutable : `-J-Dcitymove.launcher.token=<UUID>` pour ORBD et `-Dcitymove.launcher.token=<UUID>` pour les processus Java gérés.

### ORBD

Ancienne construction :

```text
<orbd.exe> -ORBInitialHost localhost -ORBInitialPort 1050
```

Nouvelle construction effective par `commandFor(ORBD)` puis `launchOwned()` :

```text
C:\Program Files\Java\jdk1.8.0_202\bin\orbd.exe
  -J-Dcitymove.launcher.token=<UUID>
  -port 1049
  -ORBInitialHost localhost
  -ORBInitialPort 1050
  -J-Dcom.sun.CORBA.ORBServerHost=127.0.0.1
```

### Serveur intégré

Ancienne construction :

```text
<java.exe> -Dcitymove.launcher.token=<UUID> -Xms32m -Xmx768m
  -Djava.naming.provider.url=tcp://localhost:61616 -cp <runtimeClasspath>
  com.citymove.server.CityMoveIntegratedServer localhost 1050 9090 127.0.0.1
```

Nouvelle construction :

```text
C:\Program Files\Java\jdk1.8.0_202\bin\java.exe
  -Dcitymove.launcher.token=<UUID>
  -Xms32m -Xmx768m
  -Dcom.sun.CORBA.ORBServerHost=127.0.0.1
  -Djava.naming.provider.url=tcp://localhost:61616
  -cp <runtimeClasspath>
  com.citymove.server.CityMoveIntegratedServer localhost 1050 9090 127.0.0.1
```

La propriété CORBA est un argument JVM avant la classe principale. Le dernier argument reste uniquement l’adresse de bind TCP du serveur (`127.0.0.1`). Le classpath, les arguments mémoire et les quatre arguments applicatifs sont préservés.

### ActiveMQ et applications

La construction ActiveMQ n’a pas été modifiée : elle conserve le JAR installé `D:\Apache\ActiveMQ\apache-activemq-5.16.8\bin\activemq.jar start`, les propriétés `activemq.*`, les arguments `-Xms256m -Xmx768m`, les chemins de config/data et le jeton MANAGED. Son exécutable Java est maintenant explicitement le JDK 8 demandé.

Les quatre constructions client conservent Java, mémoire, URL JMS et classpath ; seul le chemin de l’exécutable Java est maintenant fixé au JDK 8 :

```text
C:\Program Files\Java\jdk1.8.0_202\bin\java.exe -Dcitymove.launcher.token=<UUID>
  -Xms32m -Xmx768m -Djava.naming.provider.url=tcp://localhost:61616 -cp <runtimeClasspath>
  com.citymove.simulator.SimulatorDashboard

C:\Program Files\Java\jdk1.8.0_202\bin\java.exe -Dcitymove.launcher.token=<UUID>
  -Xms32m -Xmx768m -Djava.naming.provider.url=tcp://localhost:61616 -cp <runtimeClasspath>
  com.citymove.clients.admin.AdminDashboard

C:\Program Files\Java\jdk1.8.0_202\bin\java.exe -Dcitymove.launcher.token=<UUID>
  -Xms32m -Xmx768m -Djava.naming.provider.url=tcp://localhost:61616 -cp <runtimeClasspath>
  com.citymove.clients.control.ControlDashboard

C:\Program Files\Java\jdk1.8.0_202\bin\java.exe -Dcitymove.launcher.token=<UUID>
  -Xms32m -Xmx768m -Djava.naming.provider.url=tcp://localhost:61616 -cp <runtimeClasspath>
  com.citymove.clients.passenger.PassengerDashboard
```

## Java 8

Les chemins enfants sont fixés à :

```text
C:\Program Files\Java\jdk1.8.0_202\bin\java.exe
C:\Program Files\Java\jdk1.8.0_202\bin\orbd.exe
```

Les deux exécutables ont été trouvés. `java -version` a confirmé `1.8.0_202` (64-bit), et le rapport Surefire ciblé confirme `java.version=1.8.0_202` ainsi que `java.home=C:\Program Files\Java\jdk1.8.0_202\jre`.

Le Launcher refuse maintenant les démarrages si `java.version` ne commence pas par `1.8.`. Le garde est exécuté avant la boucle Start All et avant chaque démarrage individuel ; aucun service ne peut être partiellement démarré par un Launcher sous une JVM incompatible. `CityMoveLauncher.main()` affiche une boîte de dialogue d’erreur explicite puis s’arrête avant de créer le superviseur. Le lancement JAR sous le JDK 8 requis reste inchangé.

## Tests obligatoires

Commande ciblée exécutée sous le JDK 8 :

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk1.8.0_202'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
mvn -pl citymove-launcher -am '-Dtest=ProcessSupervisorTest,LauncherSmokeTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

Résultat : **BUILD SUCCESS**, 14 tests, 0 échec, 0 erreur, 0 ignoré. Vérifications ajoutées :

1. ORBD contient `-port 1049`, host/port Naming, adresse CORBA loopback et jeton MANAGED.
2. Serveur contient la propriété JVM CORBA avant la classe principale.
3. Le bind TCP `127.0.0.1`, ports CORBA/TCP, mémoire et classpath serveur sont conservés.
4. Les quatre classes principales et arguments communs clients sont générés correctement.
5. Les jetons Java/ORBD restent présents dans la commande gérée finale.
6. Java `17.0.1` est refusé avant Start All ou démarrage unitaire ; Java `1.8.0_202` est accepté.
7. Les tests existants de rollback Start All passent.
8. Les tests existants de détection EXTERNAL, refus de doublon, préservation des externes et refus d’arrêt sur identité incertaine passent.

## Packaging

Commande exécutée sous JDK 8 :

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk1.8.0_202'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
mvn -pl citymove-launcher -am -DskipTests package
```

Résultat : **BUILD SUCCESS** pour le reactor des sept modules nécessaires (Common, Server, UI, Simulator, Clients et Launcher avec le parent). Le JAR shaded du Launcher a été produit. Le plugin Shade a signalé les avertissements habituels de ressources/manifestes superposés et de `module-info.class`; aucune erreur de packaging n’est survenue. Aucun clean n’a été exécuté.

## Lancement du Launcher corrigé

Après validation par l’opérateur, pour ouvrir uniquement le Launcher (cela ne clique pas sur Start All) :

```powershell
& 'C:\Program Files\Java\jdk1.8.0_202\bin\java.exe' -jar 'D:\Projects\CityMove\citymove-launcher\target\citymove-launcher-1.0.0-SNAPSHOT.jar'
```

## Réserves et verdict

Les tests de commande appellent le même `commandFor()` que `startNow()` et Start All ; les tests Start All conservent leurs scénarios d’intégration isolés de rollback et de détection externe. Le packaging produit le JAR corrigé. Aucun service réel n’a cependant été démarré, conformément aux règles de sécurité ; aucune preuve live n’est donc revendiquée quant aux IOR/ports d’une nouvelle instance.

**PASS AVEC RÉSERVES.** La configuration générée est corrigée, les commandes testées et le JAR packagé sous Java 8. Start All n’a pas été exécuté : ce rapport ne prétend pas valider une nouvelle instance en fonctionnement ni l’état d’un Launcher déjà ouvert avant le packaging.
