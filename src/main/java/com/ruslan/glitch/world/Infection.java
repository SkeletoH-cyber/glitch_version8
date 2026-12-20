package com.ruslan.glitch.world;

import com.ruslan.glitch.block.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;

/**
 * "Заражение": тёмные блоки Глича проступают в деревьях и в земле. Работает только после того, как Глич зашёл в мир.
 * Палитра спокойная (яркие глитч-блоки редки), зато расползается по ВСЕМУ исследованному миру, а не только возле игрока.
 * active читается и из потоков генерации мира, поэтому volatile.
 */
public final class Infection {
    public static volatile boolean active = false;
    private static final int F = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;

    private Infection() {}

    /** Заражает места вокруг игрока на расстоянии 30-110 блоков. */
    public static void pass(ServerWorld w, ServerPlayerEntity p, int tries) {
        Random r = w.random;
        for (int i = 0; i < tries; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            int d = 30 + r.nextInt(80);
            int x = p.getBlockX() + (int) (Math.cos(ang) * d);
            int z = p.getBlockZ() + (int) (Math.sin(ang) * d);
            if (!w.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) continue;
            infectColumn(w, x, z, r);
        }
    }

    /**
     * Запоминает чанки, где бывал игрок, и заражает случайные места вокруг ЛЮБОГО из них (даже далеко от игрока,
     * чанк подгружается из файла мира). Так заражение видно по всему миру.
     */
    public static void rememberAndSpread(ServerWorld w, GlitchState st, ServerPlayerEntity p, long now, Random r, int stage) {
        if (now % 200 == 0) {
            ChunkPos pc = p.getChunkPos();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) st.rememberChunk(ChunkPos.toLong(pc.x + dx, pc.z + dz), r);
        }
        if (st.visitedChunks.isEmpty() || r.nextInt(6) != 0) return; // ошибок мало: примерно раз в 6 секунд
        long key = st.visitedChunks.get(r.nextInt(st.visitedChunks.size()));
        int cx = ChunkPos.getPackedX(key) + r.nextInt(13) - 6, cz = ChunkPos.getPackedZ(key) + r.nextInt(13) - 6;
        w.getChunk(cx, cz);
        infectColumn(w, cx * 16 + r.nextInt(16), cz * 16 + r.nextInt(16), r);
    }

    private static Block pick(Random r, Block... b) {
        return b[r.nextInt(b.length)];
    }

    private static Block leafBlock(Random r) {
        return pick(r, ModBlocks.VOID_BLOCK, ModBlocks.VOID_BLOCK, ModBlocks.VOID_BLOCK, ModBlocks.VOID_BLOCK, ModBlocks.VOID_BLOCK,
                ModBlocks.VOID_BLOCK, ModBlocks.VOID_BLOCK, ModBlocks.GLITCH_BLOCK, ModBlocks.GLITCH_BLOCK, ModBlocks.ERROR_BLOCK);
    }

    private static Block groundBlock(Random r) {
        if (r.nextInt(100) < 3) return ModBlocks.GLITCH_BLOCK;
        return pick(r, ModBlocks.CORRUPTED_DIRT, ModBlocks.CORRUPTED_DIRT, ModBlocks.CORRUPTED_DIRT, ModBlocks.CORRUPTED_DIRT,
                ModBlocks.CORRUPTED_STONE, ModBlocks.CORRUPTED_STONE, ModBlocks.CORRUPTED_STONE,
                ModBlocks.CORRUPTED_GRASS, ModBlocks.CORRUPTED_GRASS, ModBlocks.VOID_BLOCK);
    }

    /** Заражает дерево (листья и ствол) или землю в точке x,z. Работает и во время генерации чанка. */
    public static boolean infectColumn(StructureWorldAccess w, int x, int z, Random r) {
        int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
        BlockPos.Mutable m = new BlockPos.Mutable(x, top - 1, z);
        BlockState s = w.getBlockState(m);

        if (s.isIn(BlockTags.LEAVES)) {
            int n = 1 + r.nextInt(3);
            for (int i = 0; i < n; i++) {
                m.set(x + r.nextInt(3) - 1, top - 1 - r.nextInt(2), z + r.nextInt(3) - 1);
                if (w.getBlockState(m).isIn(BlockTags.LEAVES)) w.setBlockState(m, leafBlock(r).getDefaultState(), F);
            }
            for (int dy = 2; dy <= 14; dy++) {
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        m.set(x + dx, top - dy, z + dz);
                        if (w.getBlockState(m).isIn(BlockTags.LOGS)) {
                            w.setBlockState(m, (r.nextInt(4) == 0 ? ModBlocks.GLITCH_BLOCK : ModBlocks.CORRUPTED_PLANKS).getDefaultState(), F);
                            return true;
                        }
                    }
                }
            }
            return true;
        }
        if (s.isIn(BlockTags.LOGS)) {
            w.setBlockState(m, ModBlocks.CORRUPTED_PLANKS.getDefaultState(), F);
            return true;
        }

        if (s.isAir() || !s.getFluidState().isEmpty() || s.hasBlockEntity() || !s.isFullCube(w, m)) return false;
        w.setBlockState(m, groundBlock(r).getDefaultState(), F);
        int extra = r.nextInt(3);
        for (int i = 0; i < extra; i++) {
            int nx = x + r.nextInt(5) - 2, nz = z + r.nextInt(5) - 2;
            int ny = w.getTopY(Heightmap.Type.MOTION_BLOCKING, nx, nz) - 1;
            m.set(nx, ny, nz);
            BlockState ns = w.getBlockState(m);
            if (!ns.isAir() && ns.getFluidState().isEmpty() && !ns.hasBlockEntity() && ns.isFullCube(w, m)
                    && !ns.isIn(BlockTags.LEAVES) && !ns.isIn(BlockTags.LOGS)) {
                w.setBlockState(m, (r.nextBoolean() ? ModBlocks.CORRUPTED_DIRT : ModBlocks.CORRUPTED_STONE).getDefaultState(), F);
            }
        }
        return true;
    }
}
