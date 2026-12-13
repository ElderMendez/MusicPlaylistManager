package gui;

import app.MusicLibrary;
import app.Player;
import app.Storage;
import app.UndoManager;
import ds.DoublyLinkedList;
import gui.Theme.FlatButton;
import gui.Theme.MediaIcon;
import model.Playlist;
import model.SmartRule;
import model.Song;
import spotify.SpotifyAuth;
import spotify.SpotifyClient;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.DropMode;
import javax.swing.JComboBox;
import javax.swing.TransferHandler;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumnModel;
import javax.swing.text.JTextComponent;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * The window version of the Music Playlist Manager (Swing, built into Java).
 * It uses exactly the same MusicLibrary, Player, and Storage classes as the console version.
 *
 * Run:  java -cp out gui.MusicApp [dataFolder]
 */
public class MusicApp extends JFrame {

    private static final String ALL_SONGS = "All Songs";
    private static final String HEADER = "PLAYLISTS";
    private static final String SMART_HEADER = "SMART PLAYLISTS";

    final MusicLibrary lib = new MusicLibrary();
    final Player player = new Player();
    final UndoManager undo = new UndoManager(lib);  // two stacks: undo and redo
    private final Storage storage;
    private final SpotifyController spotify;

    private Playlist view;             // playlist on screen; null means All Songs
    private Playlist libraryPlaylist;  // temporary playlist used when playing from All Songs
    private boolean unsaved;
    private boolean playing;           // false = paused
    private int elapsed;               // seconds into the current song
    // Following Spotify (only used when the current song plays through Spotify):
    private boolean spotifyConfirmed;  // Spotify has reported it's playing our song
    private int lastSpotifyProgress;   // seconds, from Spotify's last report
    private int spotifyLength;         // real length of the track on Spotify (seconds), 0 = unknown
    private boolean spotifyDetached;   // someone picked a different song in the Spotify app
    private boolean navUpdating;

    // ----- widgets -----
    private final DefaultListModel<Object> navModel = new DefaultListModel<>();
    private final JList<Object> nav = new JList<>(navModel);
    private final JLabel viewTitle = new JLabel();
    private final JLabel viewSubtitle = new JLabel();
    private final HintTextField search = new HintTextField();
    private final SongTableModel tableModel = new SongTableModel();
    private final JTable table = new JTable(tableModel);
    private final DefaultListModel<Song> queueModel = new DefaultListModel<>();
    private final JList<Song> queueList = new JList<>(queueModel);
    private final DefaultListModel<Song> historyModel = new DefaultListModel<>();
    private final JList<Song> historyList = new JList<>(historyModel);
    private final JLabel npTitle = new JLabel();
    private final JLabel npArtist = new JLabel();
    private final JLabel timeLeft = new JLabel("0:00");
    private final JLabel timeRight = new JLabel("0:00");
    private final ProgressBar progress = new ProgressBar();
    private final JLabel statusLabel = new JLabel(" ");
    private final JLabel spotifyBadge = new JLabel();
    private final JLabel spotifySideStatus = new JLabel();
    private final MediaIcon playIcon = new MediaIcon(MediaIcon.Type.PLAY, 18, Theme.BG);
    private final MediaIcon pauseIcon = new MediaIcon(MediaIcon.Type.PAUSE, 18, Theme.BG);
    private FlatButton playBtn;
    private FlatButton repeatBtn;
    private FlatButton playViewBtn, shuffleBtn, reverseBtn, addSongBtn, upBtn, downBtn, removeBtn, editRuleBtn;
    private FlatButton spotifyBtn;
    private FlatButton undoBtn, redoBtn;
    private JMenuItem undoItem, redoItem;
    private JMenu spotifyMenu;
    private JCheckBoxMenuItem spotifyPlaybackItem;
    private JCheckBoxMenuItem repeatItem;
    private Timer statusClear;
    private Timer clock;         // moves the progress bar every second
    private Timer spotifyCheck;  // asks Spotify what's playing every 3 seconds

    public static void main(String[] args) {
        Path dataDir = Paths.get(args.length > 0 ? args[0] : "data");
        Theme.install();
        SwingUtilities.invokeLater(() -> new MusicApp(dataDir).setVisible(true));
    }

