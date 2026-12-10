# Arabe à la maison en appli Android native : rapport de la nuit du 10/12/2026

## En bref

- **L'appli native existe et tourne.** Elle reprend tout ce que font les enfants dans la version web : profils, parcours et étapes, mots, XP, série, cœurs, espace parent avec code, voix, import des fichiers de la version web et synchro avec le compte famille Google (Firebase). Elle ajoute les quêtes du jour, des badges, le niveau du fennec, « Mes erreurs », un calendrier de série et des rappels doux.
- **APK de test :** `C:\Github\arabe-maison-natif\android\app\build\outputs\apk\debug\app-debug.apk` (environ 25 Mo). Construit, installé et essayé sur un émulateur Android 14 : voir « Comment l'essayer ».
- **Tests :** 203 tests automatiques passent (JVM et Robolectric), plus 7 tests sur émulateur Android contre l'émulateur Firebase. Les plus importants comparent l'appli native au vrai code de la version web : 400 scénarios de synchro, 889 textes arabes, 3 301 cas de prononciation, les 81 identifiants d'étapes du parcours.
- **La version en ligne n'a pas bougé.** Rien n'a été poussé sur `main` ; GitHub Pages, Cloudflare et les règles Firestore n'ont pas été touchés ; aucune écriture n'a été faite sur le vrai projet Firebase. Tout est sur la branche `android-natif` (poussée).
- **Bug trouvé dans la version en ligne** : deux onglets ou deux appareils ouverts sur le même profil se renvoient le document sans fin, ce qui peut épuiser le quota gratuit d'écritures Firestore. Le correctif est prêt et prouvé sur la branche `pwa-boucle-coeurs`, **non fusionné** : à relire avant de le mettre en ligne (plan, étape 3).
- **Avant de la donner à une famille, il te reste deux choses à faire** : enregistrer l'appli Android dans la console Firebase pour activer la connexion Google (15 minutes, détail plus bas) et faire une copie de Firestore avant la première vraie connexion. Rien n'a été installé sur les appareils des enfants et rien n'a été publié sur un store.

## Comment l'essayer

1. Sur ton téléphone à toi (pas celui des enfants), active « Sources inconnues » pour l'outil qui ouvrira le fichier, ou branche-le en USB avec le débogage activé.
2. Installe : `adb install -r C:\Github\arabe-maison-natif\android\app\build\outputs\apk\debug\app-debug.apk`, ou copie le fichier sur le téléphone et ouvre-le.
3. Sans configuration Firebase, l'appli marche en local : crée un profil, fais une étape, ouvre l'espace parent (il demande de choisir un code au premier passage). L'onglet Compte dit clairement que la connexion Google n'est pas encore activée.
4. Pour reprendre un enfant de la version web sans compte : dans la version web, espace parent › Enfants › Exporter ; dans l'appli native, espace parent › Enfants › Importer. Les profils sont fusionnés, une copie est faite avant, rien n'est écrasé.
5. Pour reconstruire : `cd C:\Github\arabe-maison-natif\android` puis `./gradlew assembleDebug` (JDK 17, SDK Android dans `C:\Android\sdk`). Tests : `./gradlew testDebugUnitTest`. Tests sur émulateur (Firebase local, jamais le vrai projet) : `bash tools/sync/run-emulator-tests.sh` avec un émulateur Android allumé.

## Ce qui marche, et comment c'est vérifié

