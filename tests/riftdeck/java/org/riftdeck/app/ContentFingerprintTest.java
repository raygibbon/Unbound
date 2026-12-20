package org.riftdeck.app;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class ContentFingerprintTest {
    public static void main(String[] args) throws Exception {
        String sameA = ContentFingerprint.sha256(new ByteArrayInputStream(
            "same bytes".getBytes(StandardCharsets.UTF_8)));
        String sameB = ContentFingerprint.sha256(new ByteArrayInputStream(
            "same bytes".getBytes(StandardCharsets.UTF_8)));
        String different = ContentFingerprint.sha256(new ByteArrayInputStream(
            "same byteS".getBytes(StandardCharsets.UTF_8)));
        check(sameA.equals(sameB), "same bytes have the same fingerprint");
        check(!sameA.equals(different), "different same-sized bytes have different fingerprints");
        check(sameA.matches("[0-9a-f]{64}"), "fingerprint is a SHA-256 hex string");

        try {
            ContentFingerprint.sha256(new ByteArrayInputStream(new byte[1]),
                () -> { throw new IOException("cancelled"); });
            throw new AssertionError("cancelled hashing must fail");
        } catch (IOException expected) {
            check("cancelled".equals(expected.getMessage()), "cancellation is surfaced");
        }
        System.out.println("PASS: content fingerprint identity and cancellation");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
