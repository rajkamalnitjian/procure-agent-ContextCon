package com.procureagent.crustdata;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Calls the Crustdata API (https://docs.crustdata.com). Answers come from, in order: the database cache
 * (24 hours), the live API, then a saved snapshot when offline snapshots are on. Every answer says where
 * it came from and when, so the decision log can cite it.
 */
@Component
public class CrustdataClient {
    private static final Logger log = LoggerFactory.getLogger(CrustdataClient.class);
    private static final String BASE = "https://api.crustdata.com";
    private static final Duration CACHE_FOR = Duration.ofHours(24);

    /** Where an answer came from: LIVE (just fetched), CACHE (fetched earlier today) or SNAPSHOT (saved file). */
    public record Answer(JsonNode body, String source, Instant fetchedAt) {}

    public static class CrustdataException extends RuntimeException {
        public CrustdataException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private final String apiKey;
    private final boolean snapshots;
    private final CrustdataCacheRepository cache;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public CrustdataClient(@Value("${procure.crustdata.api-key:}") String apiKey,
                           @Value("${procure.crustdata.snapshots:false}") boolean snapshots,
                           CrustdataCacheRepository cache) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.snapshots = snapshots;
        this.cache = cache;
        log.info("Crustdata: {}", live() ? "live API" : snapshots ? "saved snapshots (no key)" : "off (no key)");
    }

    public boolean live() {
        return !apiKey.isEmpty();
    }

    /** True when supplier discovery can run at all: with a key, or offline from snapshots. */
    public boolean available() {
        return live() || snapshots;
    }

    /**
     * POSTs body to path. snapshotName names the saved file used offline (crustdata-snapshots/NAME.json).
     * Throws CrustdataException when no answer can be had.
     */
    public Answer post(String path, JsonNode body, String snapshotName) {
        String key = cacheKey(path, body);
        if (live()) {
            var hit = cache.findByCacheKey(key);
            if (hit.isPresent() && hit.get().fetchedAt.isAfter(Instant.now().minus(CACHE_FOR))) {
                return new Answer(read(hit.get().responseJson), "CACHE", hit.get().fetchedAt);
            }
            try {
                String json = call(path, body.toString());
                Instant now = Instant.now();
                CrustdataCacheEntry e = hit.orElseGet(CrustdataCacheEntry::new);
                e.cacheKey = key;
                e.endpoint = path;
                e.responseJson = json;
                e.fetchedAt = now;
                cache.save(e);
                return new Answer(read(json), "LIVE", now);
            } catch (CrustdataException ex) {
                if (!snapshots) throw ex;
                log.warn("Crustdata live call failed, using snapshot {}: {}", snapshotName, ex.getMessage());
            }
        }
        if (snapshots) return snapshot(snapshotName);
        throw new CrustdataException("Crustdata is not configured (no CRUSTDATA_API_KEY)", null);
    }

    private String call(String path, String body) {
        for (int attempt = 1; ; attempt++) {
            HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + path))
                    .timeout(Duration.ofSeconds(25))
                    .header("authorization", "Bearer " + apiKey)
                    .header("x-api-version", "2025-11-01")
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> res;
            try {
                res = http.send(req, HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                if (attempt < 2) continue;
                throw new CrustdataException("Could not reach Crustdata: " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CrustdataException("Interrupted while calling Crustdata", e);
            }
            int status = res.statusCode();
            String credits = res.headers().firstValue("x-credits-used").orElse("?");
            log.info("Crustdata {} -> {} ({} credits)", path, status, credits);
            if (status / 100 == 2) return res.body();
            if ((status == 429 || status == 503) && attempt < 2) {
                sleep(res.headers().firstValue("retry-after").map(CrustdataClient::seconds).orElse(3L));
                continue;
            }
            String text = res.body() == null ? "" : res.body().replaceAll("\\s+", " ");
            throw new CrustdataException("Crustdata " + path + " returned " + status + ": "
                    + (text.length() > 200 ? text.substring(0, 200) : text), null);
        }
    }

    private Answer snapshot(String name) {
        var res = new ClassPathResource("crustdata-snapshots/" + name + ".json");
        if (!res.exists()) throw new CrustdataException("No Crustdata snapshot named " + name, null);
        try (InputStream in = res.getInputStream()) {
            JsonNode node = mapper.readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            Instant at = node.hasNonNull("_snapshot_fetched_at")
                    ? Instant.parse(node.get("_snapshot_fetched_at").asText()) : Instant.EPOCH;
            return new Answer(node, "SNAPSHOT", at);
        } catch (IOException e) {
            throw new CrustdataException("Could not read snapshot " + name, e);
        }
    }

    private JsonNode read(String json) {
        try {
            return mapper.readTree(json);
        } catch (IOException e) {
            throw new CrustdataException("Crustdata sent a reply that is not JSON", e);
        }
    }

    static String cacheKey(String path, JsonNode body) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                    .digest((path + "|" + body.toString()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static long seconds(String v) {
        try {
            return Math.min(10, (long) Math.ceil(Double.parseDouble(v.trim())));
        } catch (NumberFormatException e) {
            return 3;
        }
    }

    private static void sleep(long s) {
        try {
            Thread.sleep(Duration.ofSeconds(Math.max(1, s)));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
