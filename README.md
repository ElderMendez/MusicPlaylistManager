# Music Playlist Manager

A console music library and playlist manager written in Java for the CSC 223 GenAI Project.
It has a song library, playlists, and a simulated player with Next, Previous, and an Up Next queue.
Every data structure is implemented from scratch.

![High-level design](docs/design.png)

## Data structures used

| Structure | File | Used for |
|---|---|---|
| Doubly linked list | `src/ds/DoublyLinkedList.java` | Playlists (insert, remove, move, reverse) and the songs for each artist |
| Queue | `src/ds/LinkedQueue.java` | "Up Next" queue (FIFO) |
| Stack | `src/ds/LinkedStack.java` | Previous/Next history (LIFO), like a browser's Back/Forward |
| Hash table | `src/ds/HashTable.java` | Song by ID, songs by artist, playlist by name (O(1) average) |
| Binary search tree | `src/ds/SongBST.java` | A–Z song list (in-order traversal) and title prefix search |

See [`docs/PROJECT_IDEA.md`](docs/PROJECT_IDEA.md) for the full project description.

## How to run

You need a **JDK 17 or newer** (check with `java -version`).

**macOS / Linux / Git Bash**
```sh
./run.sh
```

**Windows (Command Prompt)**
```bat
run.bat
```

**Or by hand**
```sh
javac -d out $(find src -name "*.java")
java -cp out app.Main
```

The program loads `data/library.csv` (24 sample songs) and `data/playlists.csv` (two sample playlists).
Changes are saved back to those files when you choose **Save** or **Save and exit**.
To use a different data folder, pass it as an argument: `java -cp out app.Main myData`.

## Running the tests

```sh
./test.sh
```
This compiles everything and runs `test/TestRunner.java`, which checks each data structure, the library, the playlists, the player logic, and saving and loading. It should print `71 passed, 0 failed`.

## Features

- **Library:** list all songs A–Z, search by title prefix, list songs by artist, list artists, add and delete songs, play a song right away, or add it to Up Next
- **Playlists:** create, rename, and delete playlists; add songs by ID or by searching; remove, move, shuffle (Fisher–Yates), and reverse
- **Player:** play a playlist from any position, Next and Previous, view and clear the Up Next queue, view recently played songs, repeat on/off
- **Stats:** song, artist, and playlist counts, total length, hash table size, and BST height compared to a balanced tree
- **Saving:** CSV files that handle commas and quotes in titles; bad lines are skipped with a warning instead of crashing the program

## Project structure

```
src/
  ds/      DoublyLinkedList, LinkedQueue, LinkedStack, HashTable, SongBST
  model/   Song, Playlist
  app/     Main (menus), MusicLibrary, Player, Storage
test/      TestRunner (no external libraries needed)
data/      library.csv, playlists.csv (sample data)
docs/      PROJECT_IDEA.md, design.svg, design.png
```

## Built with GenAI

This project was built with help from Claude (Anthropic). Links to the AI conversations are listed in the submission.
