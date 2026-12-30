package uz.choylashamiz.app.net;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Small secrets only. A missing key or a damaged file requires a new sign-in. */
final class SecretFiles implements Session.Storage {
    private static final String ALIAS = "uz.choylashamiz.session.v1";
    private static final String PROVIDER = "AndroidKeyStore";
    private static final String TRANSFORM = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private final File directory;

    SecretFiles(Context context) {
        directory = context.getNoBackupFilesDir();
    }

    private SecretKey key() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance(PROVIDER);
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(ALIAS, null);
        if (existing != null) return existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER);
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build());
        return generator.generateKey();
    }

    @Override
    public synchronized String read(String name) throws IOException {
        AtomicFile file = new AtomicFile(new File(directory, name));
        byte[] bytes;
        try {
            bytes = file.readFully();
        } catch (java.io.FileNotFoundException absent) {
            return null;
        }
        if (bytes.length < IV_LENGTH + 16) {
            file.delete();
            return null;
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORM);
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Arrays.copyOf(bytes, IV_LENGTH)));
            cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
            byte[] plain = cipher.doFinal(bytes, IV_LENGTH, bytes.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (AEADBadTagException damaged) {
            file.delete();
            return null;
        } catch (GeneralSecurityException failure) {
            throw new IOException(failure);
        }
    }

    @Override
    public synchronized void write(String name, String value) throws IOException {
        AtomicFile file = new AtomicFile(new File(directory, name));
        if (value == null) {
            file.delete();
            if (file.getBaseFile().exists()) throw new IOException();
            return;
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORM);
            cipher.init(Cipher.ENCRYPT_MODE, key());
            cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] iv = cipher.getIV();
            if (iv.length != IV_LENGTH) throw new IOException();
            FileOutputStream stream = file.startWrite();
            try {
                stream.write(iv);
                stream.write(encrypted);
                file.finishWrite(stream);
            } catch (IOException failure) {
                file.failWrite(stream);
                throw failure;
            }
        } catch (GeneralSecurityException failure) {
            throw new IOException(failure);
        }
    }
}