| Fonction | Vérification |
|---|---|
| Lecture des données existantes : formats locaux de la PWA v1 (première version), v2 (synchro GitHub), v3 (compte Firebase), champs inconnus, lignes illisibles | Fichiers témoins construits d'après le code de chaque version ; ils se relisent sans perte. Une ligne illisible est mise en quarantaine, jamais effacée. |
| Parcours : mêmes étapes, même ordre, mêmes identifiants | Les 81 identifiants d'étapes sont comparés à ceux que calcule le code JS ; aucun identifiant de `content.json` n'a été renommé (test des identifiants permanents). Une étape faite ne redevient jamais à faire, même si le contenu change. |
| Leçons : 14 types d'exercices (nouveau mot, QCM dans les deux sens, écoute, lecture, paires, ordre des mots, tunisien ↔ standard, dialogue, prononciation…) | Test différentiel contre le code JS : 889 textes (voyelles, normalisation) et 3 301 cas de comparaison de prononciation donnent le même résultat. Tests Robolectric des écrans. Leçon complète jouée sur l'émulateur : bonnes et mauvaises réponses, cœurs, reprise des erreurs, boutons « je ne peux pas écouter / parler maintenant ». |
| XP, série, gel de série, jours de repos, cœurs (un revient toutes les 30 min), mots (force 0 à 5) | Portage ligne à ligne de `store.js`, avec tests. Sur l'émulateur : 10 XP, série 1, mots à jour après la leçon. |
| Espace parent : code (haché comme la PWA, donc le même code marche des deux côtés), carnet, enfants (renommer, remplir les cœurs, jour de repos, exporter, remettre à zéro, supprimer), réglages, compte, copies de sauvegarde | Tests Robolectric ; sur l'émulateur : mauvais code refusé, bon code accepté, copie « avant import » créée. |
| Copies de sauvegarde automatiques (une par jour, avant chaque import, remise à zéro, suppression, déconnexion) et restauration qui fusionne au lieu d'écraser | Tests du dépôt Room ; restauration après suppression ou remise à zéro venue d'un autre appareil prouvée sans double comptage. |
| Import d'un fichier de la version web | Sur l'émulateur : fichier d'Ines (45 XP, 3 étapes, 3 mots) importé, retrouvé tel quel, toujours là après un arrêt forcé de l'appli. |
| Synchro avec le compte famille (même protocole que la PWA : compteurs par appareil, unions, remises à zéro, suppressions) | 400 scénarios rejoués à la fois dans le vrai code `js/cloud.js` / `js/store.js` et dans l'appli native : 0 écart (en cassant exprès une règle de fusion, le test trouve 56 écarts). 150 histoires aléatoires à 3 appareils natifs + 1 PWA, avec coupures réseau : aucun compteur ne baisse, chacun finit avec exactement ses XP, plus aucune écriture après convergence. Sur émulateur Android + émulateur Firebase avec les vraies règles `firestore.rules` : deux appareils, 16 transactions concurrentes sans perte, une autre famille refusée, et un croisement avec la vraie PWA (son code tel quel crée le compte, l'appli native le rejoint, la PWA vérifie que rien n'a baissé). |
| Déconnexion sûre | Avec des progrès non envoyés, l'appli demande confirmation et n'efface rien ; une déconnexion forcée garde une copie qui se restaure sans double comptage. |
| Contenu du cours | Copie embarquée de `content.json` (identique à la production), puis mise à jour depuis `wael3rd.github.io/arabe-maison/content.json`, refusée si un identifiant d'unité ou de mot a disparu. |
| Voix | Synthèse vocale Android (voix arabe de l'appareil, lecture lente), micro par la reconnaissance vocale Android. Sur l'émulateur il n'y a pas de voix arabe installée : l'appli le dit et explique comment l'ajouter. À essayer sur un vrai téléphone. |
| Rappels doux | Notification discrète à l'heure choisie par le parent, aucune si un enfant a déjà joué ce jour-là, annonce des séances mardi, jeudi, samedi ; reprogrammés après redémarrage du téléphone. 10 tests. |
| Accessibilité | Taille du texte, animations réduites, sons et vibrations débrayables, descriptions pour TalkBack sur les éléments principaux. |

## Relecture indépendante et corrections de la nuit

Une relecture séparée (un autre agent, qui n'avait pas mes conclusions) a cherché tous les chemins par lesquels une famille pourrait perdre de la progression avec l'appli native, seule ou à côté de la version web. Elle en a trouvé 12 et les a reproduits dans un test-sonde. Tous les points graves sont corrigés, chacun avec un test qui échouait avant la correction :

| Risque trouvé | Correction |
|---|---|
| Un appareil hors ligne perdait ses progrès non envoyés si, ailleurs, le compte remettait le profil à zéro ou le supprimait | Copie de sauvegarde avant ; un profil supprimé ailleurs mais qui a des progrès non envoyés est gardé sous un nouvel identifiant ; après une remise à zéro venue du compte, les gains de l'appareil sont refusionnés par-dessus (par maximum, donc sans double comptage) |
| Le jumelage par prénom à la première connexion changeait l'identifiant du profil pendant une leçon : les réponses suivantes étaient perdues | Table « ancien → nouvel identifiant » consultée à chaque écriture ; une écriture sur un profil introuvable n'est plus jamais silencieuse |
| Transfert de téléphone à téléphone : deux appareils avec le même identifiant, XP fusionnés par maximum (150 au lieu de 180) | Sauvegarde et transfert Android exclus ; marqueur d'installation : une base copiée prend un nouvel identifiant sans changer les totaux. Vérifié aussi sur l'émulateur en mettant à jour une installation existante (Adam garde ses 15 XP) |
| Réimporter le fichier d'un profil doublait ses XP (y compris dans la version web) | L'export range le compteur sous l'identifiant de l'appareil ; vérifié avec le vrai code de la version web : 100 XP restent 100 |
| Copies et exports sans compte : restaurer sous un autre compte y envoyait les enfants | Chaque copie et chaque export complet portent le compte ; confirmation demandée sinon |
| La rotation des copies pouvait effacer la seule copie de progrès non envoyés | Ces copies sont protégées jusqu'à leur restauration ou une suppression explicite du parent |
| Code parent créé avant le 24/10 effacé du compte | Adopté par l'appareil ; jamais de code vide écrit par-dessus |
| Champs inconnus : une valeur locale périmée écrasait celle du compte | En synchro, la valeur du compte l'emporte |
| Document du compte illisible écrasé | Mis en quarantaine, jamais réécrit ni supprimé |
| Liste de suppressions vide pouvant remplacer celle du compte | Plus jamais envoyée vide |
| Désinstaller sans compte fait tout perdre | Rappel dans l'espace parent, avec la date du dernier export |
| Horloge d'un appareil en avance | Même comportement que la version web, risque faible : non changé |

Ce qui reste, en connaissance de cause :

- **Fichier de la version web importé, puis version web connectée plus tard au même compte** : les XP de ces profils sont comptés deux fois (total gonflé, rien de perdu). L'avertissement d'import le dit ; la vraie correction est d'ajouter l'identifiant d'appareil dans l'export de la version web (voir le plan).
- **Suppression ou remise à zéro faite pendant qu'un enfant joue sur un autre appareil** dont les dernières réponses ne sont pas encore parties : l'opération revient en partie (le profil réapparaît, ou les XP de cet appareil reviennent). Il suffit de la refaire. C'est le prix de « jamais de perte ».
- **Première mise à jour** : chaque appareil prend une fois un nouvel identifiant (une clé de plus dans le compte, ni perte ni double).
- **Changement de téléphone sans compte** : le transfert Android n'emporte plus la progression (c'était déjà le cas sous Android 11 et moins). Il faut se connecter ou exporter puis importer ; le rappel de l'espace parent le dit. Réversible si tu préfères l'inverse : le marqueur d'installation protège déjà d'une base copiée.

L'essai sur l'émulateur a aussi fait corriger quatre défauts d'affichage : prénom coupé dans l'en-tête, texte des séances rogné, cartes des « paires » qui remontaient sous le doigt après une paire trouvée, deux flammes à la fin de la leçon.


## Ce qui manque

- **La connexion Google n'est pas encore active** : elle ne peut l'être qu'après l'enregistrement de l'appli dans la console Firebase (voir plus bas). Elle a été testée uniquement sur l'émulateur Firebase, comme la règle l'exige.
- **Pas d'éditeur de contenu ni de publication GitHub** dans l'appli native : c'est l'outil de papa, il reste dans la version web.
- **Pas de Rive** : il n'existe pas encore de personnage Rive à brancher. Les animations sont des Lottie faites maison, le fennec est dessiné en Compose (repris de la version web).
- **Pas de version signée pour le Play Store** : seulement l'APK debug.
- **Pas essayé sur un vrai téléphone** (règle de la nuit) : voix arabe, micro, notifications et taille d'écran sont à vérifier sur le tien.
- **L'heure de la dernière synchro** n'est pas gardée d'un lancement à l'autre, et les messages de l'onglet Compte sont à revoir après le premier essai réel avec un vrai compte.
- **Le rattrapage de série** (rattraper un jour manqué) de la liste Duolingo n'est pas fait.

## Les choix faits cette nuit

| Choix | Pourquoi |
|---|---|
| Branche `android-natif`, dossier `android/` du même dépôt | GitHub Pages ne publie que `main` (vérifié : source `main`, `/`). La branche ne touche ni le site ni Cloudflare. Le cours (`content.json`) reste un seul fichier partagé. |
| Kotlin 2.1, Compose (BOM 2024.12.01), Hilt 2.54 + KSP, Room 2.6.1, coroutines, Lottie 6.6, Firebase BOM 33.7, AGP 8.7.3, Gradle 8.11.1, Android 8 minimum, cible Android 15 | La pile de la référence (Kotlin, Compose, Hilt, Room, coroutines, Lottie). Des versions stables plutôt que les toutes dernières : moins de surprises pour une première version. |
| Rive pas branché | Un fichier `.riv` se fabrique dans l'éditeur Rive : il n'y a pas encore de personnage Rive. Rive viendra avec les personnages. |
| Un seul module `app` | Un développeur, une famille : le découpage en modules de la référence ne sert pas ici. Les paquets séparent quand même domaine, données, synchro et écrans. |
| Même protocole de synchro que la PWA, porté à l'identique | La PWA reste en ligne et les deux applis écrivent sur les mêmes comptes. Le format Firestore (`familles/{uid}`, `profils/{id}` avec le champ `p`) et la fusion sont repris tels quels et prouvés contre le code JS. Deux écarts voulus, plus sûrs : l'appli native n'écrit un profil que si le compte y gagne (évite une boucle de réécritures, voir plus bas), et elle garde les champs qu'elle ne connaît pas. |
| Aucun nouveau champ dans les profils | Une version de la PWA qui ne connaît pas un champ peut l'effacer en réécrivant. Les nouveautés (quêtes, badges, niveau du fennec) sont calculées à partir des données existantes, sans rien stocker de nouveau. |
| Pas d'éditeur de contenu dans l'appli native | Outil de papa, déjà dans la PWA. |
| Firebase initialisé à la main, sans `google-services.json` | L'appli Android n'est pas encore enregistrée dans la console Firebase. La configuration web (publique) sert en attendant ; l'identifiant client Google se donne au build. Sans lui, la connexion est désactivée avec un message clair, et l'appli marche en local. |
| Tests de synchro sur l'émulateur Firebase, projet `demo-arabe-maison` | Le préfixe `demo-` interdit tout accès au vrai projet : aucune écriture possible sur les comptes réels. |
| Sauvegarde et transfert Android exclus, identifiant d'appareil propre à chaque installation | Deux téléphones ne doivent jamais partager le même identifiant d'appareil, sinon leurs XP se fusionnent par maximum au lieu de s'additionner. La progression passe d'un téléphone à l'autre par le compte Google ou par un fichier exporté. |

## Activer la connexion Google (à faire par toi)

1. Console Firebase, projet `arabe-maison` › Paramètres du projet › Ajouter une appli › Android. Nom du paquet : `io.github.wael3rd.arabemaison`. SHA-1 de la clé debug de ce PC : `E0:67:C8:2B:80:7B:D7:A5:43:08:D4:39:83:23:6B:7B:7A:C9:44:B7` (SHA-256 : `CC:A9:71:8E:19:A7:C8:0A:2E:61:02:C1:46:CB:8E:5D:28:26:9A:32:22:C8:F5:9C:30:67:91:6B:B3:3E:A1:41`). Plus tard, ajoute aussi l'empreinte de la clé de signature Play.
2. Récupère l'identifiant client **Web** (Authentication › Méthode de connexion › Google › Configuration du SDK Web). Ajoute dans `C:\Users\Wael\.gradle\gradle.properties` la ligne `arabe.googleWebClientId=…apps.googleusercontent.com`, puis reconstruis.
3. Vérifie les restrictions de la clé API web dans Google Cloud › Identifiants : si elle n'accepte que le site github.io, l'appli Android sera refusée. Le plus propre : reprendre la clé et l'`appId` de l'appli Android que tu viens d'enregistrer, dans les lignes `buildConfigField` de `android/app/build.gradle.kts`.
4. Fais une copie de Firestore avant le premier vrai essai (voir le plan ci-dessous, étape 1).

## Plan pour faire passer les familles sans perte ni coupure

Principe : **la version web ne s'arrête jamais.** Les deux applis lisent et écrivent le même compte, avec la même fusion ; une famille peut utiliser les deux en même temps, et revenir à la version web à tout moment sans rien perdre (désinstaller l'appli native ne touche pas au compte).

