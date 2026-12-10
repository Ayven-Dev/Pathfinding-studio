# Pathfinding Studio

Projet personnel sur une méthode de calcul de trajectoire 2D pour un Asset.
Java 21, sans aucune dépendance. Un éditeur Swing permet de poser un départ,
une arrivée et des obstacles sur une grille, puis de lancer et de comparer six
algorithmes de la famille A*. Celui qui est étudié, **Hybrid A\***, ne rend pas
seulement un plus court chemin : il rend une trajectoire qu'un Asset peut voler,
c'est-à-dire qui ne tourne jamais plus serré que son rayon de virage et qui
respecte les headings imposés au départ et à l'arrivée.

## Origine du projet

Le projet vient d'un projet Unity réalisé pendant des études de développement
de jeu vidéo (cours de GP3 à Isart Digital). A\* en vient directement. Les
algorithmes ont ensuite été sortis de Unity et du C# pour tourner en Java, dans
une application autonome. L'adaptation de A\* à un Asset soumis à un rayon de
virage, Hybrid A\*, est la dernière fonctionnalité développée.

## Les six algorithmes

| Algorithme | Ce qu'il cherche | Ce qui le distingue |
| --- | --- | --- |
| A* (4 directions) | cases, 4 voisins | la référence |
| A* (8 directions) | cases, 8 voisins | diagonales, sans couper les coins |
| Theta* | cases, 8 voisins | relie un voisin à son grand-parent s'ils se voient : trajets en lignes droites |
| Jump Point Search | cases, 8 voisins | saute les cases symétriques : même longueur qu'A* 8 directions, en moins d'expansions |
| A* kinetic | case × 8 headings | angle de virage borné à chaque pas |
| **Hybrid A\*** | `(x, y, heading)` continu | arcs de cercle de rayon ≥ R, raccord de Dubins, coût = distance volée |

Tous appliquent la même règle sur la grille : une diagonale n'est permise que
si les deux cases qui l'encadrent sont libres, et la ligne de vue
(`GridWorld.lineOfSight`) contrôle toutes les cases traversées par le segment.

## Architecture

Trois paquets, une seule direction de dépendance : `ui → algorithms → core`.

```
src/main/java/com/pathfinding/
├── Main            ouvre l'éditeur
├── core/           le monde et le contrat
│                   GridWorld, Vec2, Pathfinder, PathRequest, PathResult,
│                   TurnLimit, Benchmark
├── algorithms/     GridSearch : la boucle A* des recherches sur grille, écrite une seule fois
│                   AStar, ThetaStar, JumpPointSearch, AStarKinetic : ce que chacun change
│                   HybridAStar (+ Dubins, DistanceField) : le A* qui rend une trajectoire volable
│                   IndexedMinHeap, Catalog
└── ui/             EditorFrame, GridCanvas, TurningRadiusPanel, ResultsCard,
                    Theme, Widgets

src/test/java/com/pathfinding/
├── TestRunner, TestSupport      exécuteur maison, assertions, oracle de ligne de vue
└── core/, algorithms/           cinq classes de tests, avec leurs oracles (BFS, Dijkstra)
```

Le contrat tient en trois types : un `Pathfinder` reçoit une `PathRequest`
(la grille et les réglages) et rend un `PathResult` (chemin, trajectoire
éventuelle, cases explorées, compteurs, durée).

**Ajouter un algorithme** : écrire une classe `Pathfinder` (ou étendre
`GridSearch` pour une variante de A*), puis ajouter une ligne dans `Catalog`.
L'interface le propose et n'affiche que les réglages qu'il déclare utiliser
(`usesTurnLimit()`, `usesTurningRadius()`).

### Hybrid A*, le A* qui rend une trajectoire volable

`HybridAStar` se lit de haut en bas comme l'explication de l'algorithme.

- **État** : `(x, y, heading)` en coordonnées réelles. Il n'est arrondi (case,
  36 tranches de heading) que pour reconnaître un état déjà visité, ce qui garantit
  la terminaison.
- **Un seul réglage : le rayon de virage** `R`, en cases
  (`PathRequest.turningRadius()`). L'Asset avance toujours, ni marche arrière
  ni virage sur place, et ne tourne jamais plus serré que `R`. Il n'y a ni
  vitesse ni accélération dans le modèle.
- **Mouvements** : à chaque pas de longueur fixe, un arc par braquage, du virage
  de rayon `R` à gauche au virage de rayon `R` à droite en passant par la ligne
  droite. Il y a cinq braquages pour un grand rayon, davantage pour un petit :
  deux braquages voisins ne changent jamais le heading de plus de 20°, sans quoi
  l'Asset ne tiendrait un heading qu'en zigzaguant. Chaque arc est vérifié contre
  les obstacles. La recherche ne
  représente pas de rayon inférieur à 0,4 case.
- **Coût** : la distance volée, plus une légère pénalité de braquage pour
  obtenir des trajectoires lisses.
- **Heuristique** : la plus grande de trois distances : le vol d'oiseau, le
  contournement des obstacles par un champ de distance calculé une fois par
  recherche, la courbe de Dubins quand le heading d'arrivée est imposé. Elle est
  pondérée par 1,3 : la recherche va plus droit au but, sans garantir la
  trajectoire optimale.
- **Départ** : au heading imposé, s'il y en a un. Sinon face à l'arrivée ; si ce
  départ est sans issue, la recherche repart aux headings voisins, de 45° en 45°.
