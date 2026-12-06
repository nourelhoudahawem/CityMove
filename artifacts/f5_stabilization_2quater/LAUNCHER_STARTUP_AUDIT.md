# Audit de démarrage — CityMove Launcher

**Date :** 4 décembre 2026  
**Périmètre :** inspection statique en lecture seule du code, des POM, du README et des résultats de tests déjà présents. Aucun service ou Launcher n’a été démarré, aucune fenêtre fermée, aucun fichier modifié sauf ce rapport.

## Résultat exécutif

**START ALL NON AUTORISÉ.** La commande de démarrage générée pour ORBD n’explicite pas `-port 1049` et ne fournit pas `-J-Dcom.sun.CORBA.ORBServerHost=127.0.0.1`. La commande du serveur n’inclut pas non plus `-Dcom.sun.CORBA.ORBServerHost=127.0.0.1`. C’est un écart bloquant par rapport à la configuration CORBA validée précédemment : Start All ne peut pas garantir que le Naming Service et les IOR des servants annoncent l’adresse loopback requise.

## 1. Commandes générées par le Launcher

Les commandes ci-dessous viennent de `ProcessSupervisor.commandFor()`, `javaCommand()`, `activeMqHome()` et `launchOwned()`. Le Launcher insère un jeton aléatoire `-Dcitymove.launcher.token=<UUID>` après l’exécutable Java (ou `-J-Dcitymove.launcher.token=<UUID>` après `orbd.exe`) pour les processus qu’il gère. Le classpath est calculé dynamiquement depuis le runtime du Launcher. Pour les chemins Java, `javaExecutable()`/`jdkTool()` privilégient le JDK de `java.home`, puis cherchent `JAVA_HOME`.

### ActiveMQ

Commande construite (si le Launcher tourne sous le JDK 8 installé et que le chemin ActiveMQ codé en dur existe) :

```text
C:\Program Files\Java\jdk1.8.0_202\bin\java.exe
  -Dcitymove.launcher.token=<UUID>
  -Xms256m -Xmx768m
  -Djava.util.logging.config.file=logging.properties
  -Djava.security.auth.login.config=D:\Apache\ActiveMQ\apache-activemq-5.16.8\conf\login.config
  -Dactivemq.classpath=D:\Apache\ActiveMQ\apache-activemq-5.16.8\conf;D:\Apache\ActiveMQ\apache-activemq-5.16.8\conf
  -Dactivemq.home=D:\Apache\ActiveMQ\apache-activemq-5.16.8
  -Dactivemq.base=D:\Apache\ActiveMQ\apache-activemq-5.16.8
  -Dactivemq.conf=D:\Apache\ActiveMQ\apache-activemq-5.16.8\conf
  -Dactivemq.data=D:\Apache\ActiveMQ\apache-activemq-5.16.8\data
  -Djava.io.tmpdir=D:\Apache\ActiveMQ\apache-activemq-5.16.8\data\tmp
  -jar D:\Apache\ActiveMQ\apache-activemq-5.16.8\bin\activemq.jar start
```

Le répertoire de travail est le répertoire ActiveMQ ; `ACTIVEMQ_HOME`, `ACTIVEMQ_BASE`, `ACTIVEMQ_CONF`, `ACTIVEMQ_DATA` et `JAVA_HOME` sont aussi définis dans l’environnement enfant. Le JAR existe au chemin vérifié. Cette commande est un lancement Java direct, pas `activemq.bat start`.

### ORBD

```text
C:\Program Files\Java\jdk1.8.0_202\bin\orbd.exe
  -J-Dcitymove.launcher.token=<UUID>
  -ORBInitialHost localhost
  -ORBInitialPort 1050
```

Le port d’activation 1049 reste implicite au défaut JDK ORBD : aucun argument `-port 1049` n’est passé. L’option demandée `-J-Dcom.sun.CORBA.ORBServerHost=127.0.0.1` est absente. La présence d’un ORBD sur 1049 dans les anciens relevés confirme l’ancien comportement observé, mais ne corrige pas l’IOR NameService qui doit publier loopback.

### Serveur intégré

Avec le JDK 8 observé dans les rapports précédents, la forme générée est :

```text
C:\Program Files\Java\jdk1.8.0_202\bin\java.exe
  -Dcitymove.launcher.token=<UUID>
  -Xms32m -Xmx768m
  -Djava.naming.provider.url=tcp://localhost:61616
  -cp <runtimeClasspath>
  com.citymove.server.CityMoveIntegratedServer
  localhost 1050 9090 127.0.0.1
```

Le quatrième argument fixe bien l’adresse de bind TCP à `127.0.0.1`. **La propriété JVM `-Dcom.sun.CORBA.ORBServerHost=127.0.0.1` n’est pas présente.** Elle n’est définie ni dans `javaCommand()` ni par `ProcessBuilder.environment()` dans le code inspecté. Le fait qu’une commande manuelle antérieure ou une fixture l’ait utilisée ne signifie pas qu’elle est transmise par le Launcher.