1. **Copie de sécurité.** Avant toute connexion réelle, exporter la collection `familles` (export Firestore de la console, ou petit script en lecture seule avec un compte de service). C'est le point de comparaison « avant / après ».
2. **Essai sur un compte de test.** Créer un compte Google de test, le connecter dans la version web, y faire quelques étapes, puis se connecter avec dans l'appli native sur ton téléphone. Vérifier que les XP, la série, les étapes et les mots sont identiques des deux côtés, puis jouer dans les deux et revérifier.
3. **Corriger d'abord un bug de la version web en ligne (prêt, à relire).** Deux exemplaires de la version web ouverts sur le même profil (deux onglets, ou deux appareils) se renvoient le document sans fin, dès l'ouverture : avec l'écoute en direct, cela peut épuiser le quota gratuit d'écritures Firestore (50 000 par jour). Trois causes, reproduites avec le code en ligne : l'ordre des clés dans le texte comparé, les cœurs à `hmt` égal, une case décochée. Le correctif est sur la branche **`pwa-boucle-coeurs`** (poussée, **pas fusionnée**) : `js/cloud.js` +15/−1, la fusion des progrès ne change pas.
   - Preuves (`node tools/tests/…` depuis cette branche) : 2 et 3 versions web ensemble bouclaient, elles s'arrêtent après 2 ou 3 écritures ; 3 000 scénarios aléatoires donnent exactement la même fusion qu'avant pour tous les champs de progression ; même résultat avec le vrai SDK Firebase sur l'émulateur `demo-arabe-maison`.
   - Mise en ligne : relire `897afdf` (correctif et tests) et `1b116a7` (service worker `arabe-v14`, à part car il touche au déploiement), puis fusionner dans `main`. Un onglet resté ouvert garde l'ancien code jusqu'à ce qu'on le recharge : demander aux familles de fermer et rouvrir. Une ancienne version avec une nouvelle ne boucle plus ; deux anciennes, si.
   - Côté appli native, rien à faire pour éviter la boucle : elle n'écrit que si le compte y gagne. Après la fusion, régénérer les scénarios (`node android/tools/sync/pwa-harness.mjs`) et reprendre dans `SyncMerge` la même règle des cœurs à `hmt` égal (le plus avancé l'emporte), pour que les deux applis affichent le même nombre de cœurs.
   - Plus tard, sur une autre branche : identifiant d'appareil dans le fichier exporté par la version web (évite le double comptage « fichier importé puis compte connecté ») et conservation des champs inconnus des profils (faille 10).