    public MusicApp(Path dataDir) {
        super("Music Playlist Manager");
        storage = new Storage(dataDir);
        DoublyLinkedList<String> warnings = new DoublyLinkedList<>();
        String loadError = null;
        try {
            warnings = storage.load(lib);
        } catch (IOException e) {
            loadError = e.getMessage();
        }
        spotify = new SpotifyController(this, new SpotifyClient(new SpotifyAuth(dataDir)), dataDir);

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                exitApp();
            }
        });
        getContentPane().setBackground(Theme.BG);
        setLayout(new BorderLayout());
        add(buildSidebar(), BorderLayout.WEST);
        add(buildCenter(), BorderLayout.CENTER);
        add(buildQueuePanel(), BorderLayout.EAST);
        add(buildPlayerBar(), BorderLayout.SOUTH);
        setJMenuBar(buildMenu());
        bindKeys();
        setSize(1280, 780);
        setMinimumSize(new Dimension(1050, 620));
        setLocationRelativeTo(null);

        refreshNav();
        showView(null);
        refreshPlayer();
        refreshQueue();
        refreshSpotifyUi();
        refreshUndo();
        clock = new Timer(1000, e -> tick());
        clock.start();
        spotifyCheck = new Timer(3000, e -> {
            Song cur = player.getCurrent();
            if (cur != null && cur.isOnSpotify()) spotify.poll();
        });
        spotifyCheck.start();
        spotify.startup();

        final String err = loadError;
        final DoublyLinkedList<String> warns = warnings;
        SwingUtilities.invokeLater(() -> {
            if (err != null) showError("Couldn't read your saved data (" + err + "). Starting with an empty library.");
            if (!warns.isEmpty()) {
                StringBuilder sb = new StringBuilder("Some saved lines couldn't be loaded and were skipped:\n");
                for (String w : warns) sb.append("  - ").append(w).append('\n');
                showError(sb.toString());
            }
        });
    }

    // =====================================================================
    //  Layout
    // =====================================================================

    private JComponent buildSidebar() {
        JPanel side = new JPanel(new BorderLayout(0, 12));
        side.setBackground(Theme.SIDEBAR);
        side.setPreferredSize(new Dimension(235, 0));
        side.setBorder(BorderFactory.createEmptyBorder(18, 12, 14, 12));

        JLabel title = new JLabel("Music Manager");
        title.setFont(Theme.font(Font.BOLD, 19f));
        title.setForeground(Theme.TEXT);
        title.setBorder(BorderFactory.createEmptyBorder(0, 8, 6, 0));
        side.add(title, BorderLayout.NORTH);

        nav.setBackground(Theme.SIDEBAR);
        nav.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        nav.setCellRenderer(new NavRenderer());
        nav.addListSelectionListener(e -> {
            if (navUpdating || e.getValueIsAdjusting()) return;
            Object sel = nav.getSelectedValue();
            if (sel == null) return;
            if (sel == HEADER || sel == SMART_HEADER) {
                selectNav(view);
                return;
            }
            showView(sel == ALL_SONGS ? null : (Playlist) sel);
        });
        nav.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) { maybePopup(e); }

            @Override
            public void mouseReleased(MouseEvent e) { maybePopup(e); }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e) && view != null && view.size() > 0) {
                    playRow(0);
                }
            }

            private void maybePopup(MouseEvent e) {
                if (!e.isPopupTrigger()) return;
                int i = nav.locationToIndex(e.getPoint());
                if (i < 0 || !(navModel.get(i) instanceof Playlist)) return;
                Playlist p = (Playlist) navModel.get(i);
                nav.setSelectedIndex(i);
                JPopupMenu m = new JPopupMenu();
                m.add(item("Play", () -> { if (p.size() > 0) playRow(0); }));
                if (p.isSmart()) m.add(item("Edit Rule...", () -> smartPlaylistDialog(p)));
                m.add(item("Rename...", () -> renamePlaylist(p)));
                m.add(item("Delete...", () -> deletePlaylist(p)));
                m.show(nav, e.getX(), e.getY());
            }
        });
        side.add(Theme.scroll(nav), BorderLayout.CENTER);

        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        FlatButton newPl = FlatButton.secondary("+  New Playlist");
        newPl.addActionListener(e -> newPlaylist());
        stretch(newPl);
        bottom.add(newPl);
        bottom.add(Box.createVerticalStrut(8));
        FlatButton newSmart = FlatButton.secondary("+  Smart Playlist");
        newSmart.setToolTipText("A playlist that fills itself from a rule, like Genre is Rock");
        newSmart.addActionListener(e -> smartPlaylistDialog(null));
        stretch(newSmart);
        bottom.add(newSmart);
        bottom.add(Box.createVerticalStrut(14));

        JPanel sp = new JPanel(new BorderLayout(0, 6));
        sp.setBackground(Theme.PANEL);
        sp.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JLabel spTitle = new JLabel("Spotify");
        spTitle.setFont(Theme.font(Font.BOLD, 13f));
        spTitle.setForeground(Theme.TEXT);
        spotifySideStatus.setFont(Theme.font(Font.PLAIN, 11.5f));
        spotifySideStatus.setForeground(Theme.MUTED);
        JPanel spText = new JPanel(new GridLayout(2, 1));
        spText.setOpaque(false);
        spText.add(spTitle);
        spText.add(spotifySideStatus);
        sp.add(spText, BorderLayout.CENTER);
        spotifyBtn = new FlatButton("Connect", Theme.SPOTIFY, Theme.SPOTIFY.brighter(), Color.WHITE);
        spotifyBtn.setFont(Theme.font(Font.BOLD, 12f));
        spotifyBtn.addActionListener(e -> {
            if (spotify.isConnected()) {
                JPopupMenu m = spotifyPopup();
                m.show(spotifyBtn, 0, spotifyBtn.getHeight());
            } else {
                spotify.connect();
            }
        });
        sp.add(spotifyBtn, BorderLayout.SOUTH);
        stretch(sp);
        bottom.add(sp);
        side.add(bottom, BorderLayout.SOUTH);
        return side;
    }

    private JComponent buildCenter() {
        JPanel center = new JPanel(new BorderLayout());
        center.setBackground(Theme.BG);

        JPanel header = new JPanel(new BorderLayout(0, 14));
        header.setBackground(Theme.BG);
        header.setBorder(BorderFactory.createEmptyBorder(22, 26, 12, 26));

        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 2));
        titles.setOpaque(false);
        viewTitle.setFont(Theme.font(Font.BOLD, 28f));
        viewTitle.setForeground(Theme.TEXT);
        viewSubtitle.setFont(Theme.font(Font.PLAIN, 13f));
        viewSubtitle.setForeground(Theme.MUTED);
        titles.add(viewTitle);
        titles.add(viewSubtitle);
        header.add(titles, BorderLayout.CENTER);

        search.setPreferredSize(new Dimension(260, 34));
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refreshTable(-1); }
            public void removeUpdate(DocumentEvent e) { refreshTable(-1); }
            public void changedUpdate(DocumentEvent e) { refreshTable(-1); }
        });
        JPanel searchWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        searchWrap.setOpaque(false);
        searchWrap.add(search);
        header.add(searchWrap, BorderLayout.EAST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        playViewBtn = FlatButton.primary("Play");
        playViewBtn.setIcon(new MediaIcon(MediaIcon.Type.PLAY, 14, Color.WHITE));
        playViewBtn.addActionListener(e -> playView());
        shuffleBtn = FlatButton.secondary("Shuffle");
        shuffleBtn.addActionListener(e -> shuffleView());
        reverseBtn = FlatButton.secondary("Reverse");
        reverseBtn.addActionListener(e -> reverseView());
        addSongBtn = FlatButton.secondary("+  Add Song");
        addSongBtn.addActionListener(e -> addSongDialog());
        upBtn = FlatButton.secondary("Move Up");
        upBtn.addActionListener(e -> moveSelected(-1));
        downBtn = FlatButton.secondary("Move Down");
        downBtn.addActionListener(e -> moveSelected(1));
        removeBtn = FlatButton.secondary("Remove");
        removeBtn.addActionListener(e -> removeSelectedFromPlaylist());
        editRuleBtn = FlatButton.secondary("Edit Rule");
        editRuleBtn.addActionListener(e -> { if (view != null && view.isSmart()) smartPlaylistDialog(view); });
        undoBtn = FlatButton.secondary("Undo");
        undoBtn.addActionListener(e -> doUndo());
        redoBtn = FlatButton.secondary("Redo");
        redoBtn.addActionListener(e -> doRedo());
        for (FlatButton b : new FlatButton[]{playViewBtn, editRuleBtn, shuffleBtn, reverseBtn, addSongBtn, upBtn, downBtn, removeBtn}) {
            actions.add(b);
        }
        actions.add(Box.createHorizontalStrut(14));
        actions.add(undoBtn);
        actions.add(redoBtn);
        header.add(actions, BorderLayout.SOUTH);
        center.add(header, BorderLayout.NORTH);

        setupTable();
        setupDragAndDrop();
        JScrollPane sp = Theme.scroll(table);
        sp.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 10));
        center.add(sp, BorderLayout.CENTER);
        return center;
    }

    private void setupTable() {
        table.setBackground(Theme.BG);
        table.setForeground(Theme.TEXT);
        table.setSelectionBackground(Theme.SELECT);
        table.setSelectionForeground(Theme.TEXT);
        table.setRowHeight(34);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFillsViewportHeight(true);
        table.setFocusable(true);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setDefaultRenderer(new HeaderRenderer());
        table.getTableHeader().setBackground(Theme.BG);
        table.getTableHeader().setPreferredSize(new Dimension(0, 32));
        table.getTableHeader().setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER));
        table.setDefaultRenderer(Object.class, new SongCellRenderer());
        table.setDefaultRenderer(Integer.class, new SongCellRenderer());
        table.setDefaultRenderer(Boolean.class, new SongCellRenderer());
        TableColumnModel cm = table.getColumnModel();
        int[] widths = {48, 300, 190, 190, 110, 64, 34};
        for (int i = 0; i < widths.length; i++) cm.getColumn(i).setPreferredWidth(widths[i]);
        cm.getColumn(0).setMaxWidth(56);
        cm.getColumn(5).setMaxWidth(80);
        cm.getColumn(6).setMaxWidth(40);
        table.getSelectionModel().addListSelectionListener(e -> refreshHeaderButtons());

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    int r = table.rowAtPoint(e.getPoint());
                    if (r >= 0) playRow(r);
                }
            }

            @Override
            public void mousePressed(MouseEvent e) { maybePopup(e); }

            @Override
            public void mouseReleased(MouseEvent e) { maybePopup(e); }

            private void maybePopup(MouseEvent e) {
                if (!e.isPopupTrigger()) return;
                int r = table.rowAtPoint(e.getPoint());
                if (r < 0) return;
                if (!table.isRowSelected(r)) table.setRowSelectionInterval(r, r);
                songPopup().show(table, e.getX(), e.getY());
            }
        });
        bind(table, JComponent.WHEN_FOCUSED, "ENTER", "playSelected", () -> {
            int r = table.getSelectedRow();
            if (r >= 0) playRow(r);
        });
        bind(table, JComponent.WHEN_FOCUSED, "DELETE", "deleteKey", () -> {
            if (view == null) deleteSelectedSongs(); else removeSelectedFromPlaylist();
        });
        bind(table, JComponent.WHEN_FOCUSED, "BACK_SPACE", "deleteKey2", () -> {
            if (view == null) deleteSelectedSongs(); else removeSelectedFromPlaylist();
        });
        bind(table, JComponent.WHEN_FOCUSED, "alt UP", "moveUp", () -> moveSelected(-1));
        bind(table, JComponent.WHEN_FOCUSED, "alt DOWN", "moveDown", () -> moveSelected(1));
        bind(table, JComponent.WHEN_FOCUSED, "SPACE", "togglePlayT", this::togglePlay);
    }

    private JComponent buildQueuePanel() {
        JPanel right = new JPanel(new GridLayout(2, 1, 0, 10));
        right.setBackground(Theme.SIDEBAR);
        right.setPreferredSize(new Dimension(270, 0));
        right.setBorder(BorderFactory.createEmptyBorder(18, 12, 14, 12));

        FlatButton clear = FlatButton.secondary("Clear");
        clear.setFont(Theme.font(Font.BOLD, 11.5f));
        clear.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        clear.addActionListener(e -> {
            player.clearQueue();
            refreshQueue();
        });
        setupSongList(queueList);
        queueList.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) { maybePopup(e); }

            @Override
            public void mouseReleased(MouseEvent e) { maybePopup(e); }

            private void maybePopup(MouseEvent e) {
                if (!e.isPopupTrigger()) return;
                int i = queueList.locationToIndex(e.getPoint());
                if (i < 0) return;
                JPopupMenu m = new JPopupMenu();
                m.add(item("Remove from Up Next", () -> {
                    player.removeFromQueue(i);
                    refreshQueue();
                }));
                m.show(queueList, e.getX(), e.getY());
            }
        });
        bind(queueList, JComponent.WHEN_FOCUSED, "DELETE", "rmQueue", () -> {
            int i = queueList.getSelectedIndex();
            if (i >= 0) {
                player.removeFromQueue(i);
                refreshQueue();
            }
        });
        right.add(section("Up Next", "Plays before the rest of the playlist", clear, queueList));

        setupSongList(historyList);
        historyList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    Song s = historyList.getSelectedValue();
                    if (s != null) {
                        player.playSong(s);
                        songChanged();
                    }
                }
            }
        });
        right.add(section("Recently Played", "Previous goes back through this list", null, historyList));
        return right;
    }

    private JComponent section(String title, String hint, JComponent action, JList<Song> list) {
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.setOpaque(false);
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JPanel t = new JPanel(new GridLayout(2, 1));
        t.setOpaque(false);
        JLabel tl = new JLabel(title);
        tl.setFont(Theme.font(Font.BOLD, 15f));
        tl.setForeground(Theme.TEXT);
        JLabel hl = new JLabel(hint);
        hl.setFont(Theme.font(Font.PLAIN, 11f));
        hl.setForeground(Theme.MUTED);
        t.add(tl);
        t.add(hl);
        head.add(t, BorderLayout.CENTER);
        if (action != null) {
            JPanel w = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 4));
            w.setOpaque(false);
            w.add(action);
            head.add(w, BorderLayout.EAST);
        }
        p.add(head, BorderLayout.NORTH);
        JScrollPane sp = Theme.scroll(list);
        sp.getViewport().setBackground(Theme.SIDEBAR);
        p.add(sp, BorderLayout.CENTER);
        return p;
    }

    private void setupSongList(JList<Song> list) {
        list.setBackground(Theme.SIDEBAR);
        list.setForeground(Theme.TEXT);
        list.setCellRenderer(new SmallSongRenderer());
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    }

    private JComponent buildPlayerBar() {
        JPanel bar = new JPanel(new BorderLayout(20, 0));
        bar.setBackground(Theme.PANEL);
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));
        bar.setPreferredSize(new Dimension(0, 92));

        JPanel np = new JPanel(new GridLayout(2, 1, 0, 2));
        np.setOpaque(false);
        np.setPreferredSize(new Dimension(300, 0));
        npTitle.setFont(Theme.font(Font.BOLD, 15f));
        npTitle.setForeground(Theme.TEXT);
        npArtist.setFont(Theme.font(Font.PLAIN, 12.5f));
        npArtist.setForeground(Theme.MUTED);
        np.add(npTitle);
        np.add(npArtist);
        bar.add(np, BorderLayout.WEST);

        JPanel mid = new JPanel(new BorderLayout(0, 6));
        mid.setOpaque(false);
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 0));
        controls.setOpaque(false);
        FlatButton prev = FlatButton.icon(new MediaIcon(MediaIcon.Type.PREV, 18, Theme.TEXT), "Previous (Ctrl+Left)", false);
        prev.addActionListener(e -> previous());
        playBtn = FlatButton.icon(playIcon, "Play / Pause (Space)", true);
        playBtn.setPreferredSize(new Dimension(40, 40));
        playBtn.addActionListener(e -> togglePlay());
        FlatButton next = FlatButton.icon(new MediaIcon(MediaIcon.Type.NEXT, 18, Theme.TEXT), "Next (Ctrl+Right)", false);
        next.addActionListener(e -> next());
        repeatBtn = new FlatButton("Repeat", new Color(0, 0, 0, 0), Theme.HOVER, Theme.MUTED);
        repeatBtn.setFont(Theme.font(Font.BOLD, 12f));
        repeatBtn.setToolTipText("Start the playlist over when it ends");
        repeatBtn.addActionListener(e -> setRepeat(!player.isRepeat()));
        controls.add(prev);
        controls.add(playBtn);
        controls.add(next);
        controls.add(repeatBtn);
        mid.add(controls, BorderLayout.CENTER);

        JPanel prog = new JPanel(new BorderLayout(10, 0));
        prog.setOpaque(false);
        timeLeft.setForeground(Theme.MUTED);
        timeLeft.setFont(Theme.font(Font.PLAIN, 11.5f));
        timeRight.setForeground(Theme.MUTED);
        timeRight.setFont(Theme.font(Font.PLAIN, 11.5f));
        prog.add(timeLeft, BorderLayout.WEST);
        prog.add(progress, BorderLayout.CENTER);
        prog.add(timeRight, BorderLayout.EAST);
        mid.add(prog, BorderLayout.SOUTH);
        bar.add(mid, BorderLayout.CENTER);

        JPanel east = new JPanel(new GridLayout(2, 1, 0, 2));
        east.setOpaque(false);
        east.setPreferredSize(new Dimension(300, 0));
        spotifyBadge.setHorizontalAlignment(SwingConstants.RIGHT);
        spotifyBadge.setFont(Theme.font(Font.BOLD, 12f));
        statusLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        statusLabel.setFont(Theme.font(Font.PLAIN, 12f));
        statusLabel.setForeground(Theme.MUTED);
        east.add(spotifyBadge);
        east.add(statusLabel);
        bar.add(east, BorderLayout.EAST);
        return bar;
    }

    private JMenuBar buildMenu() {
        int mod = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        JMenuBar mb = new JMenuBar();
        mb.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER));

        JMenu file = menu("File");
        file.add(item("Save", KeyStroke.getKeyStroke(KeyEvent.VK_S, mod), this::save));
        file.addSeparator();
        file.add(item("Exit", null, this::exitApp));
        mb.add(file);

        JMenu edit = menu("Edit");
        undoItem = item("Undo", KeyStroke.getKeyStroke(KeyEvent.VK_Z, mod), this::doUndo);
        redoItem = item("Redo", KeyStroke.getKeyStroke(KeyEvent.VK_Y, mod), this::doRedo);
        edit.add(undoItem);
        edit.add(redoItem);
        mb.add(edit);

        JMenu library = menu("Library");
        library.add(item("All Songs", null, () -> selectNavAndShow(null)));
        library.add(item("Add Song...", null, this::addSongDialog));
        library.add(item("Find", KeyStroke.getKeyStroke(KeyEvent.VK_F, mod), () -> search.requestFocusInWindow()));
        library.addSeparator();
        library.add(item("Data Structure Stats...", null, this::showStats));
        mb.add(library);

        JMenu pl = menu("Playlist");
        pl.add(item("New Playlist...", KeyStroke.getKeyStroke(KeyEvent.VK_N, mod), this::newPlaylist));
        pl.add(item("New Smart Playlist...", null, () -> smartPlaylistDialog(null)));
        pl.add(item("Edit Smart Rule...", null, () -> {
            if (view != null && view.isSmart()) smartPlaylistDialog(view);
            else showInfo("Open a smart playlist first.");
        }));
        pl.add(item("Rename...", null, () -> { if (view != null) renamePlaylist(view); }));
        pl.add(item("Delete...", null, () -> { if (view != null) deletePlaylist(view); }));
        pl.addSeparator();
        pl.add(item("Shuffle", null, this::shuffleView));
        pl.add(item("Reverse", null, this::reverseView));
        mb.add(pl);

        JMenu pb = menu("Playback");
        pb.add(item("Play / Pause   (Space)", null, this::togglePlay));
        pb.add(item("Next", KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, mod), this::next));
        pb.add(item("Previous", KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, mod), this::previous));
        repeatItem = new JCheckBoxMenuItem("Repeat");
        repeatItem.addActionListener(e -> setRepeat(repeatItem.isSelected()));
        pb.add(repeatItem);
        pb.addSeparator();
        pb.add(item("Add Selected to Up Next", KeyStroke.getKeyStroke(KeyEvent.VK_U, mod), this::enqueueSelected));
        pb.add(item("Clear Up Next", null, () -> { player.clearQueue(); refreshQueue(); }));
        mb.add(pb);

        spotifyMenu = menu("Spotify");
        mb.add(spotifyMenu);

        JMenu help = menu("Help");
        help.add(item("Keyboard Shortcuts", null, this::showShortcuts));
        help.add(item("About", null, () -> showInfo("Music Playlist Manager\nCSC 223 GenAI Project\n\n"
                + "Built in Java with hand-written data structures:\ndoubly linked list, queue, stacks, hash table, and BST.")));
        mb.add(help);
        return mb;
    }

    /** Rebuilds the Spotify menu so items match whether you're connected. */
    private void rebuildSpotifyMenu() {
        spotifyMenu.removeAll();
        boolean on = spotify.isConnected();
        spotifyMenu.add(item(on ? "Reconnect..." : "Connect Spotify...", null, spotify::connect));
        spotifyMenu.addSeparator();
        for (Component c : spotifyPopupItems()) {
            if (c instanceof JMenuItem) spotifyMenu.add((JMenuItem) c);
            else spotifyMenu.addSeparator();
        }
    }

    private JPopupMenu spotifyPopup() {
        JPopupMenu m = new JPopupMenu();
        for (Component c : spotifyPopupItems()) {
            if (c instanceof JMenuItem) m.add((JMenuItem) c);
            else m.addSeparator();
        }
        return m;
    }

    private Component[] spotifyPopupItems() {
        boolean on = spotify.isConnected();
        JMenuItem imp = item("Import a Spotify Playlist...", null, spotify::importPlaylist);
        JMenuItem srch = item("Search Spotify...", null, spotify::searchSpotify);
        JMenuItem link = item("Link Selected Song to Spotify...", null, () -> {
            Song s = singleSelectedSong();
            if (s == null) showInfo("Select one song in the list first.");
            else spotify.linkSong(s);
        });
        JMenuItem dev = item("Show My Devices", null, spotify::showDevices);
        spotifyPlaybackItem = new JCheckBoxMenuItem("Play Through Spotify", spotify.isPlaybackOn());
        spotifyPlaybackItem.addActionListener(e -> spotify.setPlaybackOn(spotifyPlaybackItem.isSelected()));
        JMenuItem disc = item("Disconnect", null, spotify::disconnect);
        for (JMenuItem it : new JMenuItem[]{imp, srch, link, dev, spotifyPlaybackItem, disc}) it.setEnabled(on);
        return new Component[]{imp, srch, link, new JPopupMenu.Separator(), dev, spotifyPlaybackItem,
                new JPopupMenu.Separator(), disc};
    }

    private void bindKeys() {
        JComponent root = getRootPane();
        bind(root, JComponent.WHEN_IN_FOCUSED_WINDOW, "SPACE", "togglePlay", () -> {
            Component f = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
            if (f instanceof JTextComponent) return; // typing a space in a text box
            togglePlay();
        });
        int mod = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke(KeyEvent.VK_Z, mod | java.awt.event.InputEvent.SHIFT_DOWN_MASK), "redoShift");
        root.getActionMap().put("redoShift", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                doRedo();
            }
        });
        bind(root, JComponent.WHEN_IN_FOCUSED_WINDOW, "ESCAPE", "clearSearch", () -> {
            if (!search.getText().isEmpty()) search.setText("");
            table.requestFocusInWindow();
        });
        bind(nav, JComponent.WHEN_FOCUSED, "SPACE", "togglePlayN", this::togglePlay);
        bind(queueList, JComponent.WHEN_FOCUSED, "SPACE", "togglePlayQ", this::togglePlay);
        bind(historyList, JComponent.WHEN_FOCUSED, "SPACE", "togglePlayH", this::togglePlay);
    }

    // =====================================================================
    //  Views and refreshing
    // =====================================================================

    private void showView(Playlist p) {
        view = p;
        search.setHint(p == null ? "Search titles..." : "Filter this playlist...");
        if (!search.getText().isEmpty()) search.setText(""); // triggers refreshTable
        refreshTable(-1);
        selectNav(p);
    }

    private void selectNavAndShow(Playlist p) {
        showView(p);
    }

    private void selectNav(Playlist p) {
        navUpdating = true;
        if (p == null) nav.setSelectedIndex(0);
        else nav.setSelectedValue(p, true);
        navUpdating = false;
    }

    void refreshNav() {
        navUpdating = true;
        navModel.clear();
        navModel.addElement(ALL_SONGS);
        navModel.addElement(HEADER);
        DoublyLinkedList<Playlist> all = lib.allPlaylists();
        for (Playlist p : all) if (!p.isSmart()) navModel.addElement(p);
        navModel.addElement(SMART_HEADER);
        for (Playlist p : all) if (p.isSmart()) navModel.addElement(p);
        navUpdating = false;
        selectNav(view);
        nav.repaint();
    }

    /** Reloads the song table. selectPos = playlist position to select afterwards (or -1). */
    void refreshTable(int selectPos) {
        String q = search.getText().trim().toLowerCase();
        DoublyLinkedList<Song> rows = new DoublyLinkedList<>();
        DoublyLinkedList<Integer> pos = new DoublyLinkedList<>();
        if (view == null) {
            // Library: the BST gives alphabetical order, and prefix search for the search box
            DoublyLinkedList<Song> src = q.isEmpty() ? lib.allSongsSorted() : lib.searchTitle(q);
            int i = 0;
            for (Song s : src) {
                rows.addLast(s);
                pos.addLast(i++);
            }
        } else {
            int i = 0;
            for (Song s : view.getSongs()) {
                if (q.isEmpty() || s.getTitle().toLowerCase().contains(q) || s.getArtist().toLowerCase().contains(q)) {
                    rows.addLast(s);
                    pos.addLast(i);
                }
                i++;
            }
        }
        tableModel.setRows(rows, pos);
        if (selectPos >= 0) {
            int r = tableModel.rowForPosition(selectPos);
            if (r >= 0) {
                table.setRowSelectionInterval(r, r);
                table.scrollRectToVisible(table.getCellRect(r, 0, true));
            }
        }
        refreshHeader();
    }

    private void refreshHeader() {
        int count;
        int secs = 0;
        if (view == null) {
            viewTitle.setText("All Songs");
            count = lib.songCount();
            for (Song s : lib.allSongsSorted()) secs += s.getDurationSeconds();
        } else {
            viewTitle.setText(view.getName());
            count = view.size();
            secs = view.totalSeconds();
        }
        String sub = count + (count == 1 ? " song" : " songs") + "  ·  " + Song.formatTime(secs);
        if (view != null && view.isSmart()) {
            sub = "Smart playlist: " + view.getRule().describe() + "  ·  " + sub + "  ·  updates automatically";
        }
        if (tableModel.getRowCount() != count) sub += "  ·  showing " + tableModel.getRowCount();
        if (count == 0 && (view == null || !view.isSmart())) {
            sub += view == null ? "  ·  add songs with + Add Song or Spotify" : "  ·  drag songs here from All Songs, or right-click them";
        }
        viewSubtitle.setText(sub);
        refreshHeaderButtons();
    }

    private void refreshHeaderButtons() {
        boolean isPl = view != null && !view.isSmart(); // smart playlists can't be edited by hand
        shuffleBtn.setVisible(isPl);
        reverseBtn.setVisible(isPl);
        upBtn.setVisible(isPl);
        downBtn.setVisible(isPl);
        removeBtn.setVisible(isPl);
        addSongBtn.setVisible(view == null);
        editRuleBtn.setVisible(view != null && view.isSmart());
        int sel = table.getSelectedRowCount();
        upBtn.setEnabled(sel == 1);
        downBtn.setEnabled(sel == 1);
        removeBtn.setEnabled(sel > 0);
        playViewBtn.setEnabled(tableModel.getRowCount() > 0);
        boolean many = isPl && view.size() > 1;
        shuffleBtn.setEnabled(many);
        reverseBtn.setEnabled(many);
    }

    void refreshQueue() {
        queueModel.clear();
        for (Song s : player.getUpNext()) queueModel.addElement(s);
        historyModel.clear();
        int n = 0;
        for (Song s : player.getHistory()) {
            historyModel.addElement(s);
            if (++n == 30) break;
        }
    }

    private void refreshPlayer() {
        Song s = player.getCurrent();
        if (s == null) {
            npTitle.setText("Nothing playing");
            npArtist.setText("Double-click a song to start");
            timeLeft.setText("0:00");
            timeRight.setText("0:00");
            progress.setFraction(0);
        } else {
            npTitle.setText(s.getTitle());
            String from = player.getPlaylist() != null && player.getPlaylist().size() > 0
                    && player.getPlaylist().getSongs().indexOf(s) >= 0 ? "   ·   " + player.getPlaylist().getName() : "";
            npArtist.setText(s.getArtist() + from);
            int dur = spotifyLength > 0 ? spotifyLength : s.getDurationSeconds();
            int shown = Math.min(elapsed, dur);
            timeLeft.setText(Song.formatTime(shown));
            timeRight.setText(Song.formatTime(dur));
            progress.setFraction(shown / (double) dur);
        }
        playBtn.setIcon(playing ? pauseIcon : playIcon);
        table.repaint();
        nav.repaint();
    }

    /** Updates every Spotify label, button, and menu. Called by SpotifyController too. */
    void refreshSpotifyUi() {
        boolean on = spotify.isConnected();
        if (!on) {
            spotifySideStatus.setText("Not connected");
            spotifyBtn.setText("Connect");
            spotifyBadge.setText(" ");
        } else {
            String who = spotify.user() != null ? spotify.user() : "connected";
            spotifySideStatus.setText(who + (spotify.isPlaybackOn() ? "  ·  playback on" : "  ·  playback off"));
            spotifyBtn.setText("Spotify options");
            spotifyBadge.setText(spotify.isPlaybackOn() ? "● Playing through Spotify" : "Spotify playback off");
            spotifyBadge.setForeground(spotify.isPlaybackOn() ? Theme.SPOTIFY : Theme.MUTED);
        }
        rebuildSpotifyMenu();
    }

    void markDirty() {
        player.resync(); // a change may have moved songs in the playing playlist
        unsaved = true;
        setTitle("Music Playlist Manager  *");
    }

    /** Called after Spotify adds songs or playlists. */
    void libraryChanged() {
        markDirty();
        refreshNav();
        refreshTable(-1);
    }

    void setStatus(String msg, boolean error) {
        statusLabel.setText(msg);
        statusLabel.setForeground(error ? Theme.DANGER : Theme.MUTED);
        statusLabel.setToolTipText(msg);
        if (statusClear != null) statusClear.stop();
        statusClear = new Timer(error ? 12000 : 6000, e -> statusLabel.setText(" "));
        statusClear.setRepeats(false);
        statusClear.start();
    }

    // =====================================================================
    //  Playback
    // =====================================================================

    private void playRow(int row) {
        if (row < 0 || row >= tableModel.getRowCount()) return;
        if (view != null) {
            player.play(view, tableModel.getPosition(row));
        } else {
            // Playing from All Songs: copy the rows on screen into a temporary playlist
            libraryPlaylist = new Playlist("All Songs");
            for (int r = 0; r < tableModel.getRowCount(); r++) libraryPlaylist.add(tableModel.getSong(r));
            player.play(libraryPlaylist, row);
        }
        songChanged();
    }

    private void playView() {
        if (tableModel.getRowCount() == 0) return;
        playRow(0);
    }

    private void togglePlay() {
        if (player.getCurrent() == null) {
            int r = table.getSelectedRow();
            playRow(r >= 0 ? r : 0);
            return;
        }
        if (spotifyDetached && !playing) {
            // Spotify was switched to another song in its own app: take over again from the start
            restartCurrent();
            return;
        }
        playing = !playing;
        spotify.setPaused(!playing);
        refreshPlayer();
    }

    private void restartCurrent() {
        elapsed = 0;
        playing = true;
        resetSpotifyFollow();
        spotify.play(player.getCurrent());
        refreshPlayer();
    }

    private void resetSpotifyFollow() {
        spotifyConfirmed = false;
        lastSpotifyProgress = 0;
        spotifyLength = 0;
        spotifyDetached = false;
    }

    private void next() {
        player.next();
        songChanged();
    }

    private void previous() {
        if (player.getCurrent() != null && (elapsed > 3 || player.getHistory().isEmpty())) {
            // Like most music apps: Previous restarts the song if it's been playing a few seconds
            restartCurrent();
            return;
        }
        if (player.getHistory().isEmpty()) return;
        player.previous();
        songChanged();
    }

    /** Everything that should happen when a different song starts (or playback stops). */
    private void songChanged() {
        elapsed = 0;
        resetSpotifyFollow();
        playing = player.getCurrent() != null;
        refreshPlayer();
        refreshQueue();
        spotify.play(player.getCurrent());
        if (player.getCurrent() == null) setStatus("Reached the end. Turn on Repeat to keep going.", false);
    }

    private void tick() {
        Song s = player.getCurrent();
        if (!playing || s == null) return;
        elapsed++;
        int dur = spotifyLength > 0 ? spotifyLength : s.getDurationSeconds();
        // With Spotify, wait for Spotify to say the song ended (spotifySync), because
        // its clock is the real one. The +8 is a backup in case Spotify stops answering.
        boolean followSpotify = spotify.isPlaybackOn() && s.isOnSpotify();
        if (elapsed >= dur && (!followSpotify || elapsed >= dur + 8)) {
            next(); // the song finished: move on automatically
            return;
        }
        int shown = Math.min(elapsed, dur);
        timeLeft.setText(Song.formatTime(shown));
        progress.setFraction(shown / (double) dur);
    }

    /**
     * Called every few seconds with what Spotify is actually doing.
     * Keeps our progress bar and play/pause state matching Spotify, and moves to the
     * next song when Spotify's song really ends.
     */
    void spotifySync(SpotifyClient.PlaybackState st) {
        Song cur = player.getCurrent();
        if (cur == null || !cur.isOnSpotify() || !spotify.isPlaybackOn() || spotifyDetached) return;
        boolean sameSong = st != null && st.active && cur.getSpotifyUri().equals(st.uri);
        // Use Spotify's real track length: the length saved in our library can be a little off
        if (sameSong && st.durationMs > 0) spotifyLength = (int) Math.round(st.durationMs / 1000.0);
        int dur = spotifyLength > 0 ? spotifyLength : cur.getDurationSeconds();
        boolean wasNearEnd = spotifyConfirmed && lastSpotifyProgress >= dur - 12;

        if (sameSong) {
            int prog = (int) (st.progressMs / 1000);
            boolean stoppedAtEnd = !st.isPlaying && (prog <= 1 || prog >= dur - 2);
            boolean startedOver = st.isPlaying && prog + 10 < lastSpotifyProgress; // Spotify's Repeat looped it
            if (wasNearEnd && (stoppedAtEnd || startedOver)) {
                spotify.log("Song ended on Spotify -> Next");
                next();
                return;
            }
            spotifyConfirmed = true;
            lastSpotifyProgress = prog;
            elapsed = prog;
            playing = st.isPlaying; // follows pause/play pressed in the Spotify app too
            refreshPlayer();
            return;
        }
        if (!spotifyConfirmed) return; // Spotify hasn't started our song yet
        if (wasNearEnd) {
            spotify.log("Spotify moved on after our song ended -> Next");
            next(); // our song ended and Spotify moved on (or stopped)
            return;
        }
        spotify.log("Spotify switched to something else mid-song -> stepping aside");
        // Someone chose something else in the Spotify app: stop following until Play is pressed here
        spotifyDetached = true;
        playing = false;
        refreshPlayer();
        setStatus("Spotify is playing something else. Press Play here to switch back.", false);
    }

    private void setRepeat(boolean on) {
        player.setRepeat(on);
        repeatItem.setSelected(on);
        repeatBtn.setColors(on ? new Color(0x2C2850) : new Color(0, 0, 0, 0), Theme.HOVER, on ? Theme.ACCENT : Theme.MUTED);
        setStatus("Repeat " + (on ? "on" : "off"), false);
    }

    // =====================================================================
    //  Song and playlist actions
    // =====================================================================

    private Song[] selectedSongs() {
        int[] rows = table.getSelectedRows();
        Song[] out = new Song[rows.length];
        for (int i = 0; i < rows.length; i++) out[i] = tableModel.getSong(rows[i]);
        return out;
    }

    Song singleSelectedSong() {
        return table.getSelectedRowCount() == 1 ? tableModel.getSong(table.getSelectedRow()) : null;
    }

    private void enqueueSelected() {
        Song[] songs = selectedSongs();
        if (songs.length == 0) return;
        for (Song s : songs) player.enqueue(s);
        refreshQueue();
        setStatus("Added " + plural(songs.length, "song") + " to Up Next", false);
    }

    private void addSelectedTo(Playlist target) {
        addSongsTo(target, selectedSongs());
    }

    private void addSongsTo(Playlist target, Song[] songs) {
        if (songs.length == 0 || target == null || target.isSmart()) return;
        Song[] before = target.snapshot();
        for (Song s : songs) target.add(s);
        recordEdit(new UndoManager.PlaylistOrderEdit("Add " + plural(songs.length, "song") + " to " + target.getName(), target, before));
        markDirty();
        refreshNav();
        if (target == view) refreshTable(-1);
        setStatus("Added " + plural(songs.length, "song") + " to " + target.getName(), false);
    }

    private void removeSelectedFromPlaylist() {
        if (view == null || view.isSmart()) return;
        int[] rows = table.getSelectedRows();
        if (rows.length == 0) return;
        int[] positions = new int[rows.length];
        for (int i = 0; i < rows.length; i++) positions[i] = tableModel.getPosition(rows[i]);
        java.util.Arrays.sort(positions);
        Song[] before = view.snapshot();
        for (int i = positions.length - 1; i >= 0; i--) view.removeAt(positions[i]); // back to front
        recordEdit(new UndoManager.PlaylistOrderEdit("Remove " + plural(positions.length, "song") + " from " + view.getName(), view, before));
        player.resync();
        markDirty();
        refreshNav();
        refreshTable(-1);
        setStatus("Removed " + plural(positions.length, "song") + " from " + view.getName(), false);
    }

    private void moveSelected(int delta) {
        if (view == null || view.isSmart() || table.getSelectedRowCount() != 1) return;
        int from = tableModel.getPosition(table.getSelectedRow());
        int to = from + delta;
        if (to < 0 || to >= view.size()) return;
        Song[] before = view.snapshot();
        view.move(from, to);
        recordEdit(new UndoManager.PlaylistOrderEdit("Move " + view.get(to).getTitle(), view, before));
        player.resync();
        markDirty();
        refreshTable(to);
    }

    private void shuffleView() {
        if (view == null || view.isSmart() || view.size() < 2) return;
        Song[] before = view.snapshot();
        view.shuffle(new java.util.Random());
        recordEdit(new UndoManager.PlaylistOrderEdit("Shuffle " + view.getName(), view, before));
        player.resync();
        markDirty();
        refreshTable(-1);
        setStatus("Shuffled " + view.getName(), false);
    }

    private void reverseView() {
        if (view == null || view.isSmart() || view.size() < 2) return;
        Song[] before = view.snapshot();
        view.reverse();
        recordEdit(new UndoManager.PlaylistOrderEdit("Reverse " + view.getName(), view, before));
        player.resync();
        markDirty();
        refreshTable(-1);
        setStatus("Reversed " + view.getName(), false);
    }

    private void deleteSelectedSongs() {
        Song[] songs = selectedSongs();
        if (songs.length == 0) return;
        String what = songs.length == 1 ? "\"" + songs[0].getTitle() + "\"" : songs.length + " songs";
        if (!confirm("Delete " + what + " from your library and from every playlist?\n(You can undo this with Ctrl+Z.)")) return;
        UndoManager.Edit edit = new UndoManager.DeleteSongsEdit(lib, songs); // remembers playlists first
        for (Song s : songs) {
            lib.removeSong(s.getId());
            if (libraryPlaylist != null) libraryPlaylist.removeSong(s);
            player.forgetSong(s);
        }
        recordEdit(edit);
        player.resync();
        if (player.getCurrent() == null) playing = false;
        markDirty();
        refreshNav();
        refreshTable(-1);
        refreshQueue();
        refreshPlayer();
        setStatus("Deleted " + plural(songs.length, "song"), false);
    }

    private void addSongDialog() {
        JTextField title = new JTextField(22), artist = new JTextField(22), album = new JTextField(22),
                genre = new JTextField(22), length = new JTextField(8);
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 8);
        c.anchor = GridBagConstraints.WEST;
        String[] labels = {"Title *", "Artist *", "Album", "Genre", "Length (m:ss) *"};
        JTextField[] fields = {title, artist, album, genre, length};
        for (int i = 0; i < labels.length; i++) {
            c.gridx = 0;
            c.gridy = i;
            form.add(new JLabel(labels[i]), c);
            c.gridx = 1;
            form.add(fields[i], c);
        }
        while (true) {
            int r = JOptionPane.showConfirmDialog(this, form, "Add a Song", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) return;
            try {
                if (title.getText().isBlank() || artist.getText().isBlank()) throw new IllegalArgumentException("Title and artist are required.");
                int secs;
                try {
                    secs = Song.parseTime(length.getText());
                } catch (RuntimeException e) {
                    throw new IllegalArgumentException("Type the length like 3:45.");
                }
                if (secs <= 0) throw new IllegalArgumentException("Length must be more than 0:00.");
                Song s = lib.addSong(title.getText(), artist.getText(), album.getText(), genre.getText(), secs);
                recordEdit(new UndoManager.AddSongEdit(s));
                markDirty();
                refreshNav();
                refreshTable(-1);
                setStatus("Added " + s.getTitle(), false);
                return;
            } catch (IllegalArgumentException e) {
                showError(e.getMessage());
            }
        }
    }

    Playlist newPlaylist() {
        String name = (String) JOptionPane.showInputDialog(this, "Playlist name:", "New Playlist",
                JOptionPane.PLAIN_MESSAGE, null, null, "");
        if (name == null || name.isBlank()) return null;
        try {
            Playlist p = lib.createPlaylist(name);
            recordEdit(new UndoManager.CreatePlaylistEdit(p));
            markDirty();
            refreshNav();
            showView(p);
            return p;
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
            return null;
        }
    }

    private void renamePlaylist(Playlist p) {
        String name = (String) JOptionPane.showInputDialog(this, "New name:", "Rename Playlist",
                JOptionPane.PLAIN_MESSAGE, null, null, p.getName());
        if (name == null || name.isBlank() || name.trim().equals(p.getName())) return;
        try {
            String old = p.getName();
            lib.renamePlaylist(old, name);
            recordEdit(new UndoManager.RenamePlaylistEdit(p, old));
            markDirty();
            refreshNav();
            if (view == p) refreshHeader();
            refreshPlayer();
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
        }
    }

    private void deletePlaylist(Playlist p) {
        if (!confirm("Delete the playlist \"" + p.getName() + "\"?\n(The songs stay in your library.)")) return;
        lib.deletePlaylist(p.getName());
        recordEdit(new UndoManager.DeletePlaylistEdit(p));
        player.forgetPlaylist(p);
        markDirty();
        if (view == p) view = null;
        refreshNav();
        showView(view);
        refreshPlayer();
    }

    private void showStats() {
        int total = 0;
        for (Song s : lib.allSongsSorted()) total += s.getDurationSeconds();
        int n = lib.songCount();
        int balanced = 0;
        for (int k = n; k > 0; k /= 2) balanced++;
        String text = String.format(
                "Songs in library ........ %d%n"
                        + "Artists ................. %d%n"
                        + "Playlists ............... %d%n"
                        + "Total length ............ %s%n"
                        + "Linked to Spotify ....... %d%n%n"
                        + "Hash table buckets ...... %d%n"
                        + "Title BST height ........ %d  (balanced would be %d)%n"
                        + "Up Next queue size ...... %d%n"
                        + "History stack size ...... %d%n"
                        + "Undo stack size ......... %d%n"
                        + "Redo stack size ......... %d%n",
                n, lib.artists().size(), lib.playlistCount(), Song.formatTime(total), lib.spotifySongCount(),
                lib.hashCapacity(), lib.bstHeight(), balanced, player.getUpNext().size(), player.getHistory().size(),
                undo.undoSize(), undo.redoSize());
        JTextArea ta = new JTextArea(text);
        ta.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        ta.setEditable(false);
        ta.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JOptionPane.showMessageDialog(this, ta, "Data Structure Stats", JOptionPane.PLAIN_MESSAGE);
    }

    private void showShortcuts() {
        String m = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() == java.awt.event.InputEvent.META_DOWN_MASK ? "Cmd" : "Ctrl";
        showInfo("Double-click a song ............ play it\n"
                + m + "+Z / " + m + "+Y .............. undo / redo\n"
                + "Space ........................... play / pause\n"
                + m + "+Right / " + m + "+Left ........ next / previous\n"
                + m + "+U ............................ add selected to Up Next\n"
                + m + "+F ............................ search\n"
                + m + "+N ............................ new playlist\n"
                + m + "+S ............................ save\n"
                + "Alt+Up / Alt+Down ......... move song in playlist\n"
                + "Delete ........................... remove from playlist\n"
                + "Right-click a song ........... more options");
    }

    private void save() {
        try {
            storage.save(lib);
            unsaved = false;
            setTitle("Music Playlist Manager");
            setStatus("Saved", false);
        } catch (IOException e) {
            showError("Save failed: " + e.getMessage());
        }
    }

    private void exitApp() {
        if (unsaved) {
            try {
                storage.save(lib);
            } catch (IOException e) {
                if (!confirm("Couldn't save your changes (" + e.getMessage() + ").\nQuit anyway?")) return;
            }
        }
        spotify.shutdown();
        dispose();
        System.exit(0);
    }

    // ----- Smart playlists -----

    /** Creates a smart playlist (existing == null) or changes an existing one's rule. */
    void smartPlaylistDialog(Playlist existing) {
        JTextField name = new JTextField(existing == null ? "" : existing.getName(), 22);
        JComboBox<SmartRule.Type> type = new JComboBox<>(SmartRule.Type.values());
        JComboBox<String> value = new JComboBox<>();
        value.setEditable(true);
        JTextField valueEditor = (JTextField) value.getEditor().getEditorComponent();
        JLabel preview = new JLabel(" ");
        preview.setFont(Theme.font(Font.BOLD, 13f));

        Runnable updatePreview = () -> {
            try {
                SmartRule r = SmartRule.of((SmartRule.Type) type.getSelectedItem(), valueEditor.getText());
                int n = lib.matching(r).size();
                preview.setText(n + (n == 1 ? " song matches right now" : " songs match right now"));
                preview.setForeground(n > 0 ? Theme.SPOTIFY : Theme.MUTED);
            } catch (IllegalArgumentException e) {
                preview.setText(e.getMessage());
                preview.setForeground(Theme.MUTED);
            }
        };
        Runnable fillChoices = () -> {
            SmartRule.Type t = (SmartRule.Type) type.getSelectedItem();
            value.removeAllItems();
            String[] options = new String[0];
            if (t == SmartRule.Type.GENRE) options = sortedNames(lib.genres());
            else if (t == SmartRule.Type.ARTIST) options = sortedNames(lib.artists());
            else if (t.isTime()) options = new String[]{"3:00", "3:30", "4:00", "5:00"};
            for (String o : options) value.addItem(o);
            valueEditor.setText(options.length > 0 ? options[0] : "");
            value.setEnabled(t.needsValue());
        };
        type.addActionListener(e -> {
            fillChoices.run();
            updatePreview.run();
        });
        value.addActionListener(e -> updatePreview.run());
        valueEditor.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { SwingUtilities.invokeLater(updatePreview); }
            public void removeUpdate(DocumentEvent e) { SwingUtilities.invokeLater(updatePreview); }
            public void changedUpdate(DocumentEvent e) { SwingUtilities.invokeLater(updatePreview); }
        });
        if (existing != null) {
            type.setSelectedItem(existing.getRule().getType());
            fillChoices.run();
            valueEditor.setText(existing.getRule().valueText());
        } else {
            type.setSelectedItem(SmartRule.Type.GENRE);
            fillChoices.run();
        }
        updatePreview.run();

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 4, 5, 8);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        int row = 0;
        if (existing == null) {
            c.gridx = 0; c.gridy = row; form.add(new JLabel("Name"), c);
            c.gridx = 1; form.add(name, c);
            row++;
        }
        c.gridx = 0; c.gridy = row; form.add(new JLabel("Songs where"), c);
        c.gridx = 1; form.add(type, c);
        row++;
        c.gridx = 0; c.gridy = row; form.add(new JLabel("Value"), c);
        c.gridx = 1; form.add(value, c);
        row++;
        c.gridx = 1; c.gridy = row; form.add(preview, c);
        row++;
        JLabel hint = new JLabel("The playlist updates by itself whenever your library changes.");
        hint.setForeground(Theme.MUTED);
        c.gridx = 0; c.gridy = row; c.gridwidth = 2; form.add(hint, c);

        String title = existing == null ? "New Smart Playlist" : "Edit Rule: " + existing.getName();
        while (true) {
            int r = JOptionPane.showConfirmDialog(this, form, title, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) return;
            try {
                SmartRule rule = SmartRule.of((SmartRule.Type) type.getSelectedItem(), valueEditor.getText());
                Playlist p;
                if (existing == null) {
                    if (name.getText().isBlank()) throw new IllegalArgumentException("Give the playlist a name.");
                    p = lib.createSmartPlaylist(name.getText(), rule);
                    recordEdit(new UndoManager.CreatePlaylistEdit(p));
                } else {
                    p = existing;
                    SmartRule old = p.getRule();
                    lib.setSmartRule(p, rule);
                    recordEdit(new UndoManager.SmartRuleEdit(p, old));
                }
                markDirty();
                refreshNav();
                showView(p);
                setStatus(p.getName() + ": " + plural(p.size(), "song"), false);
                return;
            } catch (IllegalArgumentException e) {
                showError(e.getMessage());
            }
        }
    }

    private static String[] sortedNames(DoublyLinkedList<String> names) {
        String[] arr = names.toArray(new String[0]);
        java.util.Arrays.sort(arr, String.CASE_INSENSITIVE_ORDER);
        return arr;
    }

    // ----- Drag and drop -----

    /** What's being dragged: the songs' positions in the list on screen, and the songs themselves. */
    private static final class SongDrag {
        final int[] positions;
        final Song[] songs;

        SongDrag(int[] positions, Song[] songs) {
            this.positions = positions;
            this.songs = songs;
        }
    }

    private static final java.awt.datatransfer.DataFlavor SONGS_FLAVOR =
            new java.awt.datatransfer.DataFlavor(SongDrag.class, "Music Playlist Manager songs");
    private SongDrag currentDrag; // set while songs from the table are being dragged

    /**
     * Drag rows up and down to reorder a playlist, or drop them on a playlist in the sidebar to add them.
     * Uses a private data type, so dragging songs into the search box or other apps does nothing.
     */
    private void setupDragAndDrop() {
        table.setDragEnabled(true);
        table.setDropMode(DropMode.INSERT_ROWS);
        javax.swing.UIManager.put("Table.dropLineColor", Theme.ACCENT);
        javax.swing.UIManager.put("Table.dropLineShortColor", Theme.ACCENT);
        table.setTransferHandler(new TransferHandler() {
            @Override
            public int getSourceActions(JComponent c) {
                return MOVE;
            }

            @Override
            protected java.awt.datatransfer.Transferable createTransferable(JComponent c) {
                int[] rows = table.getSelectedRows();
                if (rows.length == 0) return null;
                int[] pos = new int[rows.length];
                Song[] songs = new Song[rows.length];
                for (int i = 0; i < rows.length; i++) {
                    pos[i] = tableModel.getPosition(rows[i]);
                    songs[i] = tableModel.getSong(rows[i]);
                }
                currentDrag = new SongDrag(pos, songs);
                return songTransferable(currentDrag);
            }

            @Override
            protected void exportDone(JComponent c, java.awt.datatransfer.Transferable t, int action) {
                currentDrag = null;
            }

            @Override
            public boolean canImport(TransferSupport s) {
                // currentDrag is only set while dragging rows from our own table
                return s.isDrop() && currentDrag != null && canReorderHere();
            }

            @Override
            public boolean importData(TransferSupport s) {
                if (!canImport(s)) return false;
                int target = ((JTable.DropLocation) s.getDropLocation()).getRow();
                return reorder(currentDrag.positions, target);
            }
        });

        nav.setDropMode(DropMode.ON);
        nav.setTransferHandler(new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport s) {
                if (!s.isDrop() || currentDrag == null) return false;
                return dropTarget(((JList.DropLocation) s.getDropLocation()).getIndex()) != null;
            }

            @Override
            public boolean importData(TransferSupport s) {
                if (!canImport(s)) return false;
                Playlist target = dropTarget(((JList.DropLocation) s.getDropLocation()).getIndex());
                addSongsTo(target, currentDrag.songs);
                return true;
            }
        });
    }

    /** The sidebar playlist under the mouse that songs can be dropped on, or null. */
    private Playlist dropTarget(int index) {
        if (index < 0 || index >= navModel.size()) return null;
        Object o = navModel.get(index);
        if (!(o instanceof Playlist)) return null;
        Playlist p = (Playlist) o;
        return p.isSmart() || p == view ? null : p;
    }

    private static java.awt.datatransfer.Transferable songTransferable(SongDrag drag) {
        return new java.awt.datatransfer.Transferable() {
            public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() {
                return new java.awt.datatransfer.DataFlavor[]{SONGS_FLAVOR};
            }

            public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor f) {
                return SONGS_FLAVOR.equals(f);
            }

            public Object getTransferData(java.awt.datatransfer.DataFlavor f)
                    throws java.awt.datatransfer.UnsupportedFlavorException {
                if (!isDataFlavorSupported(f)) throw new java.awt.datatransfer.UnsupportedFlavorException(f);
                return drag;
            }
        };
    }

    /** Rows can be dragged to reorder only in a normal playlist with no search filter. */
    private boolean canReorderHere() {
        return view != null && !view.isSmart() && search.getText().trim().isEmpty();
    }

    /**
     * Moves the songs at these playlist positions so they land, in the same order, at the
     * drop point (a row boundary, 0..size). Uses the doubly linked list's removeAt and insertAt.
     * Returns false if nothing moved.
     */
    boolean reorder(int[] positions, int target) {
        if (!canReorderHere() || positions.length == 0) return false;
        int[] pos = positions.clone();
        java.util.Arrays.sort(pos);
        Song[] before = view.snapshot();
        Song[] moving = new Song[pos.length];
        int insertAt = target;
        for (int i = 0; i < pos.length; i++) {
            moving[i] = before[pos[i]];
            if (pos[i] < target) insertAt--; // rows above the drop point shift up when removed
        }
        for (int i = pos.length - 1; i >= 0; i--) view.removeAt(pos[i]); // back to front keeps positions valid
        for (int i = 0; i < moving.length; i++) view.insert(insertAt + i, moving[i]);
        if (java.util.Arrays.equals(view.snapshot(), before)) return false; // dropped where they already were
        recordEdit(new UndoManager.PlaylistOrderEdit("Move " + (moving.length == 1 ? moving[0].getTitle()
                : moving.length + " songs"), view, before));
        markDirty();
        refreshTable(-1);
        table.setRowSelectionInterval(insertAt, insertAt + moving.length - 1);
        return true;
    }

    // ----- Undo / Redo -----

    /** Saves a change on the undo stack (called after every change). */
    void recordEdit(UndoManager.Edit e) {
        undo.record(e);
        refreshUndo();
    }

    private void doUndo() {
        try {
            String what = undo.undo();
            if (what == null) {
                setStatus("Nothing to undo", false);
                return;
            }
            afterUndoRedo();
            setStatus("Undid: " + what, false);
        } catch (IllegalStateException e) {
            showError(e.getMessage());
        }
    }

    private void doRedo() {
        try {
            String what = undo.redo();
            if (what == null) {
                setStatus("Nothing to redo", false);
                return;
            }
            afterUndoRedo();
            setStatus("Redid: " + what, false);
        } catch (IllegalStateException e) {
            showError(e.getMessage());
        }
    }

    /** Makes the screen and the player match the library after an undo or redo. */
    private void afterUndoRedo() {
        // The player must never hold songs or playlists that the undo removed
        if (libraryPlaylist != null) {
            for (Song s : libraryPlaylist.snapshot()) {
                if (lib.getSong(s.getId()) != s) libraryPlaylist.removeSong(s);
            }
        }
        player.forgetSongsNotIn(lib);
        Playlist pp = player.getPlaylist();
        if (pp != null && pp != libraryPlaylist && lib.getPlaylist(pp.getName()) != pp) player.forgetPlaylist(pp);
        player.resync();
        if (player.getCurrent() == null) playing = false;
        if (view != null && lib.getPlaylist(view.getName()) != view) view = null; // its playlist was removed
        markDirty();
        refreshNav();
        showViewKeepSearch();
        refreshQueue();
        refreshPlayer();
        refreshUndo();
    }

    private void showViewKeepSearch() {
        search.setHint(view == null ? "Search titles..." : "Filter this playlist...");
        refreshTable(-1);
        selectNav(view);
    }

    /** Updates the Undo/Redo buttons and menu items with what they would do. */
    void refreshUndo() {
        String u = undo.undoName();
        String r = undo.redoName();
        undoBtn.setEnabled(u != null);
        redoBtn.setEnabled(r != null);
        undoBtn.setToolTipText(u != null ? "Undo: " + u : "Nothing to undo");
        redoBtn.setToolTipText(r != null ? "Redo: " + r : "Nothing to redo");
        undoItem.setText(u != null ? "Undo " + u : "Undo");
        redoItem.setText(r != null ? "Redo " + r : "Redo");
        undoItem.setEnabled(u != null);
        redoItem.setEnabled(r != null);
    }

    // ----- right-click menu for songs -----

    private JPopupMenu songPopup() {
        JPopupMenu m = new JPopupMenu();
        Song[] songs = selectedSongs();
        m.add(item(songs.length == 1 ? "Play" : "Play First Selected", () -> playRow(table.getSelectedRow())));
        m.add(item("Add to Up Next", this::enqueueSelected));
        JMenu addTo = new JMenu("Add to Playlist");
        addTo.setForeground(Theme.TEXT);
        addTo.getPopupMenu().setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        for (Playlist p : lib.allPlaylists()) {
            if (p == view || p.isSmart()) continue;
            addTo.add(item(p.getName(), () -> addSelectedTo(p)));
        }
        addTo.addSeparator();
        addTo.add(item("New Playlist...", () -> {
            Song[] keep = selectedSongs();
            Playlist p = newPlaylist();
            if (p != null) {
                Song[] before = p.snapshot();
                for (Song s : keep) p.add(s);
                recordEdit(new UndoManager.PlaylistOrderEdit("Add " + plural(keep.length, "song") + " to " + p.getName(), p, before));
                libraryChanged();
                refreshTable(-1);
            }
        }));
        m.add(addTo);
        if (view != null && !view.isSmart()) m.add(item("Remove from This Playlist", this::removeSelectedFromPlaylist));
        if (songs.length == 1 && spotify.isConnected()) {
            m.addSeparator();
            m.add(item(songs[0].isOnSpotify() ? "Re-link to Spotify..." : "Link to Spotify...", () -> spotify.linkSong(songs[0])));
        }
        m.addSeparator();
        JMenuItem del = item("Delete from Library...", this::deleteSelectedSongs);
        del.setForeground(Theme.DANGER);
        m.add(del);
        return m;
    }

    // =====================================================================
    //  Small helpers
    // =====================================================================

    private static String plural(int n, String word) {
        return n + " " + word + (n == 1 ? "" : "s");
    }

    private static void stretch(JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
    }

    private static JMenu menu(String name) {
        JMenu m = new JMenu(name);
        m.setForeground(Theme.TEXT);
        m.getPopupMenu().setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        return m;
    }

    static JMenuItem item(String text, Runnable action) {
        return item(text, null, action);
    }

    static JMenuItem item(String text, KeyStroke key, Runnable action) {
        JMenuItem it = new JMenuItem(text);
        if (key != null) it.setAccelerator(key);
        it.addActionListener(e -> action.run());
        return it;
    }

    private static void bind(JComponent c, int when, String key, String name, Runnable r) {
        c.getInputMap(when).put(KeyStroke.getKeyStroke(key), name);
        c.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
    }

    void showError(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Music Playlist Manager", JOptionPane.ERROR_MESSAGE);
    }

    void showInfo(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Music Playlist Manager", JOptionPane.INFORMATION_MESSAGE);
    }

    boolean confirm(String msg) {
        return JOptionPane.showConfirmDialog(this, msg, "Music Playlist Manager",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    boolean isNowPlayingRow(int row) {
        Song cur = player.getCurrent();
        if (cur == null) return false;
        Song s = tableModel.getSong(row);
        if (!s.equals(cur)) return false;
        Playlist pl = player.getPlaylist();
        if (view != null && pl == view) return tableModel.getPosition(row) == player.getPlaylistIndex();
        return true;
    }

    // =====================================================================
    //  Renderers and little components
    // =====================================================================

    private final class NavRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
            JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, sel, false);
            l.setOpaque(true);
            l.setIcon(null);
            if (value == HEADER || value == SMART_HEADER) {
                l.setText((String) value);
                l.setFont(Theme.font(Font.BOLD, 11f));
                l.setForeground(Theme.MUTED);
                l.setBackground(Theme.SIDEBAR);
                l.setBorder(BorderFactory.createEmptyBorder(18, 10, 6, 10));
                return l;
            }
            String name;
            int count;
            if (value == ALL_SONGS) {
                name = "All Songs";
                count = lib.songCount();
            } else {
                Playlist p = (Playlist) value;
                name = p.getName();
                count = p.size();
            }
            boolean nowPlaying = player.getCurrent() != null && player.getPlaylist() != null
                    && (value == player.getPlaylist() || (value == ALL_SONGS && player.getPlaylist() == libraryPlaylist));
            l.setText("<html>" + esc(name) + "&nbsp;&nbsp;<font color='#9AA0AE'>" + count + "</font></html>");
            l.setFont(Theme.font(value == ALL_SONGS ? Font.BOLD : Font.PLAIN, 13.5f));
            l.setForeground(nowPlaying ? Theme.ACCENT : Theme.TEXT);
            l.setBackground(sel ? Theme.SELECT : Theme.SIDEBAR);
            l.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
            return l;
        }
    }

    private final class SongCellRenderer extends DefaultTableCellRenderer {
        private final MediaIcon nowIcon = new MediaIcon(MediaIcon.Type.PLAY, 12, Theme.ACCENT);
        private final MediaIcon dot = new MediaIcon(MediaIcon.Type.DOT, 14, Theme.SPOTIFY);

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, value, sel, false, row, col);
            boolean now = isNowPlayingRow(row);
            l.setBackground(sel ? Theme.SELECT : (row % 2 == 0 ? Theme.BG : Theme.ROW_ALT));
            l.setForeground(now ? Theme.ACCENT : (col == SongTableModel.COL_TITLE ? Theme.TEXT : Theme.MUTED));
            l.setFont(Theme.font(now || col == SongTableModel.COL_TITLE ? (now ? Font.BOLD : Font.PLAIN) : Font.PLAIN, 13.5f));
            l.setIcon(null);
            l.setToolTipText(null);
            l.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
            l.setHorizontalAlignment(SwingConstants.LEFT);
            if (col == SongTableModel.COL_NUM) {
                l.setHorizontalAlignment(SwingConstants.CENTER);
                if (now) {
                    l.setText("");
                    l.setIcon(nowIcon);
                }
            } else if (col == SongTableModel.COL_TIME) {
                l.setHorizontalAlignment(SwingConstants.RIGHT);
            } else if (col == SongTableModel.COL_SPOTIFY) {
                l.setText("");
                l.setHorizontalAlignment(SwingConstants.CENTER);
                if (Boolean.TRUE.equals(value)) {
                    l.setIcon(dot);
                    l.setToolTipText("Linked to Spotify");
                }
            }
            return l;
        }
    }

    private static final class HeaderRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, value, false, false, row, col);
            l.setText(value == null ? "" : value.toString().toUpperCase());
            l.setFont(Theme.font(Font.BOLD, 11f));
            l.setForeground(Theme.MUTED);
            l.setBackground(Theme.BG);
            l.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
            l.setHorizontalAlignment(col == SongTableModel.COL_TIME ? SwingConstants.RIGHT
                    : col == SongTableModel.COL_NUM ? SwingConstants.CENTER : SwingConstants.LEFT);
            return l;
        }
    }

    private static final class SmallSongRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
            JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, sel, false);
            Song s = (Song) value;
            l.setText("<html><b>" + esc(s.getTitle()) + "</b><br><font color='#9AA0AE'>" + esc(s.getArtist())
                    + "  ·  " + Song.formatTime(s.getDurationSeconds()) + "</font></html>");
            l.setBackground(sel ? Theme.SELECT : Theme.SIDEBAR);
            l.setForeground(Theme.TEXT);
            l.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
            return l;
        }
    }

    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** A thin rounded progress bar. */
    private static final class ProgressBar extends JComponent {
        private double fraction;

        ProgressBar() {
            setPreferredSize(new Dimension(400, 14));
        }

        void setFraction(double f) {
            fraction = Math.max(0, Math.min(1, f));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int h = 5;
            int y = (getHeight() - h) / 2;
            g2.setColor(new Color(0x3A3F4C));
            g2.fillRoundRect(0, y, getWidth(), h, h, h);
            g2.setColor(Theme.ACCENT);
            g2.fillRoundRect(0, y, (int) Math.round(getWidth() * fraction), h, h, h);
            g2.dispose();
        }
    }

    /** A text field that shows grey hint text while it's empty. */
    static final class HintTextField extends JTextField {
        private String hint = "";

        void setHint(String h) {
            hint = h;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty()) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setColor(Theme.MUTED);
                g2.setFont(getFont());
                Insets in = getInsets();
                g2.drawString(hint, in.left, (getHeight() + g2.getFontMetrics().getAscent() - g2.getFontMetrics().getDescent()) / 2);
                g2.dispose();
            }
        }
    }

    static Cursor waitCursor() {
        return Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR);
    }
}
