package spotify;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/**
 * Handles logging in to Spotify with the "Authorization Code with PKCE" flow.
 * PKCE means the program never needs a client secret, only the public Client ID.
 *
 *   1. We open Spotify's login page in your browser.
 *   2. After you click Agree, Spotify sends your browser to http://127.0.0.1:8888/callback?code=...
 *   3. A tiny web server inside this program catches that code and trades it for an access token.
 *   4. The token (and a refresh token) are saved in data/spotify_token.properties so you only log in once.
 *
 * Neither data/spotify.properties nor data/spotify_token.properties is ever committed to git.
 */
public class SpotifyAuth {

    public static final int DEFAULT_PORT = 8888;
    static final String SCOPES = String.join(" ",
            "user-read-playback-state",
            "user-modify-playback-state",
            "user-read-currently-playing",
            "playlist-read-private",
            "playlist-read-collaborative");

    private final Path configFile;
    private final Path tokenFile;
    private final String accountsBase;
    private final int port;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private String clientId;
    private String accessToken;
    private String refreshToken;
    private long expiresAtMillis;

    public SpotifyAuth(Path dataDir) {
        this(dataDir, "https://accounts.spotify.com", DEFAULT_PORT);
    }

    /** accountsBase and port can be changed so the tests can use a fake Spotify server. */
    public SpotifyAuth(Path dataDir, String accountsBase, int port) {
        this.configFile = dataDir.resolve("spotify.properties");
        this.tokenFile = dataDir.resolve("spotify_token.properties");
        this.accountsBase = accountsBase;
        this.port = port;
        loadFiles();
    }

    public String redirectUri() {
        return "http://127.0.0.1:" + port + "/callback";
    }

    // ===================== Client ID =====================

    public String getClientId() {
        return clientId;
    }

    public boolean hasClientId() {
        return clientId != null && !clientId.isBlank();
    }

    public void setClientId(String id) throws IOException {
        id = id.trim();
        if (!id.matches("[A-Za-z0-9]{20,64}")) {
            throw new IllegalArgumentException("That doesn't look like a Spotify Client ID (it should be 32 letters and numbers).");
        }
        clientId = id;
        Properties p = new Properties();
        p.setProperty("client_id", id);
        Files.createDirectories(configFile.getParent());
        try (OutputStream out = Files.newOutputStream(configFile)) {
            p.store(out, "Spotify app settings (do not commit)");
        }
    }

    // ===================== Login =====================

    public boolean isLoggedIn() {
        return refreshToken != null || accessToken != null;
    }

    /**
     * Runs the whole browser login. showUrl is called with the login link (the caller prints it
     * and tries to open the browser). Waits up to timeoutSeconds for you to finish.
     */
    public void login(Consumer<String> showUrl, int timeoutSeconds) throws SpotifyException {
        if (!hasClientId()) throw new SpotifyException("Set your Spotify Client ID first.");

        String verifier = randomString(64);
        String challenge = codeChallenge(verifier);
        String state = randomString(16);

        CompletableFuture<Map<String, String>> result = new CompletableFuture<>();
        HttpServer server;
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        } catch (IOException e) {
            throw new SpotifyException("Couldn't start the login helper on port " + port
                    + ". Is another copy of this program running? (" + e.getMessage() + ")");
        }
        server.createContext("/callback", exchange -> {
            Map<String, String> q = parseQuery(exchange.getRequestURI().getRawQuery());
            boolean ok = q.containsKey("code") && state.equals(q.get("state"));
            String html = ok
                    ? "<h2>Connected to Spotify!</h2><p>You can close this tab and go back to the Music Playlist Manager.</p>"
                    : "<h2>Spotify login didn't finish.</h2><p>" + escapeHtml(q.getOrDefault("error", "Unknown error"))
                      + "</p><p>Go back to the program and try again.</p>";
            byte[] body = ("<!DOCTYPE html><html><body style='font-family:sans-serif;text-align:center;margin-top:80px'>"
                    + html + "</body></html>").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
            result.complete(q);
        });
        server.start();

        try {
            String url = accountsBase + "/authorize"
                    + "?client_id=" + enc(clientId)
                    + "&response_type=code"
                    + "&redirect_uri=" + enc(redirectUri())
                    + "&code_challenge_method=S256"
                    + "&code_challenge=" + enc(challenge)
                    + "&state=" + enc(state)
                    + "&scope=" + enc(SCOPES);
            showUrl.accept(url);

            Map<String, String> q;
            try {
                q = result.get(timeoutSeconds, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                throw new SpotifyException("Login timed out. Choose Connect again when you're ready.");
            } catch (Exception e) {
                throw new SpotifyException("Login was interrupted.");
            }
            if (q.containsKey("error")) {
                throw new SpotifyException("Spotify login was cancelled (" + q.get("error") + ").");
            }
            if (!state.equals(q.get("state"))) {
                throw new SpotifyException("Login failed a security check (state mismatch). Please try again.");
            }
            String code = q.get("code");
            if (code == null) throw new SpotifyException("Spotify didn't send a login code. Please try again.");

            requestToken("grant_type=authorization_code"
                    + "&code=" + enc(code)
                    + "&redirect_uri=" + enc(redirectUri())
                    + "&client_id=" + enc(clientId)
                    + "&code_verifier=" + enc(verifier));
        } finally {
            server.stop(0);
        }
    }

