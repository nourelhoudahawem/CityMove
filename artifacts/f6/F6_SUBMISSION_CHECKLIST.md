# F6 — Checklist des livrables de remise

**Date :** 5 décembre 2026  
**Archive finale :** non créée, conformément à la consigne.  
**Git :** aucun dépôt Git trouvé sous D:\Projects\CityMove; aucun commit/push effectué.

## Éléments nécessaires présents

| Élément | Présence / emplacement | État de remise |
|---|---|---|
| POM parent | pom.xml | Présent |
| POM des modules | six dossiers citymove-* | Présents |
| Sources Java | src/main/java dans les six modules | Présentes |
| IDL | citymove-common/src/main/idl/citymove.idl | Présent |
| Ressources JNDI | citymove-common/src/main/resources/jndi.properties | Présentes; URL locale, pas de secret |
| Ressources UI | ressources SVG et configuration Passenger | Présentes |
| README | README.md | Présent; sections Launcher et module UI/Launcher ajoutées durant cette mission |
| Rapports antérieurs | artifacts/f5u, f5v, f5w, f5x et autres dossiers artifacts | Présents; choisir les rapports finaux, ne pas envoyer tous les journaux sans tri |
| Rapports de finalisation | artifacts/f6/*.md | Préparés; la validation runtime F6-B et le build final restent incomplets |
| Scripts de lancement | exemples PowerShell dans README; pas de script autonome repéré | Suffisant pour exécution manuelle documentée, pas de script séparé |
| JAR | six artefacts sous les target | Présents, mais pas reconstruits lors de cette mission; identité de ceux chargés en runtime inconnue |

## README après mise à jour documentaire

Le README couvre maintenant :

- Java 8, Maven, ActiveMQ et ORBD.
- Ports CORBA/TCP/JMS employés par le scénario.
- Ordre de démarrage manuel et scénario de démonstration.
- Commandes des quatre applications Swing.
- Démarrage du shaded Launcher.
- Chemins Java 8 et ActiveMQ codés en dur dans le Launcher.
- Actualisation et arrêt contrôlé, avec refus si identité du processus non vérifiée.

La commande d’exemple a été changée de mvn clean install à mvn install. Aucun build n’a été exécuté pour cette modification.

## Fichiers générés ou non destinés à être remis en vrac

Présents dans le workspace :

- les dossiers target Maven;
- .idea et fichiers IDE;
- orb.db, utilisé par ORBD;
- plusieurs hs_err_pid*.log et replay_pid29308.log;
- journaux Launcher dans artifacts/f5d_f5e/logs (dont des fichiers de plusieurs Mo);
- fixtures, sorties de tests et anciens artefacts sous artifacts/.

Ne rien supprimer. Pour la remise, sélectionner les sources, POM, IDL, ressources, README et rapports utiles; ne pas inclure les dossiers target, états ORBD, fichiers de crash, logs de runtime ou fixtures de tests sans exigence du cours. replay_pid29308.log n’est pas listé dans .gitignore, donc l’exclure explicitement d’une remise manuelle.

## Vérification des secrets

Une recherche par nom de fichier pour .env, secret, credential, password, certificats et clés (hors target/artifacts) n’a trouvé aucun candidat. jndi.properties ne contient qu’une URL locale et des noms de destinations. Cette vérification par nom/contenu de configuration n’équivaut pas à un audit exhaustif de secrets dans chaque fichier; faire une dernière revue des éléments choisis avant partage.

## Blocages avant envoi recommandé

- F6-B : rapport des six bus indique transition HORS_LIGNE serveur à 21:35 et aucun ACK individuel conservé; attendre le créneau du 6 décembre et refaire l’observation.
- F6-C/D : tests Launcher échoués et crash natif JMS non résolus; les corrections ne sont pas démontrées nécessaires, et aucun test de reproduction sûr n’a été exécuté.
- F6-E : JARs présents/classes comparées pour six exemples, mais JAR actif non identifié; ETA après départ non observée.
- F8 : aucun build/test/packaging final de ce run; interfaces actives empêchent de réécrire sans risque les classes du workspace.
- Exigences de remise du cours non fournies; confirmer formats, identité de couverture et contraintes d’archive avec le barème réel.

**Verdict checklist :** structure source et documents principaux présents; prêt à préparer une sélection de remise, mais la certification technique finale et le build reproductible restent en attente.