4. **Ta famille d'abord.** Les enfants gardent la version web ; tu installes l'appli native sur ton téléphone, tu te connectes avec le compte famille, puis tu compares avec la copie de l'étape 1 : aucun compteur ne doit baisser.
5. **Familles qui ont un compte Google dans la version web** : installer l'appli native et se connecter avec le même compte. La progression arrive toute seule. **Ne pas importer de fichier** en plus (les XP seraient comptés deux fois : pas de perte, mais un total gonflé).
6. **Familles sans compte** (progression seulement dans le navigateur) : le plus sûr est de connecter d'abord la version web à un compte Google, puis l'appli native au même compte. Sinon, exporter chaque enfant depuis la version web et l'importer dans l'appli native ; dans ce cas, ne pas connecter ensuite la version web au même compte avec les mêmes profils.
7. **Diffusion** : piste de test interne du Play Store (clé de signature Play, son empreinte ajoutée dans Firebase, fiche « sécurité des données », règles Google Play pour les applis destinées aux enfants), puis test fermé, puis production. La version web reste en ligne ; un simple lien vers le Play Store pourra y être ajouté plus tard.
8. **Retour en arrière** à toute étape : désinstaller l'appli native. Le compte et la version web continuent comme avant.

## Ce que j'ai ajouté en regardant Duolingo

