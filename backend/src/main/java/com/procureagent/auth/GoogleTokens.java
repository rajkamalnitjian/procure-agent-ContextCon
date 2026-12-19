package com.procureagent.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.procureagent.common.Json;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Verifies a "Sign in with Google" ID token (a JWT signed by Google): RS256 signature against Google's
 * published keys, audience = our client id, issuer = Google, not expired, email verified.
 */
@Component
public class GoogleTokens {
    private static final URI CERTS = URI.create("https://www.googleapis.com/oauth2/v3/certs");
    private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");
    private static final Base64.Decoder B64 = Base64.getUrlDecoder();

    public record GoogleUser(String email, String name, String subject) {}

    private final String clientId;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private Map<String, PublicKey> keys = Map.of();
    private Instant keysFetched = Instant.EPOCH;

    public GoogleTokens(@Value("${procure.auth.google-client-id:}") String clientId) {
        this.clientId = clientId == null ? "" : clientId.trim();
    }

    public boolean enabled() {
        return !clientId.isEmpty();
    }

    public String clientId() {
        return clientId;
    }

    /** The verified user, or throws IllegalArgumentException with a reason the UI can show. */
    public GoogleUser verify(String idToken) {
        if (!enabled()) throw new IllegalArgumentException("Google sign-in is not set up on this server");
        String[] parts = idToken == null ? new String[0] : idToken.split("\\.");
        if (parts.length != 3) throw new IllegalArgumentException("That Google sign-in was not valid");
        try {
            JsonNode header = Json.MAPPER.readTree(B64.decode(parts[0]));
            JsonNode claims = Json.MAPPER.readTree(B64.decode(parts[1]));
            if (!"RS256".equals(header.path("alg").asText())) throw bad();
            PublicKey key = key(header.path("kid").asText());
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initVerify(key);
            sig.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!sig.verify(B64.decode(parts[2]))) throw bad();

            if (!clientId.equals(claims.path("aud").asText())) throw bad();
            if (!ISSUERS.contains(claims.path("iss").asText())) throw bad();
            if (Instant.now().getEpochSecond() > claims.path("exp").asLong(0)) {
                throw new IllegalArgumentException("That Google sign-in expired. Try again.");
            }
            if (!claims.path("email_verified").asBoolean(false)) {
                throw new IllegalArgumentException("Your Google email is not verified");
            }
            String email = claims.path("email").asText().toLowerCase();
            String name = claims.path("name").asText(email);
            return new GoogleUser(email, name, claims.path("sub").asText());
        } catch (IOException | GeneralSecurityException e) {
            throw bad();
        }
    }

    private static IllegalArgumentException bad() {
        return new IllegalArgumentException("That Google sign-in was not valid");
    }

    private synchronized PublicKey key(String kid) throws IOException, GeneralSecurityException {
        // Google rotates keys every few days; refresh hourly, or at once for an unknown key id.
        if (!keys.containsKey(kid) || keysFetched.isBefore(Instant.now().minus(Duration.ofHours(1)))) {
            keys = fetchKeys();
            keysFetched = Instant.now();
        }
        PublicKey k = keys.get(kid);
        if (k == null) throw bad();
        return k;
    }

    private Map<String, PublicKey> fetchKeys() throws IOException, GeneralSecurityException {
        HttpResponse<String> res;
        try {
            res = http.send(HttpRequest.newBuilder(CERTS).timeout(Duration.ofSeconds(10)).build(),
                    HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
        if (res.statusCode() != 200) throw new IOException("Google keys: HTTP " + res.statusCode());
        Map<String, PublicKey> out = new HashMap<>();
        KeyFactory rsa = KeyFactory.getInstance("RSA");
        for (JsonNode k : Json.MAPPER.readTree(res.body()).path("keys")) {
            BigInteger n = new BigInteger(1, B64.decode(k.path("n").asText()));
            BigInteger e = new BigInteger(1, B64.decode(k.path("e").asText()));
            out.put(k.path("kid").asText(), rsa.generatePublic(new RSAPublicKeySpec(n, e)));
        }
        return out;
    }
}
