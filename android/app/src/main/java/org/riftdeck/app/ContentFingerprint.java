package org.riftdeck.app;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

final class ContentFingerprint {
    interface Cancellation { void check() throws IOException; }

    private ContentFingerprint() { }

    static String sha256(InputStream input) throws IOException {
        return sha256(input, () -> { });
    }

    static String sha256(InputStream input, Cancellation cancellation) throws IOException {
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }

        byte[] buffer = new byte[65536];
        int count;
        while (true) {
            cancellation.check();
            count = input.read(buffer);
            if (count < 0) break;
            digest.update(buffer, 0, count);
        }

        StringBuilder result = new StringBuilder(64);
        for (byte value : digest.digest()) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }
}
