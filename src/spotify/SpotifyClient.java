package spotify;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Talks to the Spotify Web API using Java's built-in HttpClient.
 *
 * Spotify does the actual audio: this class just tells the Spotify app
 * (on your computer or phone) which track to play, pause, or resume.
 * Playback control requires Spotify Premium.
 */
public class SpotifyClient {

    /** A playlist from the user's Spotify account. */
    public static class SpotifyPlaylist {
        public final String id;
        public final String name;
        public final int trackCount;
        public final boolean ownedByMe;

        SpotifyPlaylist(String id, String name, int trackCount, boolean ownedByMe) {
            this.id = id;
            this.name = name;
            this.trackCount = trackCount;
            this.ownedByMe = ownedByMe;
        }
    }

    /** A device that can play Spotify (computer, phone, speaker...). */
    public static class Device {
        public final String id;
        public final String name;
        public final String type;
        public final boolean active;

        Device(String id, String name, String type, boolean active) {
            this.id = id;
            this.name = name;
            this.type = type;
            this.active = active;
        }

        @Override
        public String toString() {
            return name + " (" + type + ")" + (active ? " - active" : "");
        }
    }

    /** What Spotify says is playing right now. */
    public static class PlaybackState {
        public final boolean active;      // false = nothing is playing on any device
        public final boolean isPlaying;   // false = paused
        public final long progressMs;
        public final String uri;          // track Spotify has loaded, or null
        public final long durationMs;     // that track's real length (0 if unknown)

        public PlaybackState(boolean active, boolean isPlaying, long progressMs, String uri) {
            this(active, isPlaying, progressMs, uri, 0);
        }

        public PlaybackState(boolean active, boolean isPlaying, long progressMs, String uri, long durationMs) {
            this.active = active;
            this.isPlaying = isPlaying;
            this.progressMs = progressMs;
            this.uri = uri;
            this.durationMs = durationMs;
        }

        @Override
        public String toString() {
            if (!active) return "nothing playing";
            return (isPlaying ? "playing " : "paused ") + uri + " at " + progressMs / 1000 + "s of " + durationMs / 1000 + "s";
        }
    }

    private final SpotifyAuth auth;
    private final String apiBase;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private String myUserId;

    public SpotifyClient(SpotifyAuth auth) {
        this(auth, "https://api.spotify.com/v1");
    }

    /** apiBase can be changed so the tests can use a fake Spotify server. */
    public SpotifyClient(SpotifyAuth auth, String apiBase) {
        this.auth = auth;
        this.apiBase = apiBase;
    }

    public SpotifyAuth getAuth() {
        return auth;
    }

    // ===================== account =====================

    /** Returns the logged-in user's display name (or id). */
    public String whoAmI() throws SpotifyException {
        Object me = send("GET", "/me", null);
        myUserId = Json.str(me, "id");
        String name = Json.str(me, "display_name");
        return (name != null && !name.isBlank()) ? name : myUserId;
    }

    // ===================== library: playlists & search =====================

    public List<SpotifyPlaylist> myPlaylists() throws SpotifyException {
        if (myUserId == null) whoAmI();
        List<SpotifyPlaylist> out = new ArrayList<>();
        String url = "/me/playlists?limit=50";
        while (url != null) {
            Object page = send("GET", url, null);
            for (Object p : Json.arr(page, "items")) {
                if (p == null) continue;
                String ownerId = Json.str(Json.obj(p, "owner"), "id");
                // The track count moved from "tracks" to "items" in the 2026 API; accept either
                Map<String, Object> countObj = Json.obj(p, "items") != null ? Json.obj(p, "items") : Json.obj(p, "tracks");
                int count = (int) Json.num(countObj, "total", -1);
                out.add(new SpotifyPlaylist(Json.str(p, "id"), Json.str(p, "name"), count,
                        myUserId != null && myUserId.equals(ownerId)));
            }
            url = Json.str(page, "next");
        }
        return out;
    }

