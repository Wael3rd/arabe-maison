# Sarah et Youssef

Ouvrir [la planche](preview/index.html) par double-clic, sans serveur ni connexion. Les personnages sont présentés côte à côte à 200 et 72 px. Les quatre commandes s’appliquent à toute la planche. « Images fixes » montre les PNG et s’active au démarrage si le système demande moins de mouvement.

Sarah est la fennec au foulard turquoise. Youssef est le hérisson aux piquants indigo. Les prénoms servent uniquement à la présentation. Le sourire chaleureux de « content » et les bonds avec confettis de « fête » ont chacun leur fichier. « Triste » commence par une moue puis les pattes offrent un cœur. « Parle » alterne sourires fermés, ouvertures et lèvres arrondies, sans synchronisation avec un enregistrement.

## Fichiers et mesures

Pour chaque nom du tableau, les quatre fichiers portent le même nom de base dans [lottie/](lottie/) (`.json`), [png/](png/) (`.png`), [svg/](svg/) (`.svg`) et [preview/gif/](preview/gif/) (`.gif`). Chaque JSON est aussi copié dans [res/raw/](../../android/app/src/main/res/raw/). Les octets indiqués sont ceux des fichiers sur disque, hors compression de l’APK.

Les compositions vectorielles transparentes font 320 × 320 à 30 images/s. La dernière image de chaque boucle rejoint la première. Le numéro de pose fixe commence à zéro. PNG transparents de 640 × 640 et SVG de même cadrage. Les GIF de 200 × 200 servent à la revue. Leur palette et leur transparence binaire réduisent la finesse des contours et de l’ombre. Leur durée par image est arrondie au centième de seconde.

<!-- mesures -->
| État | Nom sans extension | Images | Durée (s) | Pose fixe | JSON (o) | PNG (o) | SVG (o) | GIF (o) |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| Repos | `fennec_repos` | 108 | 3,6 | 0 | 41448 | 128515 | 29231 | 968037 |
| Parle | `fennec_parle` | 48 | 1,6 | 28 | 50128 | 132237 | 30516 | 434583 |
| Content | `fennec_content` | 66 | 2,2 | 20 | 42800 | 128453 | 28369 | 577376 |
| Fête | `fennec_fete` | 72 | 2,4 | 28 | 60578 | 131935 | 34226 | 634052 |
| Étonné | `fennec_etonne` | 54 | 1,8 | 12 | 45086 | 136786 | 32333 | 500953 |
| Triste, puis encourage | `fennec_triste` | 90 | 3,0 | 45 | 43540 | 123874 | 30752 | 786755 |
| Réfléchit | `fennec_reflechit` | 96 | 3,2 | 46 | 44233 | 133108 | 31883 | 855596 |
| Salut | `fennec_salut` | 60 | 2,0 | 17 | 44047 | 132929 | 31070 | 563516 |
| Passage de niveau | `fennec_niveau` | 84 | 2,8 | 45 | 63347 | 141100 | 36713 | 784801 |
| Repos | `herisson_repos` | 108 | 3,6 | 0 | 41773 | 130087 | 31522 | 1028898 |
| Parle | `herisson_parle` | 48 | 1,6 | 28 | 50453 | 133836 | 32815 | 461604 |
| Content | `herisson_content` | 66 | 2,2 | 20 | 43852 | 131677 | 31296 | 606398 |
| Fête | `herisson_fete` | 72 | 2,4 | 28 | 61616 | 135458 | 37158 | 668152 |
| Étonné | `herisson_etonne` | 54 | 1,8 | 12 | 45419 | 136481 | 34625 | 535973 |
| Triste, puis encourage | `herisson_triste` | 90 | 3,0 | 45 | 43854 | 126695 | 33048 | 831835 |
| Réfléchit | `herisson_reflechit` | 96 | 3,2 | 46 | 44547 | 132570 | 34168 | 907471 |
| Salut | `herisson_salut` | 60 | 2,0 | 17 | 44366 | 132451 | 33357 | 578456 |

```text
17 JSON · 30 i/s · 42,4 s · 41448–63347 octets · total 811087 octets
Chrome / lottie-web 5.13.0 · 1272/1272 images à 72 px, 200 px et en SVG
Raccords · 0 différence RGBA à 72 et 200 px · 17/17 GIF décodés et raccordés
17 PNG RGBA · 17 SVG · 17 copies Android identiques · 0 type interdit
```
<!-- fin -->

## Régénérer hors ligne

Exécuter les commandes suivantes depuis la racine du worktree avec Node.js, Google Chrome et la commande `ffmpeg` accessible dans le PATH. Aucune dépendance npm. Le lecteur local lottie-web 5.13.0 et sa licence MIT sont dans [preview/vendor/](preview/vendor/).

```powershell
node art/personnages/src/generer.mjs
node art/personnages/src/exporter.mjs
node art/personnages/src/verifier.mjs --doc
```

- [formes.mjs](src/formes.mjs) traduit les tracés, groupes et interpolations en Bodymovin. [dessin.mjs](src/dessin.mjs) définit les pièces, les expressions et les gestes. [generer.mjs](src/generer.mjs) règle les durées, poses, sauts et mouvements du corps. Il écrit les JSON, les copies Android et [donnees.js](preview/donnees.js), qui permet la lecture locale sans requêtes HTTP. Une ressource Android différente de la précédente génération bloque son remplacement.
- [exporter.mjs](src/exporter.mjs) lance Chrome sans fenêtre et exécute [rendu.js](src/rendu.js) sur les fichiers JSON. La variable `CHROME` peut indiquer un autre chemin vers le navigateur. Le profil temporaire est créé puis supprimé sous `art/personnages/`. Dans le conteneur Windows isolé de cette génération, le lancement standard du processus graphique échouait. L’option `--conteneur` désactive le bac à sable interne de Chrome pour rendre uniquement ces fichiers locaux dans cet environnement isolé. Conserver le lancement standard sur un poste normal.
- Pour travailler une pose, ajouter par exemple `--rapide --nom=fennec_salut` à la commande d’export. Cet essai ne produit ni GIF ni rapport complet. Relancer ensuite l’export intégral.
- [verifier.mjs](src/verifier.mjs) vérifie les fichiers sur disque et les empreintes des JSON du [rapport Chrome](preview/controles.json). Sans `--doc`, il contrôle également que ce tableau est à jour.

## Portée des tests

Chrome rend chaque image sur deux canevas, compte les pixels visibles et compare exactement les canaux RGBA du début et de la fin. Le script contrôle aussi les tracés du moteur SVG à chaque image. Dans le rapport, `marge` indique la plus petite distance au bord à 200 px, `delta` et `delta72` le nombre de canaux différents au raccord. FFmpeg décode les GIF et compare les empreintes RGBA des deux extrémités.

Le contrôle de compatibilité se limite à la structure des JSON. Seuls les calques de formes 2D et les groupes, transformations, ellipses, tracés, aplats et contours sont admis. Aucun texte, image, effet, masque, expression ou fusion de tracés. Lottie Android 6.6.2 n’a pas été exécuté. Aucun essai dans l’application, sur émulateur ou téléphone. Aucun branchement Kotlin ou web, aucun changement de la mascotte existante dans le code.
