package dev.ixa;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Removes blocks inside capsules, spread over ticks so the server does not stall. */
public class BlockBreaker {
    public static final boolean BREAK_BEDROCK = false;
    private static final int MAX_CHANGES = 40000;
    private static final long MAX_NANOS = 30_000_000L;
    private static final ArrayDeque<Task> JOBS = new ArrayDeque<>();

    static void add(ServerLevel level, Vec3 from, Vec3 to, double radius, Vec3 safe) {
        int parts = Math.max(1, (int) Math.ceil(from.distanceTo(to) / 8));
        for (int i = 0; i < parts; i++)
            JOBS.add(new Job(level, from.lerp(to, (double) i / parts), from.lerp(to, (double) (i + 1) / parts), radius, safe));
    }

    private interface Task {
        boolean run(int[] changed);
    }

    /** Spherical crater that grows outward from the centre, column by column. */
    static void crater(ServerLevel level, Vec3 center, int radius, Vec3 safe) {
        List<int[]> columns = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++)
                if (dx * dx + dz * dz <= radius * radius) columns.add(new int[]{dx, dz});
        columns.sort(Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        BlockPos o = BlockPos.containing(center);
        Job helper = new Job(level, center, center, 1, safe);
        JOBS.addFirst(new Task() {
            int index, y = Integer.MIN_VALUE;

            @Override
            public boolean run(int[] changed) {
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                for (int n = 0; n < 2048; n++) {
                    if (index >= columns.size()) return true;
                    int[] c = columns.get(index);
                    int h = (int) Math.sqrt(radius * radius - c[0] * c[0] - c[1] * c[1]);
                    if (y == Integer.MIN_VALUE) y = Math.min(o.getY() + h, level.getMaxBuildHeight() - 1);
                    if (y < Math.max(o.getY() - h, level.getMinBuildHeight())) {
                        index++;
                        y = Integer.MIN_VALUE;
                        continue;
                    }
                    pos.set(o.getX() + c[0], y--, o.getZ() + c[1]);
                    helper.x = pos.getX();
                    helper.y = pos.getY();
                    helper.z = pos.getZ();
                    if (!helper.isSafe() && helper.destroy(pos, changed[0])) changed[0]++;
                }
                return false;
            }
        });
    }

    static void clear() { JOBS.clear(); }

    static void tick() {
        long start = System.nanoTime();
        int[] changed = {0};
        while (!JOBS.isEmpty() && changed[0] < MAX_CHANGES && System.nanoTime() - start < MAX_NANOS) {
            if (JOBS.peek().run(changed)) JOBS.poll();
        }
    }

    static double distSqr(double x, double y, double z, Vec3 a, Vec3 b) {
        double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
        double len = dx * dx + dy * dy + dz * dz;
        double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - a.x) * dx + (y - a.y) * dy + (z - a.z) * dz) / len));
        double ex = x - a.x - dx * t, ey = y - a.y - dy * t, ez = z - a.z - dz * t;
        return ex * ex + ey * ey + ez * ez;
    }

    private static class Job implements Task {
        final ServerLevel level;
        final Vec3 a, b, safe;
        final double radius;
        final int x0, y0, z0, x1, y1, z1;
        int x, y, z;

        Job(ServerLevel level, Vec3 a, Vec3 b, double radius, Vec3 safe) {
            this.level = level;
            this.a = a;
            this.b = b;
            this.safe = safe;
            this.radius = radius;
            x0 = (int) Math.floor(Math.min(a.x, b.x) - radius);
            x1 = (int) Math.ceil(Math.max(a.x, b.x) + radius);
            y0 = Math.max(level.getMinBuildHeight(), (int) Math.floor(Math.min(a.y, b.y) - radius));
            y1 = Math.min(level.getMaxBuildHeight() - 1, (int) Math.ceil(Math.max(a.y, b.y) + radius));
            z0 = (int) Math.floor(Math.min(a.z, b.z) - radius);
            z1 = (int) Math.ceil(Math.max(a.z, b.z) + radius);
            x = x0;
            y = y1; // top down
            z = z0;
        }

        /** Returns true when finished. Checks at most 8192 positions per call. */
        public boolean run(int[] changed) {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int n = 0; n < 8192; n++) {
                if (y < y0) return true;
                if (distSqr(x + 0.5, y + 0.5, z + 0.5, a, b) <= radius * radius && !isSafe()) {
                    pos.set(x, y, z);
                    if (level.hasChunkAt(pos) && destroy(pos, changed[0])) changed[0]++;
                }
                if (++x > x1) {
                    x = x0;
                    if (++z > z1) {
                        z = z0;
                        y--;
                    }
                }
            }
            return false;
        }

        /** Keeps the footing under the caster. */
        boolean isSafe() {
            double dx = x + 0.5 - safe.x, dz = z + 0.5 - safe.z;
            return dx * dx + dz * dz <= 16 && y >= safe.y - 6 && y <= safe.y + 2;
        }

        boolean destroy(BlockPos pos, int count) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || (!BREAK_BEDROCK && state.is(Blocks.BEDROCK))) return false;
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof Clearable c) c.clearContent(); // no item spill; contents are lost
            if (count % 600 == 0) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 25, 1.5, 1.5, 1.5, 0.2);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            return true;
        }
    }
}