    /**
     * All playable tracks in a playlist (podcast episodes and local files are skipped).
     * Spotify only returns the songs for playlists you own.
     */
    public List<SpotifyTrack> playlistTracks(String playlistId) throws SpotifyException {
        List<SpotifyTrack> out = new ArrayList<>();
        String url = "/playlists/" + SpotifyAuth.enc(playlistId) + "/items?limit=50";
        while (url != null) {
            Object page = send("GET", url, null);
            for (Object entry : Json.arr(page, "items")) {
                // 2026 API calls the track "item"; older responses call it "track"
                Map<String, Object> t = Json.obj(entry, "item") != null ? Json.obj(entry, "item") : Json.obj(entry, "track");
                SpotifyTrack track = toTrack(t);
                if (track != null) out.add(track);
            }
            url = Json.str(page, "next");
        }
        return out;
    }

    /** Searches Spotify for tracks (Spotify allows at most 10 results per search). */
    public List<SpotifyTrack> searchTracks(String query, int limit) throws SpotifyException {
        int n = Math.max(1, Math.min(10, limit));
        Object res = send("GET", "/search?type=track&limit=" + n + "&q=" + SpotifyAuth.enc(query), null);
        List<SpotifyTrack> out = new ArrayList<>();
        for (Object t : Json.arr(Json.obj(res, "tracks"), "items")) {
            @SuppressWarnings("unchecked")
            SpotifyTrack track = (t instanceof Map) ? toTrack((Map<String, Object>) t) : null;
            if (track != null) out.add(track);
        }
        return out;
    }

    // ===================== playback =====================

    public List<Device> devices() throws SpotifyException {
        Object res = send("GET", "/me/player/devices", null);
        List<Device> out = new ArrayList<>();
        for (Object d : Json.arr(res, "devices")) {
            if (Json.bool(d, "is_restricted")) continue; // can't be controlled through the API
            out.add(new Device(Json.str(d, "id"), Json.str(d, "name"), Json.str(d, "type"), Json.bool(d, "is_active")));
        }
        return out;
    }

    /**
     * Plays one track on Spotify. If no device is active, picks one that's open
     * (the active one, or else the first) and tries again.
     * Returns the name of the device it played on, or null if Spotify chose.
     */
    public String play(String trackUri) throws SpotifyException {
        String body = "{\"uris\":[" + Json.quote(trackUri) + "]}";
        try {
            send("PUT", "/me/player/play", body);
            return null;
        } catch (SpotifyException e) {
            if (e.getStatus() != 404) throw e; // 404 = no active device
        }
        Device d = pickDevice();
        send("PUT", "/me/player/play?device_id=" + SpotifyAuth.enc(d.id), body);
        return d.name;
    }

    /** Asks Spotify what's playing (used to follow along so songs advance at the right moment). */
    public PlaybackState playbackState() throws SpotifyException {
        Object res = send("GET", "/me/player", null);
        if (res == null) return new PlaybackState(false, false, 0, null); // 204 = no active playback
        Map<String, Object> item = Json.obj(res, "item");
        return new PlaybackState(true, Json.bool(res, "is_playing"), Json.num(res, "progress_ms", 0),
                Json.str(item, "uri"), Json.num(item, "duration_ms", 0));
    }

    public void pause() throws SpotifyException {
        try {
            send("PUT", "/me/player/pause", null);
        } catch (SpotifyException e) {
            // Already paused / nothing playing is fine
            if (e.getStatus() != 403 && e.getStatus() != 404) throw e;
        }
    }

    public void resume() throws SpotifyException {
        try {
            send("PUT", "/me/player/play", null);
        } catch (SpotifyException e) {
            if (e.getStatus() != 404) throw e;
            Device d = pickDevice();
            send("PUT", "/me/player/play?device_id=" + SpotifyAuth.enc(d.id), null);
        }
    }

    private Device pickDevice() throws SpotifyException {
        List<Device> ds = devices();
        if (ds.isEmpty()) {
            throw new SpotifyException(404, "No Spotify device is open. Open the Spotify app on your computer or phone "
                    + "(press play on anything for a second so it wakes up), then try again.", "NO_ACTIVE_DEVICE");
        }
        for (Device d : ds) if (d.active) return d;
        return ds.get(0);
    }

