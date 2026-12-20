package com.ruslan.glitch.world;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.Heightmap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Разрушение чанков с анимацией: каждый столбец чанка начинает исчезать с небольшой случайной задержкой и "тает"
 * сверху вниз блок за блоком в быстром темпе (чанк рассыпается волной). Некоторые чанки вместо этого взмывают в небо.
 */
public final class ChunkEraser {
    public static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
    private static final int MAX_ACTIVE = 8;
    private static final int BLOCKS_PER_TICK = 6;
    private static final int MAX_STEPS = 40;
    private static final int MAX_DELAY = 24;
    private static final int LIFT_STEP = 4;
    private static final int SLAB = 10;

    private static final class Job {
        final ChunkPos pos;
        final int[] y = new int[256];
        final int[] delay = new int[256];
        int tick = 0;
        int finished = 0;
        boolean init = false;
        Job(ChunkPos pos) { this.pos = pos; }
    }

    private static final class Lift {
        final ChunkPos pos;
        final int[] top = new int[256];
        int offset = 0;
        final int rise;
        boolean init = false;
        Lift(ChunkPos pos, int rise) { this.pos = pos; this.rise = rise; }
    }

    private static final ArrayDeque<ChunkPos> queue = new ArrayDeque<>();
    private static final ArrayDeque<Lift> liftQueue = new ArrayDeque<>();
    private static final Set<Long> seen = new HashSet<>();
    private static final List<Job> active = new ArrayList<>();
    private static final List<Lift> lifts = new ArrayList<>();

    private ChunkEraser() {}

    public static void enqueue(ChunkPos p) {
        if (seen.add(p.toLong())) queue.add(p);
    }

    /** Чанк поднимается в небо (верхний слой земли взмывает на rise блоков). */
    public static void enqueueLift(ChunkPos p, int rise) {
        if (seen.add(p.toLong())) liftQueue.add(new Lift(p, rise));
    }

    public static boolean isBusy() {
        return !queue.isEmpty() || !active.isEmpty() || !liftQueue.isEmpty() || !lifts.isEmpty();
    }

    public static void clear() {
        queue.clear();
        liftQueue.clear();
        active.clear();
        lifts.clear();
        seen.clear();
    }

    public static void tick(ServerWorld world) {
        while (active.size() < MAX_ACTIVE && !queue.isEmpty()) {
            ChunkPos p = queue.poll();
            if (world.getChunkManager().isChunkLoaded(p.x, p.z)) active.add(new Job(p));
        }
        while (lifts.size() < 2 && !liftQueue.isEmpty()) {
            Lift l = liftQueue.poll();
            if (world.getChunkManager().isChunkLoaded(l.pos.x, l.pos.z)) lifts.add(l);
        }
        BlockPos.Mutable m = new BlockPos.Mutable();
        BlockState air = Blocks.AIR.getDefaultState();
        int bottom = world.getBottomY();

        Iterator<Job> it = active.iterator();
        while (it.hasNext()) {
            Job j = it.next();
            if (!j.init) {
                for (int col = 0; col < 256; col++) {
                    int x = j.pos.getStartX() + (col & 15), z = j.pos.getStartZ() + (col >> 4);
                    j.y[col] = world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
                    j.delay[col] = world.random.nextInt(MAX_DELAY + 1);
                    if (j.y[col] < bottom) j.finished++;
                }
                j.init = true;
            }
            j.tick++;
            for (int col = 0; col < 256; col++) {
                if (j.y[col] < bottom || j.tick < j.delay[col]) continue;
                int x = j.pos.getStartX() + (col & 15), z = j.pos.getStartZ() + (col >> 4);
                int budget = BLOCKS_PER_TICK, steps = MAX_STEPS;
                while (budget > 0 && steps-- > 0 && j.y[col] >= bottom) {
                    m.set(x, j.y[col], z);
                    if (!world.getBlockState(m).isAir()) {
                        world.setBlockState(m, air, FLAGS);
                        budget--;
                    }
                    j.y[col]--;
                }
                if (j.y[col] < bottom) j.finished++;
            }
            if (j.finished >= 256) it.remove();
        }

        Iterator<Lift> lit = lifts.iterator();
        while (lit.hasNext()) {
            Lift l = lit.next();
            if (!l.init) {
                for (int col = 0; col < 256; col++) {
                    int x = l.pos.getStartX() + (col & 15), z = l.pos.getStartZ() + (col >> 4);
                    l.top[col] = world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z) - 1;
                }
                l.init = true;
            }
            if (l.offset >= l.rise) {
                lit.remove();
                continue;
            }
            for (int col = 0; col < 256; col++) {
                int x = l.pos.getStartX() + (col & 15), z = l.pos.getStartZ() + (col >> 4);
                int t = l.top[col] + l.offset;
                for (int y = t; y > t - SLAB; y--) { // сдвигаем слой вверх, начиная с верхнего блока
                    world.setBlockState(m.set(x, y + LIFT_STEP, z), world.getBlockState(m.set(x, y, z)), FLAGS);
                }
                for (int y = t - SLAB + 1; y <= t - SLAB + LIFT_STEP; y++) world.setBlockState(m.set(x, y, z), air, FLAGS);
            }
            l.offset += LIFT_STEP;
        }
    }
}
