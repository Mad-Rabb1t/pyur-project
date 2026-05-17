package com.example.order.api.support;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Component
public class RequestBodyHasher {

    public String sha256(HttpServletRequest request) {
        byte[] body = request instanceof ContentCachingRequestWrapper wrapper
                ? wrapper.getContentAsByteArray()
                : new byte[0];
        if (body.length == 0) {
            body = "".getBytes(StandardCharsets.UTF_8);
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