    // ===================== HTTP =====================

    /**
     * Sends one request. pathOrUrl can be a path like "/me" or a full "next" URL from Spotify.
     * Refreshes the token once on 401, waits and retries once on 429 (rate limit).
     * Returns the parsed JSON, or null for empty replies (204).
     */
    Object send(String method, String pathOrUrl, String jsonBody) throws SpotifyException {
        String url = pathOrUrl.startsWith("http") ? pathOrUrl : apiBase + pathOrUrl;
        boolean refreshed = false;
        boolean waited = false;
        while (true) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + auth.getAccessToken());
            HttpRequest.BodyPublisher pub = jsonBody == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(jsonBody);
            if (jsonBody != null) b.header("Content-Type", "application/json");
            b.method(method, pub);

            HttpResponse<String> res;
            try {
                res = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                throw new SpotifyException("Couldn't reach Spotify. Check your internet connection.");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new SpotifyException("Request was interrupted.");
            }

            int code = res.statusCode();
            if (code == 401 && !refreshed) {
                auth.refresh();
                refreshed = true;
                continue;
            }
            if (code == 429 && !waited) {
                long secs = res.headers().firstValueAsLong("Retry-After").orElse(2);
                if (secs > 10) {
                    throw new SpotifyException(429, "Spotify says we're making too many requests. Wait about "
                            + secs + " seconds and try again.", "RATE_LIMITED");
                }
                sleep(secs * 1000);
                waited = true;
                continue;
            }
            String text = res.body();
            Object json = null;
            if (text != null && !text.isBlank()) {
                try {
                    json = Json.parse(text);
                } catch (RuntimeException e) {
                    json = null; // some player endpoints reply with non-JSON text
                }
            }
            if (code >= 200 && code < 300) return json;
            throw toError(code, json);
        }
    }

    private static SpotifyException toError(int code, Object json) {
        Map<String, Object> err = Json.obj(json, "error");
        String msg = err != null ? Json.str(err, "message") : Json.str(json, "error");
        String reason = err != null ? Json.str(err, "reason") : null;
        String friendly;
        if ("PREMIUM_REQUIRED".equals(reason)) {
            friendly = "Spotify Premium is required to control playback.";
        } else if (code == 403) {
            friendly = "Spotify refused the request (403" + (msg != null ? ": " + msg : "") + "). "
                    + "Make sure you logged in with the same Spotify account that owns the developer app, "
                    + "or that your account is added under User Management in the Spotify Developer Dashboard.";
        } else if (code == 404) {
            friendly = msg != null ? "Spotify: " + msg : "Spotify couldn't find that.";
        } else {
            friendly = "Spotify error " + code + (msg != null ? ": " + msg : "");
        }
        return new SpotifyException(code, friendly, reason);
    }

    static SpotifyTrack toTrack(Map<String, Object> t) {
        if (t == null) return null;
        String type = Json.str(t, "type");
        if (type != null && !type.equals("track")) return null;   // skip podcast episodes
        if (Json.bool(t, "is_local")) return null;                // local files can't be played remotely
        String uri = Json.str(t, "uri");
        String name = Json.str(t, "name");
        if (uri == null || !uri.startsWith("spotify:track:") || name == null || name.isBlank()) return null;
        StringBuilder artists = new StringBuilder();
        for (Object a : Json.arr(t, "artists")) {
            String an = Json.str(a, "name");
            if (an == null || an.isBlank()) continue;
            if (artists.length() > 0) artists.append(", ");
            artists.append(an);
        }
        String album = Json.str(Json.obj(t, "album"), "name");
        int secs = (int) Math.max(1, Math.round(Json.num(t, "duration_ms", 1000) / 1000.0));
        return new SpotifyTrack(uri, name, artists.length() > 0 ? artists.toString() : "Unknown artist",
                album == null ? "" : album, secs);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
