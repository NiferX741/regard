# Regard

Plugin Paper **26.3** pour un seul mob : l'observateur. Il choisit un joueur au hasard, apparaît loin de lui, hors de son champ de vision, et le fixe sans bouger. Il n'attaque pas et ne se téléporte pas.

Ce n'est pas un Enderman. Le modèle fait près de trois blocs, la tête est trop grande et penchée, un bras descend plus bas que l'autre, et un second visage est collé derrière le crâne. La nuit, le corps tombe dans le noir. Seuls les yeux restent allumés. Quand il crie, la bouche s'ouvre.

Cette apparence est dans un resource pack. Le plugin le sert tout seul et le propose à la connexion. Sans le pack, la silhouette est illisible.

## Ce qu'il fait

- Une tentative toutes les 45 secondes. La plupart échouent. La nuit (et l'orage, le Nether, l'End) il se montre plus souvent que le jour.
- Il se place entre 28 et 52 blocs, de préférence sur le côté ou derrière, sur un sol dégagé, avec une ligne de vue.
- Il reste planté et tourne la tête pour garder le joueur dans les yeux.
- Un coup d'œil joue le son de regard. Il ne part pas.
- Soutenir le regard environ une seconde le fait crier, puis disparaître. L'écran s'assombrit un court instant.
- S'approcher à moins de 14 blocs produit la même fin.
- Si personne ne le remarque, il s'efface au bout de 18 à 45 secondes.
- Le même joueur n'est pas repris avant trois minutes. `/regard spawn` ignore ce délai.

Survie et aventure seulement. Les joueurs en créatif, en spectateur, ou avec la permission `regard.exempt`, ne sont pas choisis. Un staff invisible (metadata `vanished`) non plus.

## Prérequis

- Paper **26.3**
- Java **25** (le serveur comme la compilation)

## Compiler

```bash
./gradlew build
```

Le premier lancement télécharge Gradle et un JDK 25. Le jar est `build/libs/regard-1.1.0.jar`.

Les tests couvrent le calcul du regard (yaw, cône, placement derrière le joueur) :

```bash
./gradlew test
```

## Installer

Copier le jar dans `plugins/` d'un serveur Paper 26.3, puis redémarrer. La config est créée dans `plugins/Regard/config.yml`. Le pack est écrit dans `plugins/Regard/regard.zip` et servi sur le port **8167**.

Le client le télécharge depuis la même adresse que celle utilisée pour rejoindre le serveur, avec ce port. En local, ça donne `http://127.0.0.1:8167/regard.zip`. Si les joueurs passent par un domaine, ouvre le port, ou mets l'URL complète dans `appearance.public-url`. `/regard pack` renvoie la demande. Le joueur doit accepter le pack une fois. `appearance.required: true` le rend obligatoire.

Pour le voir tout de suite, en jeu, en op :

```
/regard spawn
```

Le message dit de quel côté il se tient, sans donner les coordonnées. Pour viser quelqu'un d'autre :

```
/regard spawn Notch
```

## Commandes

Permission `regard.admin` (op par défaut).

| Commande | Effet |
| --- | --- |
| `/regard spawn [joueur]` | Le fait apparaître maintenant, même en créatif, même de jour. |
| `/regard status` | Qui est fixé, à quelle distance, depuis combien de temps. |
| `/regard clear` | Le renvoie. |
| `/regard toggle` | Met les apparitions naturelles en pause jusqu'au prochain reload. |
| `/regard reload` | Relit `config.yml`. |
| `/regard pack` | Renvoie la demande de resource pack. |

`regard.exempt` retire un joueur de la liste des cibles.

## Config

Tout est dans `plugins/Regard/config.yml`. Les textes utilisent [MiniMessage](https://docs.advntr.dev/minimessage/format.html). Une chaîne vide n'affiche rien.

`spawn-actionbar` est chuchoté à la cible deux secondes après l'apparition. Par défaut il est vide, pour ne pas annoncer la chose. `seen-actionbar` s'affiche seulement si le joueur a soutenu le regard.

`worlds` vide signifie tous les mondes. `night-only: true` le réserve à la nuit, à l'orage, au Nether et à l'End.

`scale: 1.0` est la taille prévue du modèle. Au-dessus de 1.1, la tête peut traverser un plafond bas. `appearance.port` est le port HTTP du pack. Le fichier peut aussi être installé à la main depuis `plugins/Regard/regard.zip`.

Pour refaire la texture et les deux modèles (calme, et cri) :

```bash
python3 tools/paint_observateur.py
```
