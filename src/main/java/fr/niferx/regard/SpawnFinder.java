package fr.niferx.regard;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.Random;

/** Picks a patch of ground far from the player, off to the side or behind them, with a clear view. */
final class SpawnFinder {

    private SpawnFinder() {
    }

    static Location find(Player player, RegardConfig config, Random random) {
        World world = player.getWorld();
        Location feet = player.getLocation();
        double[] look = horizontalLook(feet);

        for (int attempt = 0; attempt < 32; attempt++) {
            double distance = config.distanceMin + random.nextDouble() * (config.distanceMax - config.distanceMin);
            double[] rotated = Gaze.rotateClockwise(look[0], look[1], Gaze.offsetDegrees(random));
            double x = feet.getX() + rotated[0] * distance;
            double z = feet.getZ() + rotated[1] * distance;
            int blockX = (int) Math.floor(x);
            int blockZ = (int) Math.floor(z);

            Location borderProbe = new Location(world, x, feet.getY(), z);
            if (!world.getWorldBorder().isInside(borderProbe)) {
                continue;
            }

            Location spot = nearestFloor(world, blockX, blockZ, feet.getBlockY());
            if (spot == null) {
                continue;
            }
            double horizontal = Math.hypot(spot.getX() - feet.getX(), spot.getZ() - feet.getZ());
            double vertical = Math.abs(spot.getY() - feet.getY());
            if (horizontal < config.distanceMin - 2.0 || horizontal > config.distanceMax + 6.0) {
                continue;
            }
            if (vertical > 24.0) {
                continue;
            }
            if (crowded(world, player, spot)) {
                continue;
            }

            Location eyes = spot.clone().add(0.0, 2.5, 0.0);
            if (!canSee(world, player.getEyeLocation(), eyes)) {
                continue;
            }

            Vector toward = player.getEyeLocation().toVector().subtract(eyes.toVector());
            spot.setDirection(toward);
            spot.setPitch(0.0f);
            return spot;
        }
        return null;
    }

    private static double[] horizontalLook(Location location) {
        Vector direction = location.getDirection();
        direction.setY(0.0);
        if (direction.lengthSquared() < 1.0e-6) {
            return new double[] {0.0, 1.0};
        }
        direction.normalize();
        return new double[] {direction.getX(), direction.getZ()};
    }

    private static Location nearestFloor(World world, int x, int z, int playerY) {
        int top = Math.min(world.getMaxHeight() - 3, playerY + 16);
        int bottom = Math.max(world.getMinHeight() + 1, playerY - 24);
        Location best = null;
        int bestGap = Integer.MAX_VALUE;
        for (int y = top; y >= bottom; y--) {
            int gap = Math.abs(y - playerY);
            if (gap >= bestGap) {
                continue;
            }
            if (!standable(world, x, y, z)) {
                continue;
            }
            bestGap = gap;
            best = new Location(world, x + 0.5, y, z + 0.5);
            if (gap <= 1) {
                break;
            }
        }
        return best;
    }

    private static boolean standable(World world, int x, int y, int z) {
        if (!isSafeFloor(world.getBlockAt(x, y - 1, z))) {
            return false;
        }
        return isClear(world.getBlockAt(x, y, z))
                && isClear(world.getBlockAt(x, y + 1, z))
                && isClear(world.getBlockAt(x, y + 2, z));
    }

    private static boolean isSafeFloor(Block block) {
        Material type = block.getType();
        if (!type.isSolid()) {
            return false;
        }
        String name = type.name();
        return !name.contains("LAVA")
                && !name.contains("MAGMA")
                && !name.contains("CACTUS")
                && !name.contains("CAMPFIRE")
                && !name.contains("FIRE")
                && type != Material.POWDER_SNOW;
    }

    private static boolean isClear(Block block) {
        Material type = block.getType();
        if (type == Material.WATER || type == Material.LAVA || type == Material.BUBBLE_COLUMN) {
            return false;
        }
        return block.isPassable();
    }

    private static boolean crowded(World world, Player target, Location spot) {
        for (Player other : world.getPlayers()) {
            if (other.getUniqueId().equals(target.getUniqueId())) {
                continue;
            }
            if (other.getLocation().distanceSquared(spot) < 12.0 * 12.0) {
                return true;
            }
        }
        return false;
    }

    /** Glass and other non-occluding blocks do not hide him. Stone does. */
    private static boolean canSee(World world, Location from, Location to) {
        Vector goal = to.toVector();
        Location cursor = from.clone();
        for (int hop = 0; hop < 8; hop++) {
            Vector remaining = goal.clone().subtract(cursor.toVector());
            double distance = remaining.length();
            if (distance <= 0.4) {
                return true;
            }
            Vector step = remaining.multiply(1.0 / distance);
            RayTraceResult hit = world.rayTraceBlocks(cursor, step, distance, FluidCollisionMode.NEVER, true);
            if (hit == null || hit.getHitBlock() == null) {
                return true;
            }
            if (hit.getHitBlock().getType().isOccluding()) {
                return false;
            }
            cursor = hit.getHitPosition().toLocation(world).add(step.clone().multiply(0.45));
        }
        return false;
    }
}
