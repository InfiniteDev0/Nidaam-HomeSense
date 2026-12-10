package com.nidaam.homesense.ml;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.HexFormat;

/**
 * Signs every call to the ML service with HMAC-SHA256.
 * The secret is never sent, and signatures cover the timestamp, method, path and body.
 */
public class HmacSigningInterceptor implements ClientHttpRequestInterceptor {

    public static final String TIMESTAMP_HEADER = "X-Nidaam-Timestamp";
    public static final String SIGNATURE_HEADER = "X-Nidaam-Signature";

    private final byte[] secret;
    private final Clock clock;

    public HmacSigningInterceptor(String secret, Clock clock) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.clock = clock;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
        String timestamp = Long.toString(clock.instant().getEpochSecond());
        request.getHeaders().set(TIMESTAMP_HEADER, timestamp);
        request.getHeaders().set(SIGNATURE_HEADER, sign(timestamp, request.getMethod().name(), request.getURI().getPath(), body));
        return execution.execute(request, body);
    }

    String sign(String timestamp, String method, String path, byte[] body) {
        try {
            String bodyHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
            String canonical = String.join("\n", timestamp, method, path, bodyHash);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", e);
        }
    }
}