Comparaison complète (40 fonctions, sources) dans `docs/duolingo-ux-ecarts.md`. Rien n'a été copié : ni code, ni images, ni textes, ni noms, ni personnages. Le Top 10 retenu pour tes enfants, et ce qui est fait :

| Idée | État |
|---|---|
| 1. Jours de repos posés par papa, la série est protégée | Fait (rattrapage d'un jour manqué : pas fait) |
| 2. Sons et vibrations de réponse, débrayables | Fait |
| 3. « Mes erreurs » et 2 mots faibles glissés dans chaque leçon | Fait |
| 4. « Je ne peux pas écouter / parler maintenant » | Fait, vérifié sur l'émulateur |
| 5. Lecture lente et appui long sur un mot pour voir le sens | Fait |
| 6. Calendrier de série et jalons doux | Fait (onglet Profil) |
| 7. Quêtes du jour, sans punition | Fait (3 quêtes par jour, liées aux séances) |
| 8. Taille du texte, animations réduites | Fait |
| 9. Badges d'apprentissage et niveau du fennec | Fait (15 badges, le fennec monte avec les mots bien connus) |
| 10. Rappel doux local réglé par papa | Fait |

## Ce qui a été touché, et ce qui ne l'a pas été

- **Pas touché :** `main` (toujours `62d762f` sur GitHub, vérifié en fin de nuit), GitHub Pages, Cloudflare, les règles Firestore en ligne, le vrai projet Firebase, les appareils des enfants, les stores. Ton dossier `C:\Github\arabe-maison` (branche `main`, avec `docs/playbook-pro.md` non commité) est resté tel quel ; une copie de ce rapport y est posée, non commitée.
- **Créé :** la branche `android-natif` et la branche `pwa-boucle-coeurs` (poussées sur GitHub, aucune fusionnée), le dossier de travail `C:\Github\arabe-maison-natif`, et des dossiers de travail `C:\Github\an-*` (un par chantier, supprimables avec `git worktree remove`).
- **Installé hors du dépôt, supprimable :** `C:\Dev\firebase-tools` (émulateur Firebase pour les tests) et `C:\Dev\jdk21-extract` (JDK 21, environ 300 Mo, exigé par l'émulateur Firebase).
- **Réglage git :** le dépôt n'avait pas d'identité de commit ; j'ai mis `Wael3rd <wael3rd@users.noreply.github.com>` dans la configuration du dépôt seulement.

## Où est quoi

- Code de l'appli : `android/app/src/main/java/io/github/wael3rd/arabemaison/` (`domain` : règles du jeu et fusion ; `data` : base Room ; `sync` : Firebase ; `content` : cours ; `audio` ; `reminders` ; `ui` : écrans).
- Tests : `android/app/src/test/` (JVM et Robolectric) et `android/app/src/androidTest/` (émulateur).
- Outils de comparaison avec la version web : `android/tools/engine/` et `android/tools/sync/` (ils exécutent le vrai code JS).
