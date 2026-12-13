package gui;

import app.UndoManager;
import model.Playlist;
import model.Song;
import spotify.SpotifyAuth;
import spotify.SpotifyClient;
import spotify.SpotifyException;
import spotify.SpotifyTrack;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Everything Spotify-related in the window version.
 * Network calls never run on the Swing thread, so the window never freezes:
 *  - playback commands (play/pause) go through one background thread, in order
 *  - longer jobs (login, import, search) use SwingWorker
 */
class SpotifyController {

    private final MusicApp app;
    private final SpotifyClient client;
    private final ExecutorService playbackThread = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "spotify-playback");
        t.setDaemon(true);
        return t;
    });
    private boolean playbackOn;
    private volatile String user;

    // Used to ignore a status check that was sent before our latest play/pause command,
    // since Spotify needs a moment before its status shows the change.
    private int commandSeq;
    private volatile long lastCommandAt;
    private final java.util.concurrent.atomic.AtomicBoolean polling = new java.util.concurrent.atomic.AtomicBoolean();

    private final java.nio.file.Path logFile;
    private String lastPollError;

    SpotifyController(MusicApp app, SpotifyClient client, java.nio.file.Path dataDir) {
        this.app = app;
        this.client = client;
        this.logFile = dataDir.resolve("spotify.log");
        this.playbackOn = client.getAuth().isLoggedIn();
    }

    boolean isConnected() {
        return client.getAuth().isLoggedIn();
    }

    boolean isPlaybackOn() {
        return playbackOn && isConnected();
    }

    String user() {
        return user;
    }

    /** If a login was saved last time, look up the user's name in the background. */
    void startup() {
        if (!isConnected()) return;
        playbackThread.submit(() -> {
            try {
                user = client.whoAmI();
                SwingUtilities.invokeLater(app::refreshSpotifyUi);
            } catch (SpotifyException e) {
                SwingUtilities.invokeLater(() -> {
                    app.setStatus("Spotify: " + e.getMessage(), true);
                    app.refreshSpotifyUi();
                });
            }
        });
    }

    void shutdown() {
        playbackThread.shutdownNow();
    }

    // ===================== playback =====================

    /** Called whenever the current song changes (s may be null when playback stops). */
    void play(Song s) {
        if (!isPlaybackOn()) return;
        commandSeq++;
        lastCommandAt = System.currentTimeMillis();
        playbackThread.submit(() -> {
            try {
                if (s == null) {
                    client.pause();
                } else if (!s.isOnSpotify()) {
                    client.pause(); // don't keep playing the previous song
                    status("\"" + s.getTitle() + "\" isn't linked to Spotify (right-click it to link)", false);
                } else {
                    log("Play " + s.getTitle() + " (" + s.getSpotifyUri() + ")");
                    String device = client.play(s.getSpotifyUri());
                    status(device != null ? "Playing on " + device : "Playing on Spotify", false);
                }
            } catch (SpotifyException e) {
                status("Spotify: " + e.getMessage(), true);
            } finally {
                lastCommandAt = System.currentTimeMillis();
            }
        });
    }

    void setPaused(boolean paused) {
        if (!isPlaybackOn()) return;
        commandSeq++;
        lastCommandAt = System.currentTimeMillis();
        playbackThread.submit(() -> {
            try {
                if (paused) client.pause(); else client.resume();
            } catch (SpotifyException e) {
                status("Spotify: " + e.getMessage(), true);
            } finally {
                lastCommandAt = System.currentTimeMillis();
            }
        });
    }

    /**
     * Checks what Spotify is playing (called every few seconds by the window).
     * The answer goes to MusicApp.spotifySync, which keeps the progress bar honest
     * and moves to the next song when Spotify's song really ends.
     */
    void poll() {
        if (!isPlaybackOn() || !polling.compareAndSet(false, true)) return;
        int seq = commandSeq;
        playbackThread.submit(() -> {
            try {
                SpotifyClient.PlaybackState st = client.playbackState();
                lastPollError = null;
                SwingUtilities.invokeLater(() -> {
                    boolean stale = seq != commandSeq || System.currentTimeMillis() - lastCommandAt < 2500;
                    log("Spotify says: " + st + (stale ? "  (ignored: just sent a command)" : ""));
                    if (!stale) app.spotifySync(st);
                });
            } catch (SpotifyException e) {
                // A missed check is fine (the next one tries again), but say so once
                log("Status check failed: " + e.getMessage());
                if (!e.getMessage().equals(lastPollError)) status("Spotify status check failed: " + e.getMessage(), true);
                lastPollError = e.getMessage();
            } finally {
                polling.set(false);
            }
        });
    }

    void setPlaybackOn(boolean on) {
        playbackOn = on;
        if (!on) {
            playbackThread.submit(() -> {
                try {
                    client.pause();
                } catch (SpotifyException ignored) {
                    // not important
                }
            });
        }
        app.refreshSpotifyUi();
        app.setStatus("Play through Spotify: " + (on ? "on" : "off"), false);
    }

    /**
     * Writes a line to data/spotify.log so problems with following Spotify can be figured out.
     * The file is never committed to git, and it's cleared when it gets big.
     */
    synchronized void log(String line) {
        try {
            if (java.nio.file.Files.exists(logFile) && java.nio.file.Files.size(logFile) > 300_000) {
                java.nio.file.Files.delete(logFile);
            }
            String stamp = java.time.LocalTime.now().withNano(0).toString();
            java.nio.file.Files.writeString(logFile, stamp + "  " + line + System.lineSeparator(),
                    java.nio.charset.StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (java.io.IOException ignored) {
            // logging must never break the app
        }
    }

    private void status(String msg, boolean error) {
        SwingUtilities.invokeLater(() -> app.setStatus(msg, error));
    }

    // ===================== connect / disconnect =====================

    void connect() {
        SpotifyAuth auth = client.getAuth();
        if (!auth.hasClientId() && !askClientId(auth)) return;

        JDialog wait = new JDialog(app, "Connect Spotify", true);
        JPanel p = new JPanel(new BorderLayout(0, 12));
        p.setBorder(BorderFactory.createEmptyBorder(18, 20, 16, 20));
        JLabel msg = new JLabel("<html><b>Log in to Spotify in your browser and click Agree.</b><br><br>"
                + "If the browser didn't open, copy the link below and paste it into your browser.</html>");
        msg.setPreferredSize(new Dimension(460, 70));
        p.add(msg, BorderLayout.NORTH);
        JTextField link = new JTextField("(preparing link...)");
        link.setEditable(false);
        p.add(link, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton copy = new JButton("Copy Link");
        copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(link.getText()), null));
        JButton cancel = new JButton("Cancel");
        buttons.add(copy);
        buttons.add(cancel);
        p.add(buttons, BorderLayout.SOUTH);
        wait.setContentPane(p);
        wait.pack();
        wait.setLocationRelativeTo(app);

        SwingWorker<String, Void> worker = new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                auth.login(url -> SwingUtilities.invokeLater(() -> {
                    link.setText(url);
                    link.setCaretPosition(0);
                    openBrowser(url);
                }), 180);
                return client.whoAmI();
            }

            @Override
            protected void done() {
                wait.dispose();
                if (isCancelled()) {
                    app.setStatus("Spotify login cancelled", false);
                    return;
                }
                try {
                    user = get();
                    playbackOn = true;
                    app.refreshSpotifyUi();
                    app.showInfo("Connected to Spotify as " + user + "!\n\n"
                            + "Keep the Spotify app open on your computer or phone. That's where the sound plays.\n"
                            + "Songs with a green dot play through Spotify.\n"
                            + "Use Spotify > Import or Search to add your music.");
                } catch (Exception e) {
                    app.refreshSpotifyUi();
                    app.showError(message(e));
                }
            }
        };
        cancel.addActionListener(e -> worker.cancel(true)); // interrupts the wait; login cleans up
        worker.execute();
        wait.setVisible(true); // blocks here (but keeps the window responsive) until done() closes it
    }

    private boolean askClientId(SpotifyAuth auth) {
        JTextArea steps = new JTextArea(
                "One-time setup (about 2 minutes):\n\n"
                        + "1. Go to https://developer.spotify.com/dashboard and log in.\n"
                        + "2. Click 'Create app'. Any name and description is fine.\n"
                        + "3. Under Redirect URIs, type the address below and click Add:\n"
                        + "      " + auth.redirectUri() + "\n"
                        + "4. Check 'Web API', accept the terms, and click Save.\n"
                        + "5. Open the app's Settings, copy the Client ID, and paste it here.\n");
        steps.setEditable(false);
        steps.setOpaque(false);
        steps.setFont(Theme.font(Font.PLAIN, 13f));
        JTextField id = new JTextField(34);
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.add(steps, BorderLayout.CENTER);
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.add(new JLabel("Client ID:"), BorderLayout.WEST);
        row.add(id, BorderLayout.CENTER);
        p.add(row, BorderLayout.SOUTH);
        while (true) {
            int r = JOptionPane.showConfirmDialog(app, p, "Connect Spotify", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) return false;
            try {
                auth.setClientId(id.getText());
                return true;
            } catch (IllegalArgumentException e) {
                app.showError(e.getMessage());
            } catch (java.io.IOException e) {
                app.showError("Couldn't save the Client ID: " + e.getMessage());
                return false;
            }
        }
    }

    void disconnect() {
        if (!app.confirm("Disconnect Spotify?\nYour songs and their Spotify links are kept.")) return;
        setPlaybackOn(false);
        client.getAuth().logout();
        user = null;
        app.refreshSpotifyUi();
    }

    // ===================== import / search / link / devices =====================

    void importPlaylist() {
        background("Loading your Spotify playlists...", client::myPlaylists, pls -> {
            if (pls.isEmpty()) {
                app.showInfo("You don't have any Spotify playlists.");
                return;
            }
            JList<SpotifyClient.SpotifyPlaylist> list = new JList<>(pls.toArray(new SpotifyClient.SpotifyPlaylist[0]));
            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            list.setCellRenderer(new DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                    JLabel lab = (JLabel) super.getListCellRendererComponent(l, v, i, s, false);
                    SpotifyClient.SpotifyPlaylist pl = (SpotifyClient.SpotifyPlaylist) v;
                    lab.setText("<html><b>" + MusicApp.esc(pl.name) + "</b>"
                            + (pl.trackCount >= 0 ? "&nbsp;&nbsp;<font color='#9AA0AE'>" + pl.trackCount + " items</font>" : "")
                            + (pl.ownedByMe ? "" : "<br><font color='#9AA0AE'>made by someone else, can't import</font>") + "</html>");
                    lab.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
                    return lab;
                }
            });
            list.setSelectedIndex(0);
            int r = JOptionPane.showConfirmDialog(app, scrollOf(list, 420, 320), "Import a Spotify Playlist",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            SpotifyClient.SpotifyPlaylist chosen = list.getSelectedValue();
            if (r != JOptionPane.OK_OPTION || chosen == null) return;
            if (!chosen.ownedByMe) {
                app.showInfo("Spotify only shares the songs in playlists you made yourself.\n"
                        + "Tip: in Spotify, add those songs to a playlist of your own, then import that one.");
                return;
            }
            background("Loading songs from " + chosen.name + "...", () -> client.playlistTracks(chosen.id),
                    tracks -> finishImport(chosen.name, tracks));
        });
    }

    private void finishImport(String name, List<SpotifyTrack> tracks) {
        if (tracks.isEmpty()) {
            app.showInfo("\"" + name + "\" has no songs that can be imported.");
            return;
        }
        UndoManager.CompositeEdit edit = new UndoManager.CompositeEdit("Import " + name);
        Playlist target = app.lib.getPlaylist(name);
        if (target != null && target.isSmart()) {
            app.showError("You have a smart playlist called \"" + target.getName() + "\".\n"
                    + "Rename it first, then import again.");
            return;
        }
        if (target != null) {
            if (!app.confirm("You already have a playlist called \"" + target.getName() + "\".\nAdd these songs to it?")) return;
        } else {
            target = app.lib.createPlaylist(name);
            edit.add(new UndoManager.CreatePlaylistEdit(target));
        }
        Song[] order = target.snapshot();
        int before = app.lib.songCount();
        for (SpotifyTrack t : tracks) {
            boolean isNew = app.lib.getSongBySpotifyUri(t.uri) == null;
            Song s = app.lib.addOrGetSpotifyTrack(t.uri, t.name, t.artist, t.album, t.durationSeconds);
            if (isNew) edit.add(new UndoManager.AddSongEdit(s));
            target.add(s);
        }
        edit.add(new UndoManager.PlaylistOrderEdit("Import " + name, target, order));
        app.recordEdit(edit);
        app.libraryChanged();
        app.setStatus("Imported " + tracks.size() + " songs into " + target.getName()
                + " (" + (app.lib.songCount() - before) + " new)", false);
    }

    void searchSpotify() {
        JDialog d = new JDialog(app, "Search Spotify", false);
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        JTextField q = new JTextField();
        JButton go = new JButton("Search");
        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.add(q, BorderLayout.CENTER);
        top.add(go, BorderLayout.EAST);
        p.add(top, BorderLayout.NORTH);
        DefaultListModel<SpotifyTrack> results = new DefaultListModel<>();
        JList<SpotifyTrack> list = new JList<>(results);
        list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                JLabel lab = (JLabel) super.getListCellRendererComponent(l, v, i, s, false);
                SpotifyTrack t = (SpotifyTrack) v;
                boolean have = app.lib.getSongBySpotifyUri(t.uri) != null;
                lab.setText("<html><b>" + MusicApp.esc(t.name) + "</b>" + (have ? "&nbsp;&nbsp;<font color='#1DB954'>in library</font>" : "")
                        + "<br><font color='#9AA0AE'>" + MusicApp.esc(t.artist) + "  ·  " + MusicApp.esc(t.album)
                        + "  ·  " + model.Song.formatTime(t.durationSeconds) + "</font></html>");
                lab.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
                return lab;
            }
        });
        p.add(scrollOf(list, 520, 360), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(8, 0));
        JComboBox<Object> target = new JComboBox<>();
        target.addItem("Library only");
        for (Playlist pl : app.lib.allPlaylists()) if (!pl.isSmart()) target.addItem(pl);
        target.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                JLabel lab = (JLabel) super.getListCellRendererComponent(l, v, i, s, f);
                if (v instanceof Playlist) lab.setText("Library + " + ((Playlist) v).getName());
                return lab;
            }
        });
        JButton add = new JButton("Add Selected");
        JLabel info = new JLabel("Tip: Ctrl/Cmd-click to pick several");
        info.setForeground(Theme.MUTED);
        bottom.add(info, BorderLayout.NORTH);
        bottom.add(target, BorderLayout.CENTER);
        bottom.add(add, BorderLayout.EAST);
        p.add(bottom, BorderLayout.SOUTH);

        Runnable doSearch = () -> {
            String text = q.getText().trim();
            if (text.isEmpty()) return;
            go.setEnabled(false);
            info.setText("Searching...");
            new SwingWorker<List<SpotifyTrack>, Void>() {
                @Override
                protected List<SpotifyTrack> doInBackground() throws Exception {
                    return client.searchTracks(text, 10);
                }

                @Override
                protected void done() {
                    go.setEnabled(true);
                    try {
                        List<SpotifyTrack> found = get();
                        results.clear();
                        for (SpotifyTrack t : found) results.addElement(t);
                        info.setText(found.isEmpty() ? "No results" : found.size() + " results (Spotify shows up to 10)");
                    } catch (Exception e) {
                        info.setText(" ");
                        app.showError(message(e));
                    }
                }
            }.execute();
        };
        go.addActionListener(e -> doSearch.run());
        q.addActionListener(e -> doSearch.run());
        add.addActionListener(e -> {
            List<SpotifyTrack> picked = list.getSelectedValuesList();
            if (picked.isEmpty()) {
                info.setText("Select one or more songs first");
                return;
            }
            Object t = target.getSelectedItem();
            Playlist pl = t instanceof Playlist ? (Playlist) t : null;
            if (pl != null && app.lib.getPlaylist(pl.getName()) != pl) pl = null; // deleted since the dialog opened
            UndoManager.CompositeEdit edit = new UndoManager.CompositeEdit(
                    "Add " + picked.size() + " Spotify song" + (picked.size() == 1 ? "" : "s"));
            Song[] order = pl != null ? pl.snapshot() : null;
            for (SpotifyTrack tr : picked) {
                boolean isNew = app.lib.getSongBySpotifyUri(tr.uri) == null;
                Song s = app.lib.addOrGetSpotifyTrack(tr.uri, tr.name, tr.artist, tr.album, tr.durationSeconds);
                if (isNew) edit.add(new UndoManager.AddSongEdit(s));
                if (pl != null) pl.add(s);
            }
            if (pl != null) edit.add(new UndoManager.PlaylistOrderEdit("Add to " + pl.getName(), pl, order));
            if (!edit.isEmpty()) app.recordEdit(edit);
            app.libraryChanged();
            list.repaint();
            info.setText("Added " + picked.size() + (pl != null ? " to " + pl.getName() : " to your library"));
        });

        d.setContentPane(p);
        d.pack();
        d.setLocationRelativeTo(app);
        d.setVisible(true);
        q.requestFocusInWindow();
    }

    void linkSong(Song s) {
        background("Searching Spotify for " + s.getTitle() + "...",
                () -> client.searchTracks(s.getTitle() + " " + s.getArtist(), 6), found -> {
                    if (found.isEmpty()) {
                        app.showInfo("Spotify didn't find a match for \"" + s.getTitle() + "\".\nTry Spotify > Search instead.");
                        return;
                    }
                    JList<SpotifyTrack> list = new JList<>(found.toArray(new SpotifyTrack[0]));
                    list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
                    list.setSelectedIndex(0);
                    JPanel p = new JPanel(new BorderLayout(0, 8));
                    p.add(new JLabel("Which Spotify track is \"" + s.getTitle() + "\" by " + s.getArtist() + "?"), BorderLayout.NORTH);
                    p.add(scrollOf(list, 460, 200), BorderLayout.CENTER);
                    int r = JOptionPane.showConfirmDialog(app, p, "Link to Spotify", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
                    if (r != JOptionPane.OK_OPTION || list.getSelectedValue() == null) return;
                    try {
                        UndoManager.Edit edit = new UndoManager.LinkSpotifyEdit(s, list.getSelectedValue().uri);
                        app.lib.linkToSpotify(s, list.getSelectedValue().uri);
                        app.recordEdit(edit);
                        app.libraryChanged();
                        app.setStatus("Linked " + s.getTitle() + " to Spotify", false);
                    } catch (IllegalArgumentException e) {
                        app.showError(e.getMessage());
                    }
                });
    }

    void showDevices() {
        background("Looking for Spotify devices...", client::devices, ds -> {
            if (ds.isEmpty()) {
                app.showInfo("No Spotify devices found.\nOpen the Spotify app on your computer or phone, then try again.");
                return;
            }
            StringBuilder sb = new StringBuilder("Spotify devices you can play on:\n\n");
            for (SpotifyClient.Device dev : ds) sb.append("  • ").append(dev).append('\n');
            app.showInfo(sb.toString());
        });
    }

    // ===================== helpers =====================

    /** Runs a Spotify call in the background, then hands the result to onDone on the Swing thread. */
    private <T> void background(String busy, Callable<T> task, Consumer<T> onDone) {
        app.setStatus(busy, false);
        app.setCursor(MusicApp.waitCursor());
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                app.setCursor(null);
                app.setStatus(" ", false);
                try {
                    onDone.accept(get());
                } catch (Exception e) {
                    app.showError(message(e));
                }
            }
        }.execute();
    }

    private static String message(Exception e) {
        Throwable t = e;
        while (t.getCause() != null && !(t instanceof SpotifyException)) t = t.getCause();
        String m = t.getMessage();
        return m != null ? m : "Something went wrong talking to Spotify.";
    }

    private static JComponent scrollOf(JComponent c, int w, int h) {
        javax.swing.JScrollPane sp = Theme.scroll(c);
        sp.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        sp.setPreferredSize(new Dimension(w, h));
        return sp;
    }

    private static void openBrowser(String url) {
        try {
            if (java.awt.Desktop.isDesktopSupported()
                    && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                java.awt.Desktop.getDesktop().browse(java.net.URI.create(url));
            }
        } catch (Throwable ignored) {
            // the link is shown in the dialog so it can be opened by hand
        }
    }
}
