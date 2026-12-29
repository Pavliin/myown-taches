# Tâches (MyOwn)

[![CI](https://github.com/Pavliin/myown-taches/actions/workflows/ci.yml/badge.svg)](https://github.com/Pavliin/myown-taches/actions/workflows/ci.yml)

Appli Android de tâches pour **Nextcloud et tout serveur CalDAV** qui gère les tâches (VTODO) : Radicale, Baïkal, SOGo, Fastmail… Conçue d'abord pour Nextcloud, dans le cadre de [MyOwn](https://github.com/Pavliin/MyOwn) : ses listes sont celles de l'appli Tasks de Nextcloud.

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

## Serveurs compatibles

| Serveur | État |
|---|---|
| Nextcloud | Utilisée au quotidien (Nextcloud 35), listes partagées avec l'appli web Tasks. |
| Radicale | Testée (3.9) : connexion par l'adresse du serveur ou l'adresse CalDAV complète, création de liste, saisie rapide. |
| Autre serveur CalDAV | Devrait fonctionner s'il gère les VTODO et suit les RFC (découverte RFC 6764, `sync-collection`). Retours bienvenus dans les *issues*. |

## Construire

La bibliothèque commune est le sous-module `core/`, figé sur un commit :

```bash
git clone --recurse-submodules https://github.com/Pavliin/myown-taches.git
```

Pour travailler aussi sur la bibliothèque, la cloner à côté : `../myown-android-core` est alors
utilisée à la place du sous-module.

Pré-requis : JDK 17 et SDK Android (plateforme 36). Créer `local.properties` avec `sdk.dir=/chemin/vers/Android/Sdk`.

```bash
./gradlew :app:testDebugUnitTest      # tests
./gradlew :app:assembleRelease        # APK dans app/build/outputs/apk/release/
adb install -r app/build/outputs/apk/release/app-release.apk
```

Construit ainsi, sans clé de publication, l'APK est signé avec la clé de débogage : il s'installe tel quel, pour essayer.

Pour une version publiée, l'étiquette (`vX.Y.Z`) déclenche le workflow de release, qui construit un APK et un AAB signés avec la clé de publication (secrets `MYOWN_KEYSTORE_BASE64`, `MYOWN_KEYSTORE_PASSWORD`, `MYOWN_KEY_ALIAS`, `MYOWN_KEY_PASSWORD`) et s'arrête si la clé manque. L'APK et son empreinte sont publiés dans la GitHub Release ; l'AAB, pour Google Play, est conservé 90 jours en artefact du workflow.

## Connexion

Au premier lancement, saisir l'adresse du serveur, puis :

- **Nextcloud** : « Se connecter » ouvre la connexion dans le navigateur (SSO compris). Nextcloud crée un mot de passe d'appli propre à l'appli, révocable dans Paramètres → Sécurité. On peut aussi saisir un mot de passe d'appli créé à la main.
- **Autre serveur CalDAV** : « Autre serveur, ou connexion par mot de passe », puis identifiant et mot de passe (ou mot de passe d'application si le serveur en propose). L'adresse peut être celle du serveur ou son adresse CalDAV complète : l'appli trouve le service par la découverte standard (`/.well-known/caldav`, RFC 6764). Le mot de passe est gardé chiffré par le Keystore du téléphone.

## Versions et installation

- Notes de version : [CHANGELOG.md](CHANGELOG.md). APK signés dans les
  [Releases](https://github.com/Pavliin/myown-taches/releases).
- Préparer une version : `scripts/release.sh X.Y.Z`, puis `git push origin master vX.Y.Z`.
- Cloner avec la bibliothèque commune : `git clone --recurse-submodules` (sous-module `core/`, figé
  sur un commit). Un clone voisin `../myown-android-core`, s'il existe, est utilisé à sa place.
- [Politique de confidentialité](https://github.com/Pavliin/myown-android-core/blob/master/CONFIDENTIALITE.md) :
  aucune donnée collectée.

## Licence

AGPL-3.0.
