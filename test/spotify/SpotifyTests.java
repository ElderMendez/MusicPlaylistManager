package spotify;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Tests the Spotify code against a FAKE Spotify server running on this computer,
 * so the tests need no internet, no account, and never touch real Spotify.
 */
public class SpotifyTests {

    private int passed;
    private int failed;

    // What the fake server saw
    private String lastChallenge;
    private final List<String> playCalls = new ArrayList<>();
    private boolean expireNextMe = false;
    private int refreshCount = 0;
    private boolean playerIdle = false;
    private String base;

    /** Returns {passed, failed}. */
    public static int[] run() throws Exception {
        SpotifyTests t = new SpotifyTests();
        t.all();
        return new int[]{t.passed, t.failed};
    }

    private void check(boolean cond, String name) {
        if (cond) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }

    private void all() throws Exception {
        testJson();
        testPkce();

        int apiPort = freePort();
        int loginPort = freePort();
        base = "http://127.0.0.1:" + apiPort;
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", apiPort), 0);
        server.createContext("/", this::handle);
        server.start();
        try {
            Path dir = Files.createTempDirectory("spotify-test");
            SpotifyAuth auth = new SpotifyAuth(dir, base, loginPort);
            check(!auth.isLoggedIn(), "Starts logged out");
            boolean rejected = false;
            try { auth.setClientId("not a client id!"); } catch (IllegalArgumentException e) { rejected = true; }
            check(rejected, "Rejects a bad Client ID");
            auth.setClientId("abcdef0123456789abcdef0123456789");

            // ---- full browser login, with a fake "browser" that follows the redirect ----
            auth.login(url -> new Thread(() -> fakeBrowser(url)).start(), 10);
            check(auth.isLoggedIn(), "Logged in after browser flow");
            check(Files.exists(dir.resolve("spotify_token.properties")), "Token saved to file");

            SpotifyAuth reloaded = new SpotifyAuth(dir, base, loginPort);
            check(reloaded.isLoggedIn() && "abcdef0123456789abcdef0123456789".equals(reloaded.getClientId()),
                    "Login and Client ID survive a restart");

            SpotifyClient client = new SpotifyClient(auth, base + "/v1");

            // ---- expired token -> automatic refresh ----
            expireNextMe = true;
            check("Elder M".equals(client.whoAmI()), "whoAmI after automatic token refresh");
            check(refreshCount == 1, "Refreshed exactly once");

            // ---- playlists (two pages) ----
            List<SpotifyClient.SpotifyPlaylist> pls = client.myPlaylists();
            check(pls.size() == 3, "Follows 'next' to load every playlist page");
            check(pls.get(0).ownedByMe && !pls.get(1).ownedByMe, "Knows which playlists are mine");
            check(pls.get(0).trackCount == 4 && pls.get(2).trackCount == 1, "Reads track counts (new and old field names)");

            // ---- playlist items: skips episode, local file, and null ----
            List<SpotifyTrack> tracks = client.playlistTracks("pl1");
            check(tracks.size() == 2, "Only real tracks imported (got " + tracks.size() + ")");
            check(tracks.get(0).name.equals("Song, One") && tracks.get(0).artist.equals("Artist A, Artist B")
                    && tracks.get(0).durationSeconds == 215 && tracks.get(0).album.equals("Album X"), "Track fields parsed");
            check(tracks.get(1).uri.equals("spotify:track:BBB"), "Old 'track' field name still works");

            // ---- search ----
            List<SpotifyTrack> found = client.searchTracks("blinding lights", 50);
            check(found.size() == 1 && found.get(0).name.equals("Blinding Lights"), "Search results parsed");

            // ---- play with no active device -> picks a device and retries ----
            String device = client.play("spotify:track:AAA");
            check("Elder's Laptop".equals(device), "Picks an open device when none is active");
            check(playCalls.size() == 2 && playCalls.get(1).contains("device_id=dev1")
                    && playCalls.get(1).contains("{\"uris\":[\"spotify:track:AAA\"]}"), "Retries play with device_id");

            // ---- playback state (used by the window to follow Spotify) ----
            SpotifyClient.PlaybackState st = client.playbackState();
            check(st.active && st.isPlaying && st.progressMs == 61000 && "spotify:track:AAA".equals(st.uri),
                    "Reads what Spotify is playing");
            playerIdle = true;
            SpotifyClient.PlaybackState idle = client.playbackState();
            check(!idle.active && idle.uri == null, "Handles 'nothing playing' (204)");

            client.pause(); // fake server returns 403 "already paused": should not throw
            check(true, "Pause ignores 'already paused'");

            // ---- library integration ----
            app.MusicLibrary lib = new app.MusicLibrary();
            model.Song a = lib.addOrGetSpotifyTrack("spotify:track:AAA", "Song, One", "A", "", 215);
            model.Song again = lib.addOrGetSpotifyTrack("spotify:track:AAA", "Song, One", "A", "", 215);
            check(a == again && lib.songCount() == 1, "Same Spotify track isn't imported twice");
            model.Song plain = lib.addSong("Plain", "B", "", "", 100);
            lib.linkToSpotify(plain, "spotify:track:ZZZ");
            check(lib.getSongBySpotifyUri("spotify:track:ZZZ") == plain && lib.spotifySongCount() == 2, "Link a song");
            boolean dup = false;
            try { lib.linkToSpotify(plain, "spotify:track:AAA"); } catch (IllegalArgumentException e) { dup = true; }
            check(dup, "Can't link two songs to the same track");
            lib.removeSong(a.getId());
            check(lib.getSongBySpotifyUri("spotify:track:AAA") == null, "Deleting a song removes its Spotify link");

            auth.logout();
            check(!auth.isLoggedIn() && !Files.exists(dir.resolve("spotify_token.properties")), "Logout deletes the token");
        } finally {
            server.stop(0);
        }
    }