    /** Returns a valid access token, refreshing it first if it's about to expire. */
    public String getAccessToken() throws SpotifyException {
        if (!isLoggedIn()) throw new SpotifyException("Not connected to Spotify. Use Spotify > Connect first.");
        if (accessToken == null || System.currentTimeMillis() > expiresAtMillis - 60_000) {
            refresh();
        }
        return accessToken;
    }

    /** Gets a new access token using the saved refresh token. */
    public void refresh() throws SpotifyException {
        if (refreshToken == null) {
            accessToken = null;
            throw new SpotifyException("Your Spotify login expired. Use Spotify > Connect again.");
        }
        try {
            requestToken("grant_type=refresh_token"
                    + "&refresh_token=" + enc(refreshToken)
                    + "&client_id=" + enc(clientId));
        } catch (SpotifyException e) {
            if (e.getStatus() == 400) {
                // The refresh token was revoked or is invalid: forget it so the user logs in fresh
                logout();
                throw new SpotifyException("Your Spotify login is no longer valid. Use Spotify > Connect again.");
            }
            throw e;
        }
    }

    /** Forgets the saved login (the Client ID stays). */
    public void logout() {
        accessToken = null;
        refreshToken = null;
        expiresAtMillis = 0;
        try {
            Files.deleteIfExists(tokenFile);
        } catch (IOException ignored) {
            // nothing useful to do
        }
    }

    // ===================== helpers =====================

    private void requestToken(String form) throws SpotifyException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(accountsBase + "/api/token"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> res;
        try {
            res = http.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new SpotifyException("Couldn't reach Spotify. Check your internet connection.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SpotifyException("Request was interrupted.");
        }
        Object json;
        try {
            json = Json.parse(res.body());
        } catch (RuntimeException e) {
            throw new SpotifyException(res.statusCode(), "Spotify sent an unexpected reply (HTTP " + res.statusCode() + ").", null);
        }
        if (res.statusCode() != 200) {
            String desc = Json.str(json, "error_description");
            String err = Json.str(json, "error");
            throw new SpotifyException(res.statusCode(),
                    "Spotify login error: " + (desc != null ? desc : err != null ? err : "HTTP " + res.statusCode()), err);
        }
        accessToken = Json.str(json, "access_token");
        String newRefresh = Json.str(json, "refresh_token");
        if (newRefresh != null) refreshToken = newRefresh; // PKCE refreshes usually return a new one
        expiresAtMillis = System.currentTimeMillis() + Json.num(json, "expires_in", 3600) * 1000;
        if (accessToken == null) throw new SpotifyException("Spotify didn't return an access token.");
        saveToken();
    }

    private void loadFiles() {
        Properties cfg = readProps(configFile);
        String envId = System.getenv("SPOTIFY_CLIENT_ID");
        clientId = (envId != null && !envId.isBlank()) ? envId.trim() : cfg.getProperty("client_id");

        Properties tok = readProps(tokenFile);
        refreshToken = tok.getProperty("refresh_token");
        accessToken = tok.getProperty("access_token");
        try {
            expiresAtMillis = Long.parseLong(tok.getProperty("expires_at", "0"));
        } catch (NumberFormatException e) {
            expiresAtMillis = 0;
        }
    }

    private void saveToken() {
        Properties p = new Properties();
        if (accessToken != null) p.setProperty("access_token", accessToken);
        if (refreshToken != null) p.setProperty("refresh_token", refreshToken);
        p.setProperty("expires_at", Long.toString(expiresAtMillis));
        try {
            Files.createDirectories(tokenFile.getParent());
            try (OutputStream out = Files.newOutputStream(tokenFile)) {
                p.store(out, "Spotify login (private - do not share or commit)");
            }
        } catch (IOException e) {
            System.out.println("  (couldn't save the Spotify login, you'll need to connect again next time)");
        }
    }

    private static Properties readProps(Path f) {
        Properties p = new Properties();
        if (Files.exists(f)) {
            try (InputStream in = Files.newInputStream(f)) {
                p.load(in);
            } catch (IOException ignored) {
                // treat as empty
            }
        }
        return p;
    }

    static String randomString(int length) {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
        SecureRandom rng = new SecureRandom();
        StringBuilder sb = new StringBuilder(length);
        for (int k = 0; k < length; k++) sb.append(chars.charAt(rng.nextInt(chars.length())));
        return sb.toString();
    }

    /** PKCE code challenge: base64url( SHA-256(verifier) ) without padding. */
    static String codeChallenge(String verifier) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static Map<String, String> parseQuery(String raw) {
        Map<String, String> m = new HashMap<>();
        if (raw == null || raw.isEmpty()) return m;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            String k = eq < 0 ? pair : pair.substring(0, eq);
            String v = eq < 0 ? "" : pair.substring(eq + 1);
            m.put(URLDecoder.decode(k, StandardCharsets.UTF_8), URLDecoder.decode(v, StandardCharsets.UTF_8));
        }
        return m;
    }

    static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