- **Arrivée** : près du but (et de temps en temps plus loin), un **chemin de
  Dubins** (arcs et segments) relie directement l'état courant au but, heading
  d'arrivée compris. C'est lui qui permet les boucles et les demi-tours. Il est
  tenté dès le départ : en terrain dégagé, la réponse est la courbe de Dubins
  elle-même. La recherche garde le raccord le plus court et s'arrête quand plus
  aucun état en attente ne promet mieux. Un état développé à moins de 0,3 case
  de l'arrivée, et à 10° du heading demandé, termine aussi la recherche : c'est le
  repli quand les obstacles empêchent tout raccord. Une arrivée murée est
  reconnue d'emblée, sans lancer la recherche.
- **Résultat** : `PathResult.trajectory()` donne la trajectoire point par point
  (position, heading, courbure), et `explored()` les cases que la recherche a
  survolées, raccord final compris.

## Installer et lancer

Il faut un JDK 21 ou plus récent, par exemple Temurin 21
(<https://adoptium.net>) : son installeur ajoute `java` et `javac` au `PATH`.
Les scripts sont prévus pour Windows.

**Sans IDE.** Décompresser le projet, puis double-cliquer sur `run.bat`, ou
dans un terminal ouvert dans le dossier :

```powershell
.\run.bat
```

Le script compile le code puis ouvre l'application.

**Avec IntelliJ IDEA.**

1. *File > Open*, choisir le dossier du projet (celui qui contient `pom.xml`),
   puis *Trust Project*. IntelliJ reconnaît un projet Maven et le charge.
2. Si aucun JDK n'est configuré : *File > Project Structure > Project > SDK >
   Add SDK > Download JDK*, version 21.
3. Ouvrir `src/main/java/com/pathfinding/Main.java` et cliquer sur la flèche
   verte en face de `main`.

Avec Maven (3.9+), si vous l'avez : `mvn -q package` puis
`java -jar target/pathfinding-studio.jar`.

## Tests

```powershell
.\run-tests.bat
```

Dans IntelliJ : ouvrir `src/test/java/com/pathfinding/TestRunner.java` et
lancer son `main`.

55 tests sans framework : des classes `*Test` aux méthodes `test…()`, lancées
par `com.pathfinding.TestRunner` (code de sortie non nul en cas d'échec). Ils
comparent chaque algorithme à un oracle naïf (BFS, Dijkstra) sur des grilles
aléatoires, contrôlent que les cases explorées sont exactement celles que la
théorie d'A* annonce, et vérifient que les trajectoires Hybrid A* sont volables :
jamais de virage plus serré que le rayon demandé, heading qui suit l'arc, aucune
collision, but et headings imposés atteints. `mvn test` lance les mêmes classes.

## Utilisation

1. Choisir un mode d'édition (Départ, Arrivée, Obstacle, Effacer) et dessiner
   sur la grille au clic-glissé.
2. Choisir un algorithme, régler au besoin la limite de virage (A* kinetic) ou
   le rayon de virage et les headings imposés (Hybrid A*), puis **Lancer**.
   « Afficher les cases parcourues » montre ce que la recherche a exploré.
3. **Rejouer la recherche** (section « Pas à pas ») montre la recherche se
   dérouler : les cases apparaissent dans l'ordre où l'algorithme les a
   visitées, puis le trajet. Le curseur permet de s'arrêter sur une étape.
4. **Benchmark tous** lance les six algorithmes sur la même scène, autant de
   fois que l'indique le champ **Runs** (de 1 à 1 000 ; le premier passage, qui
   échauffe la JVM, est écarté), et affiche le rapport comparatif dans la carte
   **Résultats**. Pour le récupérer : cliquer dans le texte, Ctrl+A puis Ctrl+C,
   et coller où l'on veut.

Une trajectoire de vol est tracée en bleu, avec une flèche pour chaque heading
imposé. Un heading se saisit en degrés, comme sur un compas : 0° vers le nord
(le haut de la grille), 90° vers l'est.

Les panneaux se redimensionnent : faire glisser la poignée entre la grille et la
barre latérale, ou celle entre les réglages et la carte de résultats (pour lire
le tableau du benchmark en entier, par exemple).

## Quel algorithme choisir

- Trajectoire volable (rayon de virage, headings imposés) : **Hybrid A\***.
- Virages bornés, modèle simple : A* kinetic avec un angle de 45°.
- Plus court chemin géométrique : Theta*.
- Recherche la plus rapide sur grille dégagée : Jump Point Search.

## Annexe : ressources

- **Cadre du projet** : cours de GP3 à Isart Digital.
- **A\*** : Hart, Nilsson, Raphael, « A Formal Basis for the Heuristic
  Determination of Minimum Cost Paths », 1968.
  <https://doi.org/10.1109/TSSC.1968.300136>
- **Theta\*** : Daniel, Nash, Koenig, Felner, « Theta\*: Any-Angle Path
  Planning on Grids », 2010. <https://doi.org/10.1613/jair.2994>
- **Jump Point Search** : Harabor, Grastien, « Online Graph Pruning for
  Pathfinding on Grid Maps », 2011. <https://doi.org/10.1609/aaai.v25i1.7994>
- **Hybrid A\*** : Dolgov, Thrun, Montemerlo, Diebel, « Practical Search
  Techniques in Path Planning for Autonomous Driving », 2008.
  <https://ai.stanford.edu/~ddolgov/dolgov08gppSTAIR.html>
- **Chemins de Dubins** : Dubins, « On Curves of Minimal Length with a
  Constraint on Average Curvature… », 1957. <https://doi.org/10.2307/2372560>
- **Un livre** : LaValle, *Planning Algorithms*, 2006, en lecture libre.
  <https://lavalle.pl/planning/>
- **Pour commencer** : Red Blob Games, « Introduction to the A\* Algorithm ».
  <https://www.redblobgames.com/pathfinding/a-star/introduction.html>
