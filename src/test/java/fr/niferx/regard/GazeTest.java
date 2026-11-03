package fr.niferx.regard;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GazeTest {

    @Test
    void yawMatchesBukkitAxes() {
        assertEquals(0.0, Gaze.yawDegrees(0, 1), 1.0e-6);
        assertEquals(90.0, Gaze.yawDegrees(-1, 0), 1.0e-6);
        assertEquals(-90.0, Gaze.yawDegrees(1, 0), 1.0e-6);
        assertEquals(180.0, Math.abs(Gaze.yawDegrees(0, -1)), 1.0e-6);
    }

    @Test
    void pitchLooksUpAndStaysLevel() {
        assertEquals(-90.0, Gaze.pitchDegrees(0, 1, 0), 1.0e-6);
        assertEquals(90.0, Gaze.pitchDegrees(0, -1, 0), 1.0e-6);
        assertEquals(0.0, Gaze.pitchDegrees(0, 0, 1), 1.0e-6);
    }

    @Test
    void wrapKeepsAnglesInRange() {
        assertEquals(-170.0, Gaze.wrapDegrees(190.0), 1.0e-6);
        assertEquals(170.0, Gaze.wrapDegrees(-190.0), 1.0e-6);
        assertEquals(-180.0, Gaze.wrapDegrees(180.0), 1.0e-6);
    }

    @Test
    void lookingStraightAtADistantPoint() {
        assertTrue(Gaze.isLookingAt(0, 0, 1, 0, 0, 0, 0, 0, 40, 8));
        assertTrue(Gaze.isLookingAt(0, 0, 1, 0, 0, 0, 2, 0, 40, 8));
        assertFalse(Gaze.isLookingAt(0, 0, 1, 0, 0, 0, 0, 0, -40, 8));
        assertFalse(Gaze.isLookingAt(0, 0, 1, 0, 0, 0, 20, 0, 40, 8));
    }

    @Test
    void aZeroLookVectorDoesNotCount() {
        assertFalse(Gaze.isLookingAt(0, 0, 0, 0, 0, 0, 0, 0, 10, 30));
    }

    @Test
    void clockwiseRotationTurnsSouthTowardWest() {
        double[] turned = Gaze.rotateClockwise(0, 1, 90);
        assertEquals(-1.0, turned[0], 1.0e-6);
        assertEquals(0.0, turned[1], 1.0e-6);
        double length = Math.hypot(turned[0], turned[1]);
        assertEquals(1.0, length, 1.0e-6);
    }

    @Test
    void offsetsStayOffTheNoseAndPreferTheSides() {
        Random random = new Random(7);
        int wide = 0;
        for (int i = 0; i < 1000; i++) {
            double offset = Math.abs(Gaze.offsetDegrees(random));
            assertTrue(offset >= 15.0 && offset <= 160.0);
            if (offset >= 90.0) {
                wide++;
            }
        }
        assertTrue(wide > 500);
    }

    @Test
    void relativePlaceUsesThePlayersRight() {
        // Facing +Z (south). West (-X) is on the right.
        assertEquals("sur votre droite", Gaze.relativeFrench(0, 0, 0, -10, 0, true, "Alex"));
        assertEquals("sur votre gauche", Gaze.relativeFrench(0, 0, 0, 10, 0, true, "Alex"));
        assertEquals("devant vous", Gaze.relativeFrench(0, 0, 0, 0, 10, true, "Alex"));
        assertEquals("derrière vous", Gaze.relativeFrench(0, 0, 0, 0, -10, true, "Alex"));
        assertEquals("sur la droite de Alex", Gaze.relativeFrench(0, 0, 0, -10, 0, false, "Alex"));
    }

    @Test
    void descriptorDeclaresPaper263() throws Exception {
        String yml;
        try (InputStream in = GazeTest.class.getClassLoader().getResourceAsStream("plugin.yml")) {
            assertNotNull(in);
            yml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(yml.contains("api-version: '26.3'"));
        assertTrue(yml.contains("main: fr.niferx.regard.RegardPlugin"));
        assertFalse(yml.contains("${version}"));
    }
}
