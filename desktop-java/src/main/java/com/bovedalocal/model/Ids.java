package com.bovedalocal.model;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Primitivas offline-first: UUIDv7 (RFC 9562), Reloj Lógico Híbrido (HLC) y normalización.
 */
public final class Ids {
    private static final SecureRandom RNG = new SecureRandom();
    private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private static long lastMs = 0L;
    private static int counter = 0;

    private Ids() {}

    public static String uuidV7() {
        long tsMs = System.currentTimeMillis();
        byte[] rand = new byte[10];
        RNG.nextBytes(rand);

        long msb = ((tsMs & 0xFFFFFFFFFFFFL) << 16)
                | (0x7L << 12)
                | (((rand[0] & 0x0FL) << 8) | (rand[1] & 0xFFL));
        long lsb = (0x2L << 62)
                | (((long) (rand[2] & 0x3F)) << 56)
                | (((long) (rand[3] & 0xFF)) << 48)
                | (((long) (rand[4] & 0xFF)) << 40)
                | (((long) (rand[5] & 0xFF)) << 32)
                | (((long) (rand[6] & 0xFF)) << 24)
                | (((long) (rand[7] & 0xFF)) << 16)
                | (((long) (rand[8] & 0xFF)) << 8)
                | ((long) (rand[9] & 0xFF));

        String hex = String.format("%016x%016x", msb, lsb);
        return hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-"
                + hex.substring(12, 16) + "-" + hex.substring(16, 20) + "-" + hex.substring(20);
    }

    public static synchronized String nextHlc(String deviceId, String remoteHlc) {
        long physMs = System.currentTimeMillis();
        long remMs = 0L;
        int remCnt = 0;
        if (remoteHlc != null && !remoteHlc.isBlank()) {
            String[] parts = remoteHlc.split("-", 3);
            if (parts.length >= 2) {
                try {
                    remMs = Long.parseLong(parts[0]);
                    remCnt = Integer.parseInt(parts[1]);
                } catch (NumberFormatException ignored) {}
            }
        }
        long maxMs = Math.max(physMs, Math.max(lastMs, remMs));
        if (maxMs == lastMs && maxMs == remMs) {
            counter = Math.max(counter, remCnt) + 1;
        } else if (maxMs == lastMs) {
            counter += 1;
        } else if (maxMs == remMs) {
            counter = remCnt + 1;
        } else {
            counter = 0;
        }
        lastMs = maxMs;
        return String.format(Locale.US, "%013d-%04d-%s", lastMs, counter, deviceId);
    }

    public static String nextHlc(String deviceId) {
        return nextHlc(deviceId, null);
    }

    public static String nowIso() {
        return ISO_UTC.format(Instant.now());
    }

    public static String todayIso() {
        return LocalDate.now().toString();
    }

    public static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return LocalDate.now();
        }
        String clean = raw.trim();
        if (clean.length() >= 10) {
            clean = clean.substring(0, 10);
        }
        return LocalDate.parse(clean);
    }

    public static String normalizeProductName(String name) {
        if (name == null) return "";
        String norm = Normalizer.normalize(name.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFKD);
        norm = norm.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        norm = norm.replaceAll("[^a-z0-9]+", " ").trim();
        return norm;
    }
}
