package fr.niferx.regard;

import java.util.Random;

/**
 * Yaw, pitch and "is the player looking at it" math, kept off the server API so it can be tested.
 * Yaw follows Bukkit's {@code Location#setDirection}: 0 looks toward +Z, and positive yaw turns clockwise.
 */
public final class Gaze {

    private Gaze() {
    }

    public static double yawDegrees(double dx, double dz) {
        if (Math.abs(dx) < 1.0e-8 && Math.abs(dz) < 1.0e-8) {
            return 0.0;
        }
        return wrapDegrees(Math.toDegrees(Math.atan2(-dx, dz)));
    }

    public static double pitchDegrees(double dx, double dy, double dz) {
        double horizontal = Math.hypot(dx, dz);
        if (horizontal < 1.0e-8) {
            return dy > 0.0 ? -90.0 : 90.0;
        }
        return Math.toDegrees(Math.atan(-dy / horizontal));
    }

    public static double angleDegrees(double ax, double ay, double az, double bx, double by, double bz) {
        double am = Math.sqrt(ax * ax + ay * ay + az * az);
        double bm = Math.sqrt(bx * bx + by * by + bz * bz);
        if (am < 1.0e-8 || bm < 1.0e-8) {
            return 180.0;
        }
        double dot = (ax * bx + ay * by + az * bz) / (am * bm);
        dot = Math.max(-1.0, Math.min(1.0, dot));
        return Math.toDegrees(Math.acos(dot));
    }

    public static boolean isLookingAt(
            double lookX, double lookY, double lookZ,
            double fromX, double fromY, double fromZ,
            double toX, double toY, double toZ,
            double coneDegrees
    ) {
        return angleDegrees(lookX, lookY, lookZ, toX - fromX, toY - fromY, toZ - fromZ) <= coneDegrees;
    }

    /**
     * @return degrees, positive clockwise, used to place the mob off to the side or behind the player
     */
    public static double offsetDegrees(Random random) {
        double roll = random.nextDouble();
        double magnitude;
        if (roll < 0.60) {
            magnitude = 90.0 + random.nextDouble() * 70.0;
        } else if (roll < 0.85) {
            magnitude = 40.0 + random.nextDouble() * 30.0;
        } else {
            magnitude = 15.0 + random.nextDouble() * 20.0;
        }
        return random.nextBoolean() ? magnitude : -magnitude;
    }

    /** Clockwise rotation of a horizontal direction. Positive degrees turn to the mob's right. */
    public static double[] rotateClockwise(double x, double z, double degrees) {
        double radians = Math.toRadians(degrees);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new double[] {x * cos - z * sin, x * sin + z * cos};
    }

    public static double wrapDegrees(double degrees) {
        double wrapped = degrees % 360.0;
        if (wrapped >= 180.0) {
            wrapped -= 360.0;
        }
        if (wrapped < -180.0) {
            wrapped += 360.0;
        }
        return wrapped;
    }

    /**
     * Where the mob stands relative to the direction someone is facing.
     * Second person speaks to that someone ("derrière vous"); otherwise it names them.
     */
    public static String relativeFrench(
            double lookYaw,
            double fromX,
            double fromZ,
            double toX,
            double toZ,
            boolean secondPerson,
            String name
    ) {
        double diff = wrapDegrees(yawDegrees(toX - fromX, toZ - fromZ) - lookYaw);
        double abs = Math.abs(diff);
        boolean right = diff > 0.0;
        if (abs < 25.0) {
            return secondPerson ? "devant vous" : "devant " + name;
        }
        if (abs > 155.0) {
            return secondPerson ? "derrière vous" : "derrière " + name;
        }
        if (abs < 70.0) {
            if (secondPerson) {
                return right ? "devant, sur votre droite" : "devant, sur votre gauche";
            }
            return right ? "devant " + name + ", sur sa droite" : "devant " + name + ", sur sa gauche";
        }
        if (abs > 110.0) {
            if (secondPerson) {
                return right ? "derrière, sur votre droite" : "derrière, sur votre gauche";
            }
            return right ? "derrière " + name + ", sur sa droite" : "derrière " + name + ", sur sa gauche";
        }
        if (secondPerson) {
            return right ? "sur votre droite" : "sur votre gauche";
        }
        return right ? "sur la droite de " + name : "sur la gauche de " + name;
    }
}
