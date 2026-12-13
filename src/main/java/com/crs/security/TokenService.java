package com.crs.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TokenService {
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final String HEADER = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
    private static final Pattern PAYLOAD =
            Pattern.compile("\\{\"sub\":\"(\\d+)\",\"role\":\"([a-z]+)\",\"exp\":(\\d+)\\}");

    private final SecretKeySpec key;

    public record Claims(long userId, String role) {}

    public TokenService(@Value("${JWT_SECRET:}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET is missing or shorter than 32 characters.");
        }
        this.key = new SecretKeySpec(bytes, "HmacSHA256");
    }

    public String create(Object userId, Object role, Duration lifetime) {
        long expires = System.currentTimeMillis() / 1000 + lifetime.toSeconds();
        String payload = encode("{\"sub\":\"" + userId + "\",\"role\":\"" + role + "\",\"exp\":" + expires + "}");
        String data = HEADER + "." + payload;
        return data + "." + sign(data);
    }

    public Claims verify(String token) {
        if (token == null) return null;
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3 || !HEADER.equals(parts[0])) return null;

        byte[] expected = sign(parts[0] + "." + parts[1]).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, parts[2].getBytes(StandardCharsets.UTF_8))) return null;

        Matcher m = PAYLOAD.matcher(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
        if (!m.matches() || Long.parseLong(m.group(3)) <= System.currentTimeMillis() / 1000) return null;
        return new Claims(Long.parseLong(m.group(1)), m.group(2));
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return ENCODER.encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String encode(String text) {
        return ENCODER.encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }
}