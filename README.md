# Music Playlist Manager

A music library and playlist manager written in Java for the CSC 223 GenAI Project.
It has a song library, playlists, and a player with Next, Previous, and an Up Next queue.
It comes in two versions: a **window app** (Swing) and a **console app** (text menus). Both use the same code underneath.
Every data structure is implemented from scratch.

**Optional Spotify mode:** connect a Spotify Premium account, and Play/Next/Previous control real playback
in your Spotify app. You can also import your Spotify playlists and search Spotify for songs.
Without Spotify, everything still works and playback is simulated.

![Screenshot of the window version](docs/screenshot.png)

![High-level design](docs/design.png)

## Data structures used

| Structure | File | Used for |
|---|---|---|
| Doubly linked list | `src/ds/DoublyLinkedList.java` | Playlists (insert, remove, move, reverse) and the songs for each artist |
| Queue | `src/ds/LinkedQueue.java` | "Up Next" queue (FIFO) |
| Stack | `src/ds/LinkedStack.java` | Previous/Next history (LIFO), like a browser's Back/Forward, and **Undo/Redo** (`src/app/UndoManager.java`) |
| Hash table | `src/ds/HashTable.java` | Song by ID, songs by artist, songs by genre, playlist by name, song by Spotify URI (O(1) average) |
| Binary search tree | `src/ds/SongBST.java` | A–Z song list (in-order traversal), title prefix search, and sorting smart playlists (tree sort) |

See [`docs/PROJECT_IDEA.md`](docs/PROJECT_IDEA.md) for the full project description.

## How to run

You need a **JDK 17 or newer** (check with `java -version`).

| | Window version | Console version |
|---|---|---|
| **Windows** | `run.bat` (or double-click it) | `run-console.bat` |
| **macOS / Linux / Git Bash** | `./run.sh` | `./run-console.sh` |

**Or by hand**
```sh
javac -d out $(find src -name "*.java")
java -cp out gui.MusicApp      # window
java -cp out app.Main          # console
```

### Using the window version
- **Drag and drop:** drag songs up or down to reorder a playlist (select several to move them together), or drop songs onto a playlist in the sidebar to add them. Both can be undone.
- **Smart playlists:** click **+ Smart Playlist** and pick a rule (Genre is, Artist is, Title starts with, Shorter than, Longer than, Linked to Spotify). The dialog shows how many songs match as you type, and the playlist updates itself whenever your library changes. Use **Edit Rule** to change it.
- **Double-click** a song to play it. When it ends, the next song starts automatically.
- **Right-click** a song to add it to Up Next, add it to a playlist, link it to Spotify, or delete it.
- Use the **sidebar** to switch between All Songs and your playlists. Right-click a playlist to rename or delete it.
- Select songs in a playlist, then use **Move Up/Down**, **Remove**, **Shuffle**, or **Reverse**.
- **Search** at the top right: in All Songs it searches titles with the BST prefix search; in a playlist it filters by title or artist.
- **Library → Data Structure Stats** shows the hash table size, BST height, queue size, and stack size live. This is handy for the demo.
- **Undo / Redo** (Ctrl+Z / Ctrl+Y, the Undo/Redo buttons, or the Edit menu) works for every change: adding, removing, moving, shuffling, and reversing songs; creating, renaming, and deleting playlists; adding and deleting songs; Spotify imports; and Spotify links. The Edit menu shows exactly what will be undone.
- Keyboard: **Space** play/pause, **Ctrl+Z / Ctrl+Y** undo/redo, **Ctrl+Right/Left** next/previous, **Ctrl+U** add to Up Next, **Ctrl+F** search, **Ctrl+N** new playlist, **Ctrl+S** save, **Alt+Up/Down** move a song, **Delete** remove (use Cmd instead of Ctrl on a Mac).
- Changes save automatically when you close the window.

The program loads `data/library.csv` (24 sample songs) and `data/playlists.csv` (two sample playlists).
Changes are saved back to those files when you choose **Save** or **Save and exit**.
To use a different data folder, pass it as an argument: `java -cp out app.Main myData`.

## Running the tests

```sh
./test.sh
```
This compiles everything and runs `test/TestRunner.java`, which checks each data structure, the library, the playlists, the player logic, and saving and loading. It should print `153 passed, 0 failed`.
The Spotify tests run against a fake Spotify server on your own computer, so they need no internet or account.

