package com.foodie.seller.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class SellerTokenService {

    public record TokenPayload(Long sellerId, String jti, long expEpochSec) {}

    private final byte[] secret;
    private final long tokenSeconds;
    private final Map<String, Long> revoked = new ConcurrentHashMap<>();

    public SellerTokenService(
            @Value("${foodie.auth.secret:foodie-seller-spring-secret-key-change-in-prod-2026}") String secret,
            @Value("${foodie.auth.token-hours:8}") long tokenHours) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.tokenSeconds = tokenHours * 3600L;
    }

    public String create(Long sellerId) {
        String jti = UUID.randomUUID().toString();
        long exp = Instant.now().getEpochSecond() + tokenSeconds;
        String payload = sellerId + ":" + jti + ":" + exp;
        String encoded = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String sig = sign(encoded);
        return encoded + "." + sig;
    }

    public TokenPayload verify(String token) {
        if (token == null || !token.contains(".")) return null;
        String[] parts = token.split("\\.", 2);
        if (parts.length != 2) return null;
        String expectedSig = sign(parts[0]);
        if (!MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                parts[1].getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            String[] fields = raw.split(":");
            if (fields.length != 3) return null;
            Long sellerId = Long.parseLong(fields[0]);
            String jti = fields[1];
            long exp = Long.parseLong(fields[2]);
            long now = Instant.now().getEpochSecond();
            if (exp <= now || revoked.containsKey(jti)) return null;
            return new TokenPayload(sellerId, jti, exp);
        } catch (Exception e) {
            return null;
        }
    }

    public void revoke(String token) {
        TokenPayload p = verify(token);
        if (p != null) {
            revoked.put(p.jti(), p.expEpochSec());
            long now = Instant.now().getEpochSecond();
            revoked.entrySet().removeIf(e -> e.getValue() <= now);
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not sign seller token", e);
        }
    }
}
