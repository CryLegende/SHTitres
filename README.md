<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHTitres

*Titres cosmétiques en dégradés animés, affichés dans le chat et au-dessus du joueur.*

<img src="https://img.shields.io/badge/Paper-26.3-f2a900?style=for-the-badge" alt="Paper 26.3"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale%20%C2%B7%20Lobby-3aa655?style=for-the-badge" alt="SkyHand Opale · Lobby">

</div>

---

## Présentation

Un titre s'affiche devant le pseudo, dans le chat et au-dessus du joueur.

Chaque titre est décrit une seule fois dans `titles.yml` : texte en MiniMessage (dégradés, gras), bords (crochets ou symboles du thème), animation, icône du menu, lignes « comment l'obtenir ». Au chargement, le plugin calcule la version fixe du titre et toutes les images de son animation ; les placeholders ne font ensuite que lire l'image courante, depuis n'importe quel thread (les nametags sont résolus en asynchrone).

Trois animations, appliquées au texte (les bords restent fixes) :

| Type | Effet |
|---|---|
| `wave` | le dégradé défile en boucle d'un bord à l'autre |
| `shine` | un reflet traverse le texte, puis une pause |
| `pulse` | le texte s'éclaire puis revient, comme un battement |

Tous les joueurs qui portent le même titre sont synchronisés. Le chat et les menus montrent la version fixe, le nametag l'animation ; les titres animés le sont aussi dans le menu.

Un titre peut avoir une seconde version, choisie au clic droit dans le menu : bords à la couleur du joueur (`variant: adaptive`), ou autre apparence écrite dans `titles.yml` (couleur ou texte alternatif).

Posséder un titre, c'est avoir sa permission (`tag.<titre>`), donnée par les boxes, les envoys, la boutique ou les événements. Le titre choisi est enregistré en base (table `shtitres_players`) et suit le joueur d'un serveur à l'autre quand les serveurs partagent la base. Un joueur qui perd la permission n'affiche plus le titre ; son choix revient s'il la retrouve.

Utilisé sur : **Opale · Lobby**.

### Sous-menus par groupe

Une catégorie peut être rangée en groupes (section `groups` de `titles.yml`, clé `group` de chaque titre). Elle s'ouvre alors sur le choix du groupe : une icône par groupe, avec le nombre de titres obtenus. Un clic ouvre les titres du groupe ; le bouton retour revient au choix. Avec `unowned: show` (`config.yml`), un titre non possédé est affiché avec sa façon de l'obtenir et marqué « Non obtenu ».

### Menu

Un clic sur le titre porté le retire (avec une seconde version, le clic droit équipe l'autre version). Le bouton d'affichage (entonnoir, `menu.buttons.filter`) passe de tous les titres à seulement ceux du joueur, rangés à la suite sans cases vides ; dans une catégorie rangée par groupes, seuls les groupes où il a un titre restent. Le choix est gardé dans les données du joueur (sur chaque serveur) ; `menu.filter-default` règle l'affichage de départ, et un objet au milieu (`menu.empty-slot`) le dit quand il n'a encore aucun titre à montrer. La fiole d'exp de network (`menu.buttons.bonus`, texte `menu.bonus` de `messages.yml`) rappelle le bonus de chaque cosmétique équipé, comme dans les autres menus de cosmétiques. Les sons du menu se règlent dans `menu.sounds` : `open` à l'ouverture, `page` à chaque changement de page, de groupe ou de catégorie, `select` et `remove` au choix et au retrait d'un titre.

## Placeholders

| Placeholder | Valeur |
|---|---|
| `%shtitres_titre%` | titre du joueur, version fixe (chat, hover) |
| `%shtitres_titre_anime%` | titre du joueur, image courante de l'animation (nametag) |
| `%shtitres_titre_espace%`, `%shtitres_titre_anime_espace%` | les mêmes, suivis d'une espace s'il y a un titre |
| `%shtitres_id%`, `%shtitres_nom%` | identifiant et nom sans couleur du titre |
| `%shtitres_possedes%`, `%shtitres_total%` | titres possédés, titres existants |

Le texte rendu utilise les codes `&` et `&#RRGGBB`. Avec UnlimitedNametags, mettre `%shtitres_titre_anime%` à 2 ticks dans `performance.placeholderUpdateRates`.

## Dépendances

- Obligatoires : une base MariaDB ou MySQL
- Optionnelles : `PlaceholderAPI` (sans lui, les titres ne s'affichent nulle part)

## Commandes

| Commande | Description | Permission |
|---|---|---|
| `/titres [groupe]` | Ouvre le menu des titres ; avec un groupe (`/titres noel`), ouvre directement les titres de ce groupe. | `shtitres.use` |
| `/shtitres set <joueur> <titre> [variant]` | Pose un titre à un joueur. | `shtitres.admin.set` |
| `/shtitres clear <joueur>` | Retire le titre d'un joueur. | `shtitres.admin.clear` |
| `/shtitres info <joueur>` | Titre enregistré d'un joueur. | `shtitres.admin.info` |
| `/shtitres list` | Tous les titres, rendus dans le chat. | `shtitres.admin.list` |
| `/shtitres reload` | Recharge `config.yml`, `titles.yml` et `messages.yml`. Si un fichier est invalide, rien n'est remplacé. La base demande un redémarrage. | `shtitres.admin.reload` |

Alias de `/titres` : `/titre`, `/tags`, `/tag`, `/titres2`, `/titre_speciaux`, `/titre_speciaux2` (`/titre_speciaux` ouvre les titres spéciaux, `/titres2` la deuxième page des titres, `/titre_speciaux2` la deuxième page des titres spéciaux).

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shtitres.use` | Ouvrir le menu des titres avec `/titres`. | `true` |
| `shtitres.admin` | Toutes les sous-commandes de `/shtitres`. | `op` |
| `shtitres.admin.set` | `/shtitres set`. | `op` |
| `shtitres.admin.clear` | `/shtitres clear`. | `op` |
| `shtitres.admin.info` | `/shtitres info`. | `op` |
| `shtitres.admin.list` | `/shtitres list`. | `op` |
| `shtitres.admin.reload` | `/shtitres reload`. | `op` |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHTitres/
├── <a href="src/main/resources/config.yml">config.yml</a>
├── <a href="src/main/resources/titles.yml">titles.yml</a>
└── <a href="src/main/resources/messages.yml">messages.yml</a>
</pre>

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le jar est généré dans `target/`. `src/test/java/.../Export.java` rend tous les titres en JSON hors serveur (aperçu).

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