    private void testJson() {
        Object o = Json.parse("{\"a\": [1, 2.5, true, null, \"x\\\"y\\u00e9\"], \"b\": {\"c\": -3}}");
        check(Json.arr(o, "a").size() == 5, "JSON array");
        check(Json.num(Json.obj(o, "b"), "c", 0) == -3, "JSON nested number");
        check("x\"yé".equals(Json.arr(o, "a").get(4)), "JSON string escapes");
        check(Json.str(o, "missing") == null && Json.arr(o, "missing").isEmpty(), "JSON missing keys are safe");
        check(Json.quote("a\"b\\c\n").equals("\"a\\\"b\\\\c\\n\""), "JSON quote");
        boolean bad = false;
        try { Json.parse("{\"a\": }"); } catch (IllegalArgumentException e) { bad = true; }
        check(bad, "JSON rejects broken input");
    }

    private void testPkce() {
        // Expected value computed separately with Python's hashlib
        check(SpotifyAuth.codeChallenge("dBjftJeZ4CVP-mJ92K9DuqPpdTB9eKQV8UH6wC4kfTM")
                .equals("3x9UlpaQctZIoKZmogpzZoPJweoIk7-kH3sCTaGyf14"), "PKCE code challenge");
        String r = SpotifyAuth.randomString(64);
        check(r.length() == 64 && r.matches("[A-Za-z0-9]+"), "PKCE verifier format");
    }

