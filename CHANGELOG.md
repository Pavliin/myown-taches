# Journal des versions

Toutes les évolutions notables de l'appli. Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/), versions [SemVer](https://semver.org/lang/fr/).
La section « Non publié » sert de notes de version : `scripts/release.sh` la reprend pour les stores (500 caractères au plus), en français puis, après une ligne `<!-- en -->`, en anglais.

## [Non publié]

## [0.3.0] - 2026-12-29

- Widget : tâches du jour et des 3 jours suivants, à cocher depuis l'accueil.
- Recherche dans les titres, notes et étiquettes. Toucher une étiquette montre ses tâches.
- Partager une page ou un texte vers Tâches ; raccourci et tuile « Nouvelle tâche ».
- Rappels : « Dans 1 heure » et « Demain 9 h ». Ils sonnent aussi hors ligne.
- « Annuler » marche aussi après l'envoi, sous-tâches comprises.
- Lecteur d'écran : terminer et supprimer sans glisser.

<!-- en -->

- Widget: today's tasks and the next 3 days, to tick from the home screen.
- Search in titles, notes and tags. Touch a tag to see its tasks.
- Share a page or text to Tasks; "New task" shortcut and tile.
- Reminders: "In 1 hour" and "Tomorrow 9 AM". They also ring offline.
- "Cancel" also works after sending, subtasks included.
- Screen reader: complete and delete without swiping.

## [0.2.0] - 2026-12-18

- Interface en anglais : elle s'affiche en anglais quand le téléphone n'est pas réglé en français.
- La saisie rapide comprend aussi l'anglais (« tomorrow 2pm », « by friday », « every week »).

<!-- en -->

- English interface: shown in English when the phone is not set to French.
- Quick add understands English too ("tomorrow 2pm", "by friday", "every week").

## [0.1.0] - 2026-12-17

Première version publique.

- Vue Aujourd'hui, tâches datées ou à échéance, saisie rapide en français (« demain 9h », « avant vendredi »).
- Nextcloud (listes de Tasks) ou tout serveur CalDAV.
- Récurrences, sous-tâches, rappels avec bouton « Terminée » dans la notification.
- Fonctionne hors ligne, fusion des modifications concurrentes.
