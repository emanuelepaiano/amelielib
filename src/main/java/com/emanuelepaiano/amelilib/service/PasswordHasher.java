package com.emanuelepaiano.amelielib.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

/**
 * FE9: hashing delle password senza dipendenze esterne (SHA-256 + salt per utente).
 * Salt casuale da 16 byte (hex) generato una sola volta alla creazione dell'utente.
 */
public final class PasswordHasher {

    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() {}

    /** Salt casuale di 16 byte, codificato in hex (32 caratteri). */
    public static String randomSalt() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return toHex(bytes);
    }

    /** SHA-256 hex di salt + ":" + password. */
    public static String hash(String password, String salt) {
        return toHex(sha256(salt + ":" + password));
    }

    /** Confronto in tempo costante per ridurre l'attacco a timing. */
    public static boolean matches(String password, String salt, String expectedHash) {
        byte[] actual = sha256(salt + ":" + password);
        try {
            byte[] expected = fromHex(expectedHash);
            return MessageDigest.isEqual(actual, expected);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] sha256(String input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 non disponibile", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private static byte[] fromHex(String hex) {
        if (hex == null || hex.length() % 2 != 0) {
            throw new IllegalArgumentException("hex non valido");
        }
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }
}
