# F6-C — Validation du Launcher

**Date :** 5 décembre 2026  
**Résultat :** NON VALIDÉ pour la fiabilité complète; garde-fous de sécurité cohérents à la lecture. Tests F6-C non relancés.

## Contrôles du code

`ProcessSupervisor.Component` définit les sept composants et leurs ports/services : ActiveMQ, ORBD/CORBA, serveur intégré, Simulator, Administration, Control Center et Passenger. L’ordre de démarrage est dépendance-avant-client; l’arrêt suit l’ordre inverse. `Start All` inspecte chaque composant, ne relance pas un composant déjà déclaré RUNNING et en cas d’échec ne fait rollback que des enfants nouvellement démarrés par cette opération.

`WindowsProcessInspector` effectue une lecture Get-NetTCPConnection et Get-CimInstance Win32_Process pour inventorier port, PID, parent, date de création, nom, chemin exécutable et ligne de commande. `ManagedProcess.verify` exige le jeton unique de lancement, la signature de classe/commande, le nom et chemin de l’exécutable, le PID connu et une date de création proche. `stopNow`/ `stopOwnedProcess` vérifient l’identité à plusieurs étapes; si elle ne peut être confirmée, le résultat est `REFUSED_UNVERIFIED`. Un processus externe/non géré n’est pas arrêté. Ce comportement est une protection à conserver.

La vérification de port utilise une connexion socket à `127.0.0.1` avec timeout 450 ms. Le Launcher attend ActiveMQ/ORBD/serveur selon le composant et vérifie les réponses de santé appropriées. Il requiert Java 8 à `C:\Program Files\Java\jdk1.8.0_202`; le chemin ActiveMQ est fixé dans le code à `D:\Apache\ActiveMQ\apache-activemq-5.16.8`.

## Tests disponibles et résultats

Rapports existants datés du 5 décembre :

| Suite / test | Résultat |
|---|---|
| LauncherSmokeTest | 1 réussi; ouvre et ferme uniquement sa fenêtre de test, sans démarrer de service |
| ProcessSupervisorTest | 13 exécutés, 10 réussis, 3 échoués |
| `ownedChildCanBeObservedAndStoppedWithoutTouchingExternalProcesses` | Attend EXITED_NATURALLY; reçoit REFUSED_UNVERIFIED |
| `processDestroyFallbackIsDistinguishedFromNaturalExit` | Attend TERMINATED_BY_DESTROY; reçoit REFUSED_UNVERIFIED |
| `portProbeDetectsOpenAndClosedPorts` | Attend true pour un socket local ouvert; reçoit false |

Les tests de fixtures qui vérifient ordre de lancement/arrêt, rollback, absence de doublon et protection d’un composant externe ont des assertions rapportées passées. Le test de smoke ne signifie pas que les sept vrais services ont démarré.

## Diagnostic des échecs et des risques

- Les deux échecs d’identité se produisent dans les tests qui inspectent un enfant JVM réel. Les restrictions CIM déjà constatées et la vérification stricte du token/chemin peuvent expliquer REFUSED_UNVERIFIED; l’erreur détaillée de Get-CimInstance pour ces deux runs n’est pas conservée, donc la cause environnementale est probable, pas prouvée.
- Le test du port utilise une socket locale. Des journaux JVM de tests séparés contiennent `SocketException: Permission denied: connect`; cela confirme une restriction socket dans l’environnement, mais ne prouve pas que ce soit l’unique cause de l’échec du Launcher.
- Aucun défaut de code expliquant ces résultats n’est démontré. Ne pas remplacer la vérification d’identité par le PID, ni neutraliser le refus.
- L’inspection actuelle d’un processus vivant est NON VÉRIFIABLE sans inventaire Windows/CIM. La capture Launcher à 21:28 affichait plusieurs services RUNNING · MANAGED, mais l’étiquette GUI n’est pas une preuve indépendante de leur chemin/JAR.

## Tests sûrs / décision F6-C

Aucun test n’a été exécuté dans cette phase. Les tests de processus créent et arrêtent des enfants JVM et le test de smoke ouvre/ferme une fenêtre; Maven peut également recompilier des classes du Launcher déjà chargées par le Launcher ouvert. Les rapports existants suffisent pour analyser le résultat, et un rerun sandboxé pourrait répéter les refus de sockets. Cette décision évite les interférences et ne contourne pas les restrictions Windows.

**Classement :** ordre/dépendances et contrôles de sécurité VALIDÉS par code/tests fixture; comportement en conditions Windows normales NON VÉRIFIABLE; 3 tests réels d’inspection/probe en échec; aucune correction appliquée ni proposée comme défaut confirmé.
