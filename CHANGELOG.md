# Journal des versions

Toutes les évolutions notables de l'appli. Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/), versions [SemVer](https://semver.org/lang/fr/).
La section « Non publié » sert de notes de version : `scripts/release.sh` la reprend pour les stores (500 caractères au plus), en français puis, après une ligne `<!-- en -->`, en anglais.

## [Non publié]

- Partager une page ou un texte vers Tâches ouvre la saisie, déjà remplie.
- Raccourci « Nouvelle tâche » sur l'icône et dans les réglages rapides.
- Rappels : boutons « Dans 1 heure » et « Demain 9 h ». Ils sonnent aussi pour une tâche créée hors ligne.
- « Annuler » marche aussi après l'envoi au serveur, sous-tâches comprises.
- Lecteur d'écran : terminer et supprimer sans glisser.

<!-- en -->

- Sharing a page or text to Tasks opens quick add, already filled in.
- "New task" shortcut on the icon and in quick settings.
- Reminders: "In 1 hour" and "Tomorrow 9 AM" buttons. They also ring for a task created offline.
- "Cancel" also works after changes were sent, subtasks included.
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
