package com.example.planer.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Держит случайный ключ базы в Android Keystore. Наружу выходит только
 * расшифрованный ключ в памяти процесса: на диск он пишется обёрнутым
 * AES-GCM-ключом, который нельзя извлечь из Keystore.
 */
public final class DatabaseKeyStore {
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "planner_db_key_v1";
    private static final String PREFS = "planner_secret";
    private static final String PREF_WRAPPED_KEY = "db_key_wrapped";
    private static final int GCM_TAG_BITS = 128;
    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;

    private DatabaseKeyStore() {
    }

    public static synchronized byte[] getOrCreateKey(Context context) throws Exception {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        KeyStore keyStore = KeyStore.getInstance(ANDROID_KEYSTORE);
        keyStore.load(null);

        SecretKey wrappingKey;
        if (keyStore.containsAlias(KEY_ALIAS)) {
            wrappingKey = (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        } else {
            KeyGenerator generator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build();
            generator.init(spec);
            wrappingKey = generator.generateKey();
        }

        String stored = prefs.getString(PREF_WRAPPED_KEY, null);
        if (stored != null) {
            String[] parts = stored.split(":", 2);
            if (parts.length == 2) {
                try {
                    byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
                    byte[] wrapped = Base64.decode(parts[1], Base64.NO_WRAP);
                    if (iv.length == IV_BYTES) {
                        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                        cipher.init(Cipher.DECRYPT_MODE, wrappingKey,
                                new GCMParameterSpec(GCM_TAG_BITS, iv));
                        byte[] raw = cipher.doFinal(wrapped);
                        if (raw.length == KEY_BYTES) return raw;
                    }
                } catch (Exception ignored) {
                }
            }
            throw new IllegalStateException("Ключ базы не расшифрован");
        }

        byte[] raw = new byte[KEY_BYTES];
        new SecureRandom().nextBytes(raw);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey);
        byte[] wrapped = cipher.doFinal(raw);
        String value = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP)
                + ":" + Base64.encodeToString(wrapped, Base64.NO_WRAP);
        prefs.edit().putString(PREF_WRAPPED_KEY, value).commit();
        return raw;
    }
}