### Applications

Toutes utilisent l’exécutable Java résolu au runtime, le jeton géré, `-Xms32m -Xmx768m`, `-Djava.naming.provider.url=tcp://localhost:61616` et `-cp <runtimeClasspath>` :

```text
<java.exe> -Dcitymove.launcher.token=<UUID> -Xms32m -Xmx768m
  -Djava.naming.provider.url=tcp://localhost:61616 -cp <runtimeClasspath>
  com.citymove.simulator.SimulatorDashboard

<java.exe> -Dcitymove.launcher.token=<UUID> -Xms32m -Xmx768m
  -Djava.naming.provider.url=tcp://localhost:61616 -cp <runtimeClasspath>
  com.citymove.clients.admin.AdminDashboard

<java.exe> -Dcitymove.launcher.token=<UUID> -Xms32m -Xmx768m
  -Djava.naming.provider.url=tcp://localhost:61616 -cp <runtimeClasspath>
  com.citymove.clients.control.ControlDashboard

<java.exe> -Dcitymove.launcher.token=<UUID> -Xms32m -Xmx768m
  -Djava.naming.provider.url=tcp://localhost:61616 -cp <runtimeClasspath>
  com.citymove.clients.passenger.PassengerDashboard
```

Le classpath et le chemin concret de `java.exe` dépendent de la JVM qui exécute le Launcher ; ils ne sont pas codés en dur pour les clients.

## 2. Ordre et dépendances

`START_ORDER` est :

1. ActiveMQ
2. ORBD
3. Serveur intégré
4. Simulator
5. Administration
6. Control Center
7. Passenger

Le serveur exige ORBD et ActiveMQ/JMS. Chacune des quatre applications exige ORBD et serveur ; Administration, Control Center et Passenger exigent aussi ActiveMQ. Simulator n’a pas de dépendance ActiveMQ dans `checkDependencies()`. Start All vérifie l’état après chaque démarrage, s’interrompt au premier échec/non-ready et tente un rollback en ordre inverse des seuls processus nouvellement gérés par cette invocation.

## 3. Java 8

- Le POM parent cible `maven.compiler.source/target=1.8`; le README demande Oracle JDK 8 `1.8.0_202` et les rapports de mission précédents attestent des essais sous cette version.
- Le chemin JDK 8 et le JAR ActiveMQ configuré existent dans ce checkout/machine.
- Le code du Launcher ne vérifie pas la version majeure de Java. `javaExecutable()` choisit d’abord le Java correspondant au `java.home` de la JVM courante. Si le Launcher est lancé sous un JDK moderne, ORBD (retiré après Java 8) et les classes CORBA historiques peuvent ne pas démarrer. La compatibilité réelle suppose donc de lancer le Launcher lui-même avec JDK 8 ; ce prérequis n’est pas imposé par le code.

Les rapports Surefire déjà présents indiquent `LauncherSmokeTest` 1/1 et `ProcessSupervisorTest` 11/11 sans échec. Ils étayent le superviseur et ses règles de cycle de vie, mais ne prouvent pas l’exécution Start All réelle ni la propriété CORBA manquante. Aucun test n’a été lancé pendant cet audit.

## 4. Processus MANAGED / EXTERNAL et doublons

- **MANAGED :** le Launcher suit ses enfants directs, leur ajoute un jeton unique et vérifie identité, PID, commande, exécutable et heure de création avant de les arrêter. Seuls ces enfants vérifiés sont arrêtables par le Launcher.
- **EXTERNAL / NON GÉRÉ :** les processus déjà détectés sont surveillés, pas arrêtés. La recherche s’appuie sur les ports/signatures de commande ; les dashboards sont reconnus par leurs classes principales. La règle de démarrage refuse un composant déjà RUNNING, un processus EXTERNAL et un port déjà occupé, ce qui évite de lancer un doublon dans ces cas.
- Les tests existants couvrent le refus de doublon pour un dashboard externe, la préservation des externes à Stop/fermeture, les conflits de port, l’ordre et le rollback. Leur succès statique ne rend pas sûr le démarrage de commandes dont la configuration CORBA ne correspond pas à la cible.
- Un service présent mais en ERROR/non sain bloque aussi le démarrage si son port est occupé ou son processus reconnu. Cela évite généralement un second listener ; Start All ne répare pas un processus externe mal configuré.

## 5. Recommandation

### START ALL NON AUTORISÉ

Ne pas utiliser Start All avec cette configuration : ORBD n’impose ni `-port 1049` ni `-J-Dcom.sun.CORBA.ORBServerHost=127.0.0.1`, et le serveur intégré ne reçoit pas `-Dcom.sun.CORBA.ORBServerHost=127.0.0.1`. Ce sont précisément les deux paramètres nécessaires à la correction CORBA validée précédemment. La version Java doit également être garantie comme JDK 8, alors que le Launcher ne l’impose pas. L’ordre, les gardes de dépendances et la prévention de doublons sont raisonnables, mais ils ne compensent pas ces écarts de commande.
