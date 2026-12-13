# Project Idea: Music Playlist Manager

**Student:** Elder Mendez | **Course:** CSC 223 | **Language:** Java 17+

My project is a **Music Playlist Manager**, a desktop app (with a Swing window and a console version) that works like a simplified version of the library and queue in Spotify or Apple Music. The user keeps a library of songs (title, artist, album, genre, and length). They can search it, browse it alphabetically, and see every song by an artist. They can also create named playlists, add and remove songs, move songs to a new position (including drag and drop), shuffle, and reverse. **Smart playlists** fill themselves from a rule, like "Genre is Rock" or "Shorter than 3:30", and update automatically as the library changes. A simulated player "plays" a playlist. It supports **Next** and **Previous** buttons and an **Up Next** queue, so a song can be played next without changing the playlist. Everything is saved to CSV files, so the library and playlists are still there the next time the program runs. With an optional **Spotify integration**, the user can log in with a Spotify Premium account through the Spotify Web API. Play, Next, and Previous then control real playback in the Spotify app, and the user can import their own Spotify playlists or search Spotify to add songs. Without Spotify, playback is simulated and everything else works the same. Either way, the program's own data structures decide *which* song plays next. Spotify just plays the audio.

The project uses **five data structures from this course, all written from scratch** (no `java.util` collections for the core logic):

| Data structure | Where it's used | Why it fits |
|---|---|---|
| **Doubly linked list** | Each playlist; the list of songs per artist | Playlists are constantly inserted into, removed from, and reordered, and the list can be walked forward or backward (used by "reverse"). |
| **Queue** (linked) | The "Up Next" queue | Songs you queue should play in the order you queued them, which is FIFO. |
| **Stack** (linked) ×4 | Play history and "forward" history; Undo and Redo | Previous and Next work like a browser's Back and Forward buttons: the most recent song comes back first (LIFO). Undo/Redo works the same way: the last change is the first one undone, and an undone change moves to the redo stack. |
| **Hash table** (separate chaining, resizes at 0.75 load) | Song by ID, songs by artist, songs by genre, playlist by name, song by Spotify URI | Gives O(1) average lookup instead of scanning every song, and stops the same Spotify track from being imported twice. |
| **Binary search tree** | Songs ordered by title | An in-order traversal gives the A–Z listing, and prefix search ("titles starting with *Don*") skips subtrees that can't match. |

**Tools:** Java 17+ (JDK), **Swing** for the window interface, Java's built-in `HttpClient` and the **Spotify Web API** (OAuth 2.0 login with PKCE), VS Code or IntelliJ, Git and GitHub for version control, Claude (GenAI) to help design, write, test, and debug the code, and draw.io/SVG for the design diagram. The project also includes its own test program (`test/TestRunner.java`) that checks every data structure and feature.

**Possible extensions if time allows:** a self-balancing (AVL) tree for the A–Z list, or combining several rules in one smart playlist.