    /** Pretends to be the browser: "logs in" and follows the redirect back to the program. */
    private void fakeBrowser(String authorizeUrl) {
        try {
            Map<String, String> q = SpotifyAuth.parseQuery(URI.create(authorizeUrl).getRawQuery());
            lastChallenge = q.get("code_challenge");
            check(q.get("scope").contains("user-modify-playback-state"), "Asks for playback permission");
            check("S256".equals(q.get("code_challenge_method")), "Uses PKCE S256");
            String redirect = q.get("redirect_uri") + "?code=good-code&state=" + SpotifyAuth.enc(q.get("state"));
            HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(redirect)).build(),
                    HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            System.out.println("fake browser failed: " + e);
        }
    }

    // ===================== the fake Spotify server =====================

    private void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        String query = ex.getRequestURI().getRawQuery();
        String method = ex.getRequestMethod();
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String authHeader = ex.getRequestHeaders().getFirst("Authorization");

        if (path.equals("/api/token")) {
            Map<String, String> f = SpotifyAuth.parseQuery(body);
            if ("authorization_code".equals(f.get("grant_type"))) {
                boolean ok = "good-code".equals(f.get("code"))
                        && SpotifyAuth.codeChallenge(f.get("code_verifier")).equals(lastChallenge)
                        && f.get("redirect_uri").startsWith("http://127.0.0.1:");
                if (!ok) { reply(ex, 400, "{\"error\":\"invalid_grant\"}"); return; }
                reply(ex, 200, "{\"access_token\":\"tok1\",\"refresh_token\":\"ref1\",\"expires_in\":3600}");
            } else {
                refreshCount++;
                reply(ex, 200, "{\"access_token\":\"tok2\",\"refresh_token\":\"ref2\",\"expires_in\":3600}");
            }
            return;
        }
        if (authHeader == null || !authHeader.startsWith("Bearer tok")) {
            reply(ex, 401, "{\"error\":{\"status\":401,\"message\":\"No token\"}}");
            return;
        }
        if (path.equals("/v1/me")) {
            if (expireNextMe) {
                expireNextMe = false;
                reply(ex, 401, "{\"error\":{\"status\":401,\"message\":\"The access token expired\"}}");
                return;
            }
            reply(ex, 200, "{\"id\":\"elder\",\"display_name\":\"Elder M\"}");
        } else if (path.equals("/v1/me/playlists")) {
            if (query != null && query.contains("page=2")) {
                reply(ex, 200, "{\"items\":[{\"id\":\"pl3\",\"name\":\"Old\",\"owner\":{\"id\":\"elder\"},"
                        + "\"tracks\":{\"total\":1}}],\"next\":null}");
            } else {
                reply(ex, 200, "{\"items\":["
                        + "{\"id\":\"pl1\",\"name\":\"Mine\",\"owner\":{\"id\":\"elder\"},\"items\":{\"total\":4}},"
                        + "{\"id\":\"pl2\",\"name\":\"Theirs\",\"owner\":{\"id\":\"someone\"},\"items\":{\"total\":9}}],"
                        + "\"next\":\"" + base + "/v1/me/playlists?limit=50&page=2\"}");
            }
        } else if (path.equals("/v1/playlists/pl1/items")) {
            reply(ex, 200, "{\"items\":["
                    + "{\"item\":{\"type\":\"track\",\"uri\":\"spotify:track:AAA\",\"name\":\"Song, One\",\"duration_ms\":215200,"
                    + "\"artists\":[{\"name\":\"Artist A\"},{\"name\":\"Artist B\"}],\"album\":{\"name\":\"Album X\"}}},"
                    + "{\"item\":{\"type\":\"episode\",\"uri\":\"spotify:episode:EEE\",\"name\":\"A podcast\",\"duration_ms\":1}},"
                    + "{\"item\":{\"type\":\"track\",\"is_local\":true,\"uri\":\"spotify:local:x\",\"name\":\"Local\",\"duration_ms\":1}},"
                    + "{\"item\":null},"
                    + "{\"track\":{\"type\":\"track\",\"uri\":\"spotify:track:BBB\",\"name\":\"Two\",\"duration_ms\":60000,"
                    + "\"artists\":[{\"name\":\"C\"}],\"album\":{\"name\":\"Y\"}}}"
                    + "],\"next\":null}");
        } else if (path.equals("/v1/search")) {
            boolean limitOk = query.contains("limit=10") && query.contains("type=track");
            reply(ex, limitOk ? 200 : 400, "{\"tracks\":{\"items\":[{\"type\":\"track\",\"uri\":\"spotify:track:BL\","
                    + "\"name\":\"Blinding Lights\",\"duration_ms\":200040,\"artists\":[{\"name\":\"The Weeknd\"}],"
                    + "\"album\":{\"name\":\"After Hours\"}}]}}");
        } else if (path.equals("/v1/me/player/play") && method.equals("PUT")) {
            playCalls.add((query == null ? "" : query) + " " + body);
            if (query == null || !query.contains("device_id")) {
                reply(ex, 404, "{\"error\":{\"status\":404,\"message\":\"Player command failed: No active device found\","
                        + "\"reason\":\"NO_ACTIVE_DEVICE\"}}");
            } else {
                reply(ex, 204, "");
            }
        } else if (path.equals("/v1/me/player") && method.equals("GET")) {
            if (playerIdle) reply(ex, 204, "");
            else reply(ex, 200, "{\"is_playing\":true,\"progress_ms\":61000,\"item\":{\"uri\":\"spotify:track:AAA\","
                    + "\"duration_ms\":215200},\"device\":{\"name\":\"Laptop\"}}");
        } else if (path.equals("/v1/me/player/devices")) {
            reply(ex, 200, "{\"devices\":[{\"id\":\"dev1\",\"name\":\"Elder's Laptop\",\"type\":\"Computer\",\"is_active\":false},"
                    + "{\"id\":\"dev2\",\"name\":\"Locked TV\",\"type\":\"TV\",\"is_active\":false,\"is_restricted\":true}]}");
        } else if (path.equals("/v1/me/player/pause")) {
            reply(ex, 403, "{\"error\":{\"status\":403,\"message\":\"Restriction violated\",\"reason\":\"UNKNOWN\"}}");
        } else {
            reply(ex, 404, "{\"error\":{\"status\":404,\"message\":\"Fake server: no route " + path + "\"}}");
        }
    }

    private static void reply(HttpExchange ex, int code, String json) throws IOException {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(code, code == 204 ? -1 : b.length);
        if (code != 204) {
            try (OutputStream os = ex.getResponseBody()) {
                os.write(b);
            }
        } else {
            ex.close();
        }
    }

    private static int freePort() throws IOException {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        }
    }
}
