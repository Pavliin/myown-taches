# Tâches (MyOwn)

Appli Android de tâches branchée directement sur Nextcloud (CalDAV, listes de l'appli Tasks).

- **Aujourd'hui** : les tâches du jour, celles en retard, et les échéances proches.
- **Date ou échéance** :
  - « le jour » = à faire ce jour-là, invisible dans Aujourd'hui avant ;
  - « avant le » = à faire n'importe quand d'ici là, visible dès que l'échéance entre dans l'horizon (14 jours par défaut, réglable).
- **Saisie rapide en français** : « Appeler le garage demain 9h », « Rapport avant vendredi !! », « Sortir les poubelles chaque mardi #maison ».
- Récurrences (dont « à partir de la réalisation »), sous-tâches, rappels, priorités, étiquettes.
- Glisser à droite pour terminer, à gauche pour supprimer, avec annulation.
- Hors ligne : tout est enregistré sur le téléphone puis synchronisé ; une modification faite ailleurs entre-temps est fusionnée.
- Thème sombre par défaut, couleurs du téléphone (Material You).

Une tâche ouverte depuis l'appli Agenda s'ouvre ici (extra `task` = adresse de la tâche).

## Construire

Ce dépôt se construit avec la bibliothèque commune clonée à côté :

```text
Workspace/
├── myown-android-core/
└── myown-taches/
```

Pré-requis : JDK 17 et SDK Android (plateforme 35). Créer `local.properties` avec `sdk.dir=/chemin/vers/Android/Sdk`.

```bash
./gradlew :app:testDebugUnitTest      # tests
./gradlew :app:assembleRelease        # APK dans app/build/outputs/apk/release/
adb install -r app/build/outputs/apk/release/app-release.apk
```

L'APK de release est pour l'instant signé avec la clé de débogage : il s'installe tel quel, mais une vraie clé de publication sera nécessaire avant toute diffusion (et pour mettre à jour sans désinstaller une fois la clé changée).

## Connexion

Au premier lancement : adresse du Nextcloud, puis connexion dans le navigateur (SSO compris). Nextcloud crée un mot de passe d'appli propre à l'appli, révocable dans Paramètres → Sécurité. À défaut, on peut saisir un mot de passe d'appli créé à la main.

## Licence

AGPL-3.0.
