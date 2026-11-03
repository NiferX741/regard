package fr.niferx.regard;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Builds the resource pack zip from the classpath. No server types, so it can be tested alone. */
final class PackZip {

    static final String[] ENTRIES = {
            "pack.mcmeta",
            "assets/regard/items/observateur.json",
            "assets/regard/items/observateur_cri.json",
            "assets/regard/models/entity/observateur.json",
            "assets/regard/models/entity/observateur_cri.json",
            "assets/regard/textures/entity/observateur.png"
    };

    private PackZip() {
    }

    static byte[] build(ClassLoader loader) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (String entry : ENTRIES) {
                byte[] bytes = read(loader, "pack/" + entry);
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(bytes);
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }

    static String sha1(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(data);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static byte[] read(ClassLoader loader, String path) throws IOException {
        try (InputStream in = loader.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("Ressource absente du jar : " + path);
            }
            return in.readAllBytes();
        }
    }
}
