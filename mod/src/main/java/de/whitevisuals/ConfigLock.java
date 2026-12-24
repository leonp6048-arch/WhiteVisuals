package de.whitevisuals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Schloss für Configs: AES-256-GCM, Schlüssel per PBKDF2 aus einem zufälligen Code (16 Zeichen, 80 Bit). Ein falscher Code oder
 * eine veränderte Datei fällt beim Öffnen auf. Wer den Code hat, kann den Inhalt lesen und auch weitergeben.
 */
final class ConfigLock {
    /** Ohne 0, O, 1 und I: die verwechselt man beim Abtippen */
    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int ROUNDS = 100_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private ConfigLock() {}

    static String newKey() {
        StringBuilder key = new StringBuilder();
        for (int i = 0; i < 16; i++) key.append(i > 0 && i % 4 == 0 ? "-" : "").append(LETTERS.charAt(RANDOM.nextInt(LETTERS.length())));
        return key.toString();
    }

    /** Eingetippter Code in der Schreibweise von newKey; null, wenn es keiner sein kann */
    static String normal(String typed) {
        if (typed == null || typed.length() > 64) return null;
        String plain = typed.toUpperCase(Locale.ROOT).replaceAll("[\\s-]", "");
        return plain.matches("[" + LETTERS + "]{16}") ? plain.replaceAll("(.{4})(?!$)", "$1-") : null;
    }

    /** Kennung des Schlosses (sein Salz) oder null, wenn der Text keine verschlossene Config ist */
    static String id(String json) {
        if (json == null || !json.contains("\"lock\"")) return null;
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            String salt = root.get("salt").getAsString();
            return root.get("lock").getAsInt() == 1 && bytes(root, "salt").length == 16 && bytes(root, "iv").length == 12 && bytes(root, "data").length > 16 ? salt : null;
        } catch (RuntimeException other) {
            return null;
        }
    }

    static String lock(String content, String key) {
        byte[] salt = new byte[16], iv = new byte[12];
        RANDOM.nextBytes(salt);
        RANDOM.nextBytes(iv);
        try {
            JsonObject root = new JsonObject();
            root.addProperty("client", "WhiteVisuals");
            root.addProperty("lock", 1);
            root.addProperty("salt", Base64.getEncoder().encodeToString(salt));
            root.addProperty("iv", Base64.getEncoder().encodeToString(iv));
            root.addProperty("data", Base64.getEncoder().encodeToString(cipher(Cipher.ENCRYPT_MODE, key, salt, iv).doFinal(content.getBytes(StandardCharsets.UTF_8))));
            return root.toString();
        } catch (GeneralSecurityException error) {
            return null;
        }
    }

    /** Inhalt oder null, wenn der Code nicht passt oder die Datei verändert wurde */
    static String open(String json, String key) {
        if (id(json) == null) return null;
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            return new String(cipher(Cipher.DECRYPT_MODE, key, bytes(root, "salt"), bytes(root, "iv")).doFinal(bytes(root, "data")), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException wrong) {
            return null;
        }
    }

    private static byte[] bytes(JsonObject root, String name) {
        return Base64.getDecoder().decode(root.get(name).getAsString());
    }

    private static Cipher cipher(int mode, String key, byte[] salt, byte[] iv) throws GeneralSecurityException {
        byte[] secret = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(key.toCharArray(), salt, ROUNDS, 256)).getEncoded();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(secret, "AES"), new GCMParameterSpec(128, iv));
        return cipher;
    }
}
