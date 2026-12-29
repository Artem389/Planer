package com.example.planer.backup;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Формат резервной копии: заголовок PLANERBK, версия, число итераций PBKDF2,
 * соль, IV и AES-GCM-шифротекст. Заголовок входит в AAD, поэтому его правка
 * тоже ломает проверку тега.
 */
public final class BackupCrypto {
    private static final byte[] MAGIC = "PLANERBK".getBytes(StandardCharsets.US_ASCII);
    private static final int FORMAT_VERSION = 1;
    private static final int ITERATIONS = 200_000;
    private static final int MIN_ITERATIONS = 10_000;
    private static final int MAX_ITERATIONS = 1_000_000;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BITS = 256;
    private static final int HEADER_BYTES = MAGIC.length + 1 + 4 + SALT_BYTES + IV_BYTES;

    private BackupCrypto() {
    }

    public static byte[] encrypt(byte[] plaintext, String password) throws GeneralSecurityException {
        byte[] salt = new byte[SALT_BYTES];
        byte[] iv = new byte[IV_BYTES];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(iv);

        byte[] header = buildHeader(salt, iv, ITERATIONS);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, ITERATIONS),
                new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(header);
        byte[] encrypted = cipher.doFinal(plaintext);

        byte[] result = new byte[header.length + encrypted.length];
        System.arraycopy(header, 0, result, 0, header.length);
        System.arraycopy(encrypted, 0, result, header.length, encrypted.length);
        Arrays.fill(salt, (byte) 0);
        return result;
    }

    public static byte[] decrypt(byte[] file, String password) throws GeneralSecurityException {
        if (file == null || file.length <= HEADER_BYTES) {
            throw new GeneralSecurityException("Файл слишком короткий");
        }
        for (int i = 0; i < MAGIC.length; i++) {
            if (file[i] != MAGIC[i]) {
                throw new GeneralSecurityException("Неверный формат файла");
            }
        }
        int version = file[MAGIC.length] & 0xff;
        if (version != FORMAT_VERSION) {
            throw new GeneralSecurityException("Версия файла не поддерживается");
        }
        int headerOffset = MAGIC.length + 1;
        int iterations = readInt(file, headerOffset);
        if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS) {
            throw new GeneralSecurityException("Неверные параметры файла");
        }
        byte[] salt = Arrays.copyOfRange(file, headerOffset + 4, headerOffset + 4 + SALT_BYTES);
        byte[] iv = Arrays.copyOfRange(file, headerOffset + 4 + SALT_BYTES,
                headerOffset + 4 + SALT_BYTES + IV_BYTES);
        byte[] header = Arrays.copyOfRange(file, 0, HEADER_BYTES);
        byte[] ciphertext = Arrays.copyOfRange(file, HEADER_BYTES, file.length);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations),
                new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(header);
        byte[] plaintext = cipher.doFinal(ciphertext);
        Arrays.fill(salt, (byte) 0);
        return plaintext;
    }

    private static byte[] buildHeader(byte[] salt, byte[] iv, int iterations) {
        byte[] header = new byte[HEADER_BYTES];
        int offset = 0;
        System.arraycopy(MAGIC, 0, header, offset, MAGIC.length);
        offset += MAGIC.length;
        header[offset++] = (byte) FORMAT_VERSION;
        writeInt(header, offset, iterations);
        offset += 4;
        System.arraycopy(salt, 0, header, offset, SALT_BYTES);
        offset += SALT_BYTES;
        System.arraycopy(iv, 0, header, offset, IV_BYTES);
        return header;
    }

    private static SecretKeySpec deriveKey(String password, byte[] salt, int iterations)
            throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return new SecretKeySpec(factory.generateSecret(spec).getEncoded(), "AES");
        } finally {
            spec.clearPassword();
        }
    }

    private static void writeInt(byte[] target, int offset, int value) {
        target[offset] = (byte) (value >>> 24);
        target[offset + 1] = (byte) (value >>> 16);
        target[offset + 2] = (byte) (value >>> 8);
        target[offset + 3] = (byte) value;
    }

    private static int readInt(byte[] source, int offset) {
        return ((source[offset] & 0xff) << 24)
                | ((source[offset + 1] & 0xff) << 16)
                | ((source[offset + 2] & 0xff) << 8)
                | (source[offset + 3] & 0xff);
    }
}
