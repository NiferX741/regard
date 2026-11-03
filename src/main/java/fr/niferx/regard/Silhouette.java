package fr.niferx.regard;

import org.bukkit.Axis;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Orientable;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * The figure, built from vanilla blocks so it renders with no resource pack.
 * Every part sits on the same entity position. The transformation places it,
 * and the shared yaw turns the whole body.
 */
final class Silhouette {

    static final NamespacedKey PART = new NamespacedKey("regard", "part");

    /** Head center, before scale. Eyes and the mouth rotate around this point. */
    private static final float PIVOT_X = 0.0f;
    private static final float PIVOT_Y = 2.26f;
    private static final float PIVOT_Z = 0.03f;
    private static final float COCK_Z = (float) Math.toRadians(-18);
    private static final float LOOK_X = (float) Math.toRadians(-8);
    private static final float LURCH_X = (float) Math.toRadians(26);

    private enum Role {
        LIMB, HEAD, MOUTH, EYE
    }

    private record Piece(
            Role role,
            Material material,
            float cx,
            float cy,
            float cz,
            float sx,
            float sy,
            float sz,
            boolean glow,
            boolean shadow
    ) {
        boolean attached() {
            return role != Role.LIMB;
        }
    }

    private static final Piece[] PIECES = {
            new Piece(Role.LIMB, Material.SCULK, 0.00f, 1.22f, 0.00f, 0.40f, 0.92f, 0.24f, false, true),
            new Piece(Role.LIMB, Material.BLACK_CONCRETE, 0.02f, 1.34f, 0.13f, 0.16f, 0.26f, 0.05f, false, false),
            new Piece(Role.LIMB, Material.BLACK_CONCRETE, -0.14f, 0.46f, 0.00f, 0.14f, 0.92f, 0.14f, false, false),
            new Piece(Role.LIMB, Material.BLACK_CONCRETE, 0.16f, 0.43f, 0.03f, 0.12f, 0.86f, 0.12f, false, false),
            new Piece(Role.LIMB, Material.BLACK_CONCRETE, -0.32f, 1.16f, 0.00f, 0.11f, 1.26f, 0.11f, false, false),
            new Piece(Role.LIMB, Material.BLACK_CONCRETE, 0.34f, 0.96f, 0.04f, 0.10f, 1.64f, 0.10f, false, false),
            new Piece(Role.LIMB, Material.MUSHROOM_STEM, 0.00f, 1.78f, 0.00f, 0.12f, 0.16f, 0.12f, false, false),
            new Piece(Role.HEAD, Material.BONE_BLOCK, 0.00f, 2.26f, 0.03f, 0.58f, 0.70f, 0.52f, false, false),
            new Piece(Role.MOUTH, Material.BLACK_CONCRETE, 0.04f, 2.08f, 0.32f, 0.28f, 0.045f, 0.06f, false, false),
            new Piece(Role.EYE, Material.MAGMA_BLOCK, -0.13f, 2.42f, 0.33f, 0.07f, 0.06f, 0.06f, true, false),
            new Piece(Role.EYE, Material.MAGMA_BLOCK, 0.14f, 2.27f, 0.34f, 0.12f, 0.11f, 0.07f, true, false),
            new Piece(Role.EYE, Material.MAGMA_BLOCK, 0.05f, 2.36f, -0.30f, 0.08f, 0.08f, 0.06f, true, false)
    };

    private Silhouette() {
    }

    static int count() {
        return PIECES.length;
    }

    static void configure(BlockDisplay display, int index, float yaw, double scale, boolean scream) {
        Piece piece = PIECES[index];
        float s = (float) scale;
        float cx = piece.cx * s;
        float cy = piece.cy * s;
        float cz = piece.cz * s;
        float sx = piece.sx * s;
        float sy = piece.sy * s;
        float sz = piece.sz * s;
        float tiltX = LOOK_X;
        float tiltZ = COCK_Z;
        if (scream && piece.attached()) {
            tiltX = LURCH_X;
        }
        if (scream && piece.role == Role.MOUTH) {
            sy = 0.24f * s;
            sz = 0.09f * s;
            cy -= 0.05f * s;
        }

        Quaternionf rotation = piece.attached()
                ? new Quaternionf().rotateX(tiltX).rotateZ(tiltZ)
                : new Quaternionf();
        Vector3f center = new Vector3f(cx, cy, cz);
        if (piece.attached()) {
            Vector3f pivot = new Vector3f(PIVOT_X * s, PIVOT_Y * s, PIVOT_Z * s);
            Vector3f offset = new Vector3f(center).sub(pivot);
            rotation.transform(offset);
            center = new Vector3f(pivot).add(offset);
        }
        Vector3f half = new Vector3f(sx * 0.5f, sy * 0.5f, sz * 0.5f);
        rotation.transform(half);
        Vector3f translation = new Vector3f(center).sub(half);

        display.setBlock(block(piece.material));
        display.setTransformation(new Transformation(
                translation,
                new Quaternionf(rotation),
                new Vector3f(sx, sy, sz),
                new Quaternionf()
        ));
        display.setInterpolationDuration(scream ? 8 : 0);
        display.setInterpolationDelay(0);
        display.setTeleportDuration(0);
        display.setBillboard(Display.Billboard.FIXED);
        display.setViewRange(2.5f);
        display.setBrightness(piece.glow ? new Display.Brightness(15, 15) : null);
        display.setShadowRadius(piece.shadow ? 0.45f : 0.0f);
        display.setShadowStrength(piece.shadow ? 0.8f : 0.0f);
        display.setGravity(false);
        display.setInvulnerable(true);
        display.setSilent(true);
        display.setPersistent(true);
        display.setRotation(yaw, 0.0f);
        display.getPersistentDataContainer().set(PART, PersistentDataType.INTEGER, index);
    }

    static void scream(List<UUID> parts, double scale) {
        for (UUID id : parts) {
            Entity entity = Bukkit.getEntity(id);
            if (!(entity instanceof BlockDisplay display)) {
                continue;
            }
            Integer index = display.getPersistentDataContainer().get(PART, PersistentDataType.INTEGER);
            if (index == null || index < 0 || index >= PIECES.length) {
                continue;
            }
            configure(display, index, display.getYaw(), scale, true);
        }
    }

    private static BlockData block(Material material) {
        if (material == Material.BONE_BLOCK) {
            Orientable bone = (Orientable) material.createBlockData();
            bone.setAxis(Axis.Z);
            return bone;
        }
        return material.createBlockData();
    }
}
