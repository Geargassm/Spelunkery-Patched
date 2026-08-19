package com.ordana.spelunkery.utils;

import com.ordana.spelunkery.reg.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/**
 * Pulls experience orbs towards a nearby nephrite siphon.
 * <p>
 * This runs for every orb on every tick, so it avoids the stream pipeline, the {@link java.util.Optional}
 * and the four intermediate vectors the straightforward version costs. The searched offsets are
 * precomputed once in the same order {@code BlockPos.withinManhattan} walks them, so the orb still
 * locks onto exactly the same siphon as before, just without rebuilding the search each tick.
 */
public final class SiphonAttraction {

    private static final int RANGE_XZ = 4;
    private static final int RANGE_Y = 2;

    /** Offsets of the searched box as x, y, z triples, ordered nearest first. */
    private static final byte[] OFFSETS = buildOffsets();

    /** Entities tick on a single thread per side, so one reusable cursor per thread is plenty. */
    private static final ThreadLocal<BlockPos.MutableBlockPos> CURSOR = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

    private SiphonAttraction() {
    }

    private static byte[] buildOffsets() {
        int span = 2 * RANGE_XZ + 1;
        byte[] offsets = new byte[span * span * (2 * RANGE_Y + 1) * 3];
        int index = 0;
        int maxDistance = 2 * RANGE_XZ + RANGE_Y;
        //the same walk BlockPos.withinManhattan performs, down to the order within each shell
        for (int distance = 0; distance <= maxDistance; distance++) {
            int maxX = Math.min(RANGE_XZ, distance);
            for (int x = -maxX; x <= maxX; x++) {
                int maxY = Math.min(RANGE_Y, distance - Math.abs(x));
                for (int y = -maxY; y <= maxY; y++) {
                    int z = distance - Math.abs(x) - Math.abs(y);
                    if (z > RANGE_XZ) continue;
                    offsets[index++] = (byte) x;
                    offsets[index++] = (byte) y;
                    offsets[index++] = (byte) z;
                    if (z != 0) {
                        offsets[index++] = (byte) x;
                        offsets[index++] = (byte) y;
                        offsets[index++] = (byte) -z;
                    }
                }
            }
        }
        return offsets;
    }

    public static void apply(ExperienceOrb orb, Level level) {
        Block siphon = ModBlocks.NEPHRITE_SIPHON.get();
        BlockPos orbPos = orb.blockPosition();
        int originX = orbPos.getX();
        int originY = orbPos.getY();
        int originZ = orbPos.getZ();
        BlockPos.MutableBlockPos cursor = CURSOR.get();
        byte[] offsets = OFFSETS;

        for (int i = 0; i < offsets.length; i += 3) {
            cursor.set(originX + offsets[i], originY + offsets[i + 1], originZ + offsets[i + 2]);
            if (!level.getBlockState(cursor).is(siphon)) continue;

            //closest siphon found; the walk is ordered so nothing nearer can follow
            double dx = (cursor.getX() + 0.5) - orb.getX();
            double dy = (cursor.getY() + 0.5) - orb.getY();
            double dz = (cursor.getZ() + 0.5) - orb.getZ();
            double d = dx * dx + dy * dy + dz * dz;
            if (d < 64.0D) {
                double length = Math.sqrt(d);
                double e = 1.0D - length / 8.0D;
                //Vec3.normalize() collapses to zero below this threshold, so match it rather than dividing
                double scale = length < 1.0E-4D ? 0.0D : (e * e * 0.1D) / length;
                Vec3 movement = orb.getDeltaMovement();
                orb.setDeltaMovement(movement.x + dx * scale, movement.y + dy * scale, movement.z + dz * scale);
            }
            return;
        }
    }
}
