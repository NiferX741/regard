package fr.niferx.regard;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackZipTest {

    @Test
    void packContainsTheFigureAndTargets263() throws IOException {
        byte[] zip = PackZip.build(PackZipTest.class.getClassLoader());
        String hash = PackZip.sha1(zip);
        assertEquals(40, hash.length());
        assertTrue(hash.chars().allMatch(character -> "0123456789abcdef".indexOf(character) >= 0));

        boolean meta = false;
        boolean texture = false;
        boolean calm = false;
        boolean scream = false;
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                byte[] body = in.readAllBytes();
                switch (entry.getName()) {
                    case "pack.mcmeta" -> {
                        meta = true;
                        String text = new String(body);
                        assertTrue(text.contains("97"));
                        assertTrue(text.contains("min_format"));
                    }
                    case "assets/regard/textures/entity/observateur.png" -> {
                        texture = true;
                        assertTrue(body.length > 8);
                        assertEquals((byte) 0x89, body[0]);
                    }
                    case "assets/regard/models/entity/observateur.json" -> {
                        calm = true;
                        String text = new String(body);
                        assertTrue(text.contains("\"shade\": false"));
                        assertTrue(text.contains("-22.5"));
                    }
                    case "assets/regard/models/entity/observateur_cri.json" -> {
                        scream = true;
                        assertTrue(new String(body).contains("22.5"));
                    }
                    default -> {
                    }
                }
            }
        }
        assertTrue(meta);
        assertTrue(texture);
        assertTrue(calm);
        assertTrue(scream);
        assertNotNull(hash);
    }
}
