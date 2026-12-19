package com.procureagent.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/** Stateless session tokens: base64url("userId.expiresEpoch") + "." + HMAC-SHA256 of that part. */
@Component
public class SessionTokens {
    private static final Logger log = LoggerFactory.getLogger(SessionTokens.class);
    private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DEC = Base64.getUrlDecoder();

    private final byte[] key;
    private final Duration ttl;
    private final boolean devHeader;

    public SessionTokens(@Value("${procure.auth.secret:}") String secret,
                         @Value("${procure.auth.session-hours:12}") long hours,
                         @Value("${procure.auth.dev-header:false}") boolean devHeader) {
        if (secret == null || secret.isBlank()) {
            key = new byte[32];
            new SecureRandom().nextBytes(key);
            log.warn("AUTH_SECRET is not set: using a random key, so sessions end when the backend restarts");
        } else {
            key = secret.getBytes(StandardCharsets.UTF_8);
        }
        this.ttl = Duration.ofHours(hours);
        this.devHeader = devHeader;
        if (devHeader) log.warn("AUTH_DEV_HEADER is on: the X-User-Id header signs requests in without a password");
    }

    public boolean devHeader() {
        return devHeader;
    }

    public String issue(Long userId) {
        String body = ENC.encodeToString((userId + "." + Instant.now().plus(ttl).getEpochSecond())
                .getBytes(StandardCharsets.UTF_8));
        return body + "." + ENC.encodeToString(sign(body));
    }

    /** The user id in a valid, unexpired token, or null. */
    public Long verify(String token) {
        if (token == null || token.isBlank()) return null;
        int dot = token.indexOf('.');
        if (dot <= 0) return null;
        String body = token.substring(0, dot);
        try {
            if (!MessageDigest.isEqual(sign(body), DEC.decode(token.substring(dot + 1)))) return null;
            String[] parts = new String(DEC.decode(body), StandardCharsets.UTF_8).split("\\.");
            if (parts.length != 2 || Instant.now().getEpochSecond() > Long.parseLong(parts[1])) return null;
            return Long.parseLong(parts[0]);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private byte[] sign(String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
