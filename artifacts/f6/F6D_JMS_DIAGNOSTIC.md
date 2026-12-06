# F6-D — Diagnostic du crash natif JMS

**Date d’analyse :** 5 décembre 2026  
**Résultat :** ANOMALIE NATIVE CONFIRMÉE dans un fork de test privé; cause racine non démontrée; broker partagé non touché.

## Preuves du crash

`citymove-server/hs_err_pid3308.log` et `target/surefire-reports/2026-12-05T20-23-17_674-jvmRun1.dumpstream` décrivent le crash de 20:23:21. L’exécution ultérieure `hs_err_pid29988.log` / `2026-12-05T20-49-41_074-jvmRun1.dumpstream` présente le même type d’exception.

- JVM : Oracle Java 8u202-b08, HotSpot 64-bit Windows.
- Exception : `EXCEPTION_INVALID_HANDLE (0xc0000008)`.
- Frame natif : `ntdll.dll+0x165e6a`.
- Thread courant : `ActiveMQ Transport Server: tcp://localhost:55027` (3308); un autre crash ultérieur est sur un port local éphémère différent.
- Frames Java : `TcpTransportServer.doRunWithServerSocket` / `TcpTransportServer.run`.
- Le dump rapporte en amont plusieurs `SocketException: Permission denied: connect`.
- Le crash a lieu hors de la VM, sans core dump/minidump disponible.

Le port éphémère différent et le même contexte ActiveMQ/socket montrent que ce n’est pas un incident lié au port partagé 61616. Les refus Windows de socket constituent une piste forte, mais aucun dump ne démontre qu’ils ont provoqué l’exception native.

## Isolation et gestion des ressources dans les tests

`JmsIntegrationTest` démarre un `BrokerService` privé sur `tcp://localhost:<port-éphémère>`, non persistant, JMX désactivé, avec suppression des messages au démarrage. Le port est réservé temporairement par `ServerSocket(0)`. `@AfterAll` arrête le broker, attend `waitUntilStopped` et restaure la propriété JNDI précédente.

Les producteurs/consommateurs principaux sont utilisés en try-with-resources; plusieurs tests ferment explicitement leurs ressources en finally. `JmsJndiConnection.send` ferme producteur et session dans finally, et `close` ferme connexion et contexte JNDI. `JmsMessageOutbox.close` arrête ses tentatives, interrompt le thread et attend jusqu’à une seconde. Ces chemins existent; ils ne prouvent pas qu’ils ont été exécutés jusqu’au bout lors du crash natif.

Les rapports historiques indiquent `JmsIntegrationTest` 11/11 réussis le 4 décembre et des intégrations privées réussies auparavant. Le run du 5 décembre est interrompu par le crash : ces résultats antérieurs ne valident pas le run complet ni le broker partagé.

## Versions et cause

Versions verrouillées par le projet : ActiveMQ 5.16.8, client JMS transitif Geronimo JMS 1.1 1.1.1, SLF4J 1.7.36, Logback 1.2.13, Surefire 3.2.5, JDK 1.8.0_202. Aucune incompatibilité démontrée par les POMs ou le dump. Le stack natif n’identifie pas un défaut Java du cycle de fermeture.

**Conclusion causale : NON DÉMONTRÉE.** Hypothèses ouvertes : restriction socket Windows/sandbox pendant le test, interaction du transport ActiveMQ avec cette fermeture/refus, ou autre défaut natif JDK/Windows. Aucun élément ne prouve une fuite précise de session, broker, thread ou socket comme cause.

## Décision de reproduction

Pas de reproduction exécutée. Le test utiliserait un broker privé et toucherait aucun message partagé, mais le test démarre un listener TCP local dans l’environnement qui a refusé des connexions sockets. De plus, exécuter le cycle Maven peut réécrire des classes serveur/common utilisées par les processus ouverts; les crashs natifs antérieurs attestent aussi un risque de nouveau fork instable. Une nouvelle exécution n’est pas nécessaire pour établir le diagnostic documentaire et ne contournerait pas les restrictions.

- **VALIDÉ :** crash natif de fork et présence d’un broker TCP privé dans la fixture.
- **VALIDÉ AVEC RÉSERVES :** les chemins de fermeture sont présents dans le code.
- **BLOQUÉ PAR L’ENVIRONNEMENT :** reproduction fiable du test TCP privé sous les restrictions socket.
- **NON VÉRIFIABLE :** cause racine exacte et relation avec le broker ActiveMQ partagé.

Aucun test n’a été supprimé, aucun broker partagé ni message réel n’a été touché, aucune correction n’a été appliquée.