## Connecting Spotify (optional)

Requires **Spotify Premium** (Spotify's rule for apps that control playback).

1. Go to the [Spotify Developer Dashboard](https://developer.spotify.com/dashboard), log in, and click **Create app**.
2. Use any name and description. For **Redirect URI**, add exactly `http://127.0.0.1:8888/callback`.
3. Check **Web API**, accept the terms, and save. Open the app's **Settings** and copy the **Client ID**.
4. In the window version, click the green **Connect** button at the bottom left. In the console version, choose **6) Spotify → 1) Connect**. Paste the Client ID, then log in and click **Agree** in the browser window that opens.
5. **Open the Spotify app** on your computer or phone. That's where the sound comes from.

Now, when you play a playlist or press Next or Previous, songs that are linked to Spotify (green dot in the window, `*` in the console) play in your Spotify app.
In the window version, songs move on automatically when they finish. The window checks with Spotify every 3 seconds, so the progress bar stays accurate, and pausing or seeking in the Spotify app stays in sync. If you pick a different song in the Spotify app, the window steps aside until you press Play in it again.
Use the Spotify menu to:
- **Import one of my Spotify playlists:** copies the songs into your library and makes a matching playlist. Spotify only shares songs from playlists you created yourself.
- **Search Spotify and add songs**
- **Link a library song:** connects one of the sample songs to its Spotify track
- **Pause/resume**, **show devices**, and **turn Spotify playback on/off**. Turn it off for a fully offline demo.

Your Client ID and login are saved in `data/spotify.properties` and `data/spotify_token.properties`.
Both are in `.gitignore`, so they are **never pushed to GitHub**. Choose **Disconnect** to delete the saved login.
The app uses the Authorization Code with PKCE login flow, so no client secret is needed.

**Troubleshooting**
- *"No Spotify device is open"*: open the Spotify app, play anything for a second, then try again.
- *"INVALID_CLIENT: Invalid redirect URI"*: the Redirect URI in the dashboard must be exactly `http://127.0.0.1:8888/callback` (with `127.0.0.1`, not `localhost`).
- *403 errors*: log in with the same Spotify account that created the developer app.
- *Port 8888 in use*: close other copies of the program and try again.

## Features

- **Library:** list all songs A–Z, search by title prefix, list songs by artist, list artists, add and delete songs, play a song right away, or add it to Up Next
- **Playlists:** create, rename, and delete playlists; add songs by ID or by searching; remove, move, shuffle (Fisher–Yates), and reverse
- **Player:** play a playlist from any position, Next and Previous, view and clear the Up Next queue, view recently played songs, repeat on/off
- **Smart playlists:** rule-based playlists that update automatically. Genre and artist rules look up matches directly in a hash table, and the matches are sorted A–Z with a BST. Saved in `data/smart_playlists.csv`.
- **Drag and drop** in the window: reorder playlists, or drop songs onto a sidebar playlist.
- **Undo / Redo:** two stacks. Every change is pushed onto the undo stack; undoing pops it and pushes it onto the redo stack; a new change clears the redo stack. Keeps the newest 200 changes.
- **Stats:** song, artist, and playlist counts, total length, hash table size, BST height compared to a balanced tree, and undo/redo stack sizes
- **Spotify (optional):** browser login, real playback in the Spotify app, playlist import, Spotify search, and linking songs
- **Window version:** dark theme, double-click to play, right-click menus, auto-advance when a song ends, live progress bar, Up Next and Recently Played panels, keyboard shortcuts
- **Saving:** CSV files that handle commas and quotes in titles; bad lines are skipped with a warning instead of crashing the program

## Project structure

```
src/
  ds/      DoublyLinkedList, LinkedQueue, LinkedStack, HashTable, SongBST
  model/   Song, Playlist
  app/     Main (console menus), MusicLibrary, Player, Storage, UndoManager
  gui/     MusicApp (window), SongTableModel, SpotifyController, Theme
  spotify/ SpotifyAuth (login), SpotifyClient (Web API), Json (small JSON parser)
test/      TestRunner, spotify/SpotifyTests (fake Spotify server), no external libraries needed
data/      library.csv, playlists.csv, smart_playlists.csv (sample data)
docs/      PROJECT_IDEA.md, design.svg, design.png, screenshot.png
```

## Built with GenAI

This project was built with help from Claude (Anthropic). Links to the AI conversations are listed in the submission.
