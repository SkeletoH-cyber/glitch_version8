package com.ruslan.glitch.world;

import com.ruslan.glitch.GlitchMod;
import com.ruslan.glitch.block.ModBlocks;
import com.ruslan.glitch.entity.GlitchCrawlerEntity;
import com.ruslan.glitch.entity.GlitchEntity;
import com.ruslan.glitch.entity.GlitchWalkerEntity;
import com.ruslan.glitch.entity.GlitchMinionEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Миры Глича. Они ОГРОМНЫЕ (в 5 раз больше прежних) и строятся лениво, чанк за чанком вокруг игрока
 * (не больше ~25 мс за тик), поэтому игра не зависает. Каждый чанк генерируется детерминированно, так что результат
 * не зависит от порядка. Пять миров холмистые, остальные: залы, тоннели, острова и арена.
 */
public final class LocationBuilder {
    private static final int F = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static final int GROUND = 62;
    private static final int FLOOR = GROUND + 1;
    /** Радиус (в чанках) вокруг игрока, который достраивается постоянно. */
    private static final int ENSURE_RADIUS = 7;
    /** Радиус (в чанках) вокруг точки появления, который строится сразу до телепортации. */
    private static final int SYNC_RADIUS = 4;
    /** Шанс (из 1000) того, что в чанке стоит большая постройка. */
    private static final int STRUCT_THRESHOLD = 60;

    private static final Block[] COLORS = {
            Blocks.MAGENTA_CONCRETE, Blocks.CYAN_CONCRETE, Blocks.BLACK_CONCRETE,
            Blocks.WHITE_CONCRETE, Blocks.RED_CONCRETE, Blocks.PURPLE_CONCRETE, Blocks.ORANGE_CONCRETE
    };

    private static final class WorldState {
        final Set<Long> built = new HashSet<>();
        final ArrayDeque<Long> queue = new ArrayDeque<>();
        final Set<Long> queued = new HashSet<>();
        int counter = 0;
    }

    private static final Map<RegistryKey<World>, WorldState> states = new HashMap<>();

    private LocationBuilder() {}

    // ------------------------------------------------------------------ управление

    public static int indexOf(World w) {
        String path = w.getRegistryKey().getValue().getPath();
        if (!path.startsWith("loc_")) return -1;
        try {
            return Integer.parseInt(path.substring(4)) - 1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Сразу строит область вокруг точки появления (чтобы игрок не упал в пустоту). */
    public static void prepare(ServerWorld w, int idx, int cx, int cz) {
        WorldState st = states.computeIfAbsent(w.getRegistryKey(), k -> new WorldState());
        for (int dx = -SYNC_RADIUS; dx <= SYNC_RADIUS; dx++)
            for (int dz = -SYNC_RADIUS; dz <= SYNC_RADIUS; dz++)
                buildChunk(w, st, idx, cx + dx, cz + dz);
    }

    public static void tick(MinecraftServer server) {
        long deadline = System.nanoTime() + 25_000_000L;
        for (ServerWorld w : server.getWorlds()) {
            if (!Dreams.isGlitchWorld(w)) continue;
            List<ServerPlayerEntity> players = w.getPlayers();
            if (players.isEmpty()) continue;
            int idx = indexOf(w);
            if (idx < 0) continue;
            WorldState st = states.computeIfAbsent(w.getRegistryKey(), k -> new WorldState());
            if (st.counter++ % 10 == 0) enqueueAround(st, players);
            while (!st.queue.isEmpty() && System.nanoTime() < deadline) {
                long key = st.queue.poll();
                st.queued.remove(key);
                buildChunk(w, st, idx, ChunkPos.getPackedX(key), ChunkPos.getPackedZ(key));
            }
        }
    }

    private static void enqueueAround(WorldState st, List<ServerPlayerEntity> players) {
        for (ServerPlayerEntity p : players) {
            int pcx = p.getBlockX() >> 4, pcz = p.getBlockZ() >> 4;
            List<int[]> list = new ArrayList<>();
            for (int dx = -ENSURE_RADIUS; dx <= ENSURE_RADIUS; dx++) {
                for (int dz = -ENSURE_RADIUS; dz <= ENSURE_RADIUS; dz++) {
                    int d2 = dx * dx + dz * dz;
                    if (d2 > ENSURE_RADIUS * ENSURE_RADIUS) continue;
                    long key = ChunkPos.toLong(pcx + dx, pcz + dz);
                    if (st.built.contains(key) || st.queued.contains(key)) continue;
                    list.add(new int[]{pcx + dx, pcz + dz, d2});
                }
            }
            list.sort(Comparator.comparingInt(a -> a[2]));
            for (int[] c : list) {
                long key = ChunkPos.toLong(c[0], c[1]);
                st.queued.add(key);
                st.queue.add(key);
            }
        }
    }

    public static void clear() {
        states.clear();
    }

    private static void buildChunk(ServerWorld w, WorldState st, int idx, int cx, int cz) {
        long key = ChunkPos.toLong(cx, cz);
        if (!st.built.add(key)) return;
        try {
            switch (idx) {
                case 0, 2, 4, 6, 8 -> outdoor(w, st, idx, cx, cz);
                case 1 -> mirrorHall(w, cx, cz);
                case 3 -> tunnel(w, cx, cz, 2600, Blocks.DEEPSLATE_BRICKS, true, new int[]{400, 900, 1400, 1900, 2400});
                case 5 -> platforms(w, cx, cz);
                case 7 -> library(w, cx, cz);
                case 9 -> tunnel(w, cx, cz, 3500, Blocks.STONE_BRICKS, false, new int[]{600, 1200, 1800, 2400, 3000});
                default -> core(w, cx, cz);
            }
            if (idx == 0 || idx == 1 || idx == 2 || idx == 4 || idx == 6 || idx == 8 || idx == 10) maybeStructure(w, st, idx, cx, cz);
            if (Gates.isGateChunk(idx, cx, cz)) {
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) buildChunk(w, st, idx, cx + dx, cz + dz);
                Gates.build(w, idx); // врата в самом конце, чтобы рельеф вокруг их не затёр
            }
        } catch (Exception e) {
            System.err.println("[glitchmod] chunk build failed: " + e);
        }
    }

    // ------------------------------------------------------------------ вспомогательное

    private static void set(ServerWorld w, int x, int y, int z, Block b) {
        w.setBlockState(new BlockPos(x, y, z), b.getDefaultState(), F);
    }

    private static void setState(ServerWorld w, int x, int y, int z, BlockState s) {
        w.setBlockState(new BlockPos(x, y, z), s, F);
    }

    private static void fill(ServerWorld w, int x1, int y1, int z1, int x2, int y2, int z2, Block b) {
        BlockState s = b.getDefaultState();
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    w.setBlockState(m.set(x, y, z), s, F);
    }

    /** fill, обрезанный границами чанка (cx, cz). */
    private static void cfill(ServerWorld w, int cx, int cz, int x1, int y1, int z1, int x2, int y2, int z2, Block b) {
        int minX = Math.max(Math.min(x1, x2), cx * 16), maxX = Math.min(Math.max(x1, x2), cx * 16 + 15);
        int minZ = Math.max(Math.min(z1, z2), cz * 16), maxZ = Math.min(Math.max(z1, z2), cz * 16 + 15);
        if (minX > maxX || minZ > maxZ) return;
        fill(w, minX, Math.min(y1, y2), minZ, maxX, Math.max(y1, y2), maxZ, b);
    }

    private static void cset(ServerWorld w, int cx, int cz, int x, int y, int z, Block b) {
        if ((x >> 4) == cx && (z >> 4) == cz) set(w, x, y, z, b);
    }

    private static void csetState(ServerWorld w, int cx, int cz, int x, int y, int z, BlockState s) {
        if ((x >> 4) == cx && (z >> 4) == cz) setState(w, x, y, z, s);
    }

    private static Block color(Random r) {
        if (r.nextInt(5) < 2) {
            Block[] own = {ModBlocks.CORRUPTED_STONE, ModBlocks.ERROR_BLOCK, ModBlocks.VOID_BLOCK,
                    ModBlocks.STATIC_NOISE, ModBlocks.SCANLINE_BLOCK, ModBlocks.RUNE_BLOCK, ModBlocks.DATA_BLOCK};
            return own[r.nextInt(own.length)];
        }
        return COLORS[r.nextInt(COLORS.length)];
    }

    private static int hash3(int a, int b, int c, int salt) {
        int h = a * 73856093 ^ b * 19349663 ^ c * 83492791 ^ salt * 2654435;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return h & 0x7fffffff;
    }

    private static Random chunkRandom(int idx, int cx, int cz, int salt) {
        return Random.create(((long) idx * 341873128712L) ^ ((long) cx * 132897987541L) ^ ((long) cz * 42317861L) ^ ((long) salt * 0x9E3779B97F4A7C15L));
    }

    // ------------------------------------------------------------------ рельеф (холмистые миры)

    private static boolean hilly(int idx) {
        return idx == 0 || idx == 2 || idx == 4 || idx == 6 || idx == 8;
    }

    private static int height(int idx, int x, int z) {
        if (!hilly(idx)) return 0;
        double d = Math.sqrt((double) x * x + (double) z * z);
        if (idx == 2) { // город стоит в ровной долине, вокруг горное кольцо
            if (d < 420) return 0;
            double nn = 0.6 + 0.4 * Math.sin(x * 0.02 + 1.0) * Math.cos(z * 0.017) + 0.25 * Math.sin((x + z) * 0.045);
            return (int) Math.round(Math.min(46.0, (d - 420) * 0.2) * Math.max(0.2, nn));
        }
        double ph = idx * 1.7;
        double n = 0.55 * Math.sin(x * 0.0125 + ph) * Math.cos(z * 0.011 + ph * 0.6)
                + 0.30 * Math.sin((x + z) * 0.027 + ph)
                + 0.20 * Math.sin(x * 0.05 + ph) * Math.sin(z * 0.044)
                + 0.12 * Math.sin(x * 0.16 + ph) * Math.sin(z * 0.14);
        double f = Math.min(1.0, Math.max(0.0, (d - 20.0) / 40.0));
        double amp = switch (idx) { case 0 -> 16; case 4 -> 20; case 6 -> 18; default -> 14; };
        int hgt = (int) Math.round(n * amp * f);
        if (idx == 6) hgt = Math.floorDiv(hgt, 5) * 5; // каньоны: ступенчатые террасы
        return hgt;
    }

    /** Y первого свободного блока над поверхностью (куда ставить ноги). */
    static int surfaceY(int idx, int x, int z) {
        return gy(idx, x, z) + 1;
    }

    /** Y верхнего блока поверхности в точке x,z. */
    private static int gy(int idx, int x, int z) {
        return GROUND + height(idx, x, z);
    }

    private static Block fillBlock(int idx) {
        return switch (idx) {
            case 0, 2 -> Blocks.STONE;
            case 4 -> Blocks.NETHERRACK;
            case 6 -> Blocks.DEEPSLATE;
            default -> Blocks.BLACKSTONE;
        };
    }

    private static Block topBlock(int idx, int x, int z) {
        int pct = hash3(idx, x, z, 3) % 100;
        return switch (idx) {
            case 0 -> pct < 3 ? ModBlocks.STATIC_NOISE : pct < 12 ? ModBlocks.CORRUPTED_STONE : pct < 16 ? ModBlocks.SCANLINE_BLOCK : Blocks.LIGHT_GRAY_CONCRETE;
            case 2 -> pct < 10 ? ModBlocks.CORRUPTED_GRASS : pct < 20 ? ModBlocks.CORRUPTED_DIRT : Blocks.COARSE_DIRT;
            case 4 -> pct < 8 ? ModBlocks.CORRUPTED_STONE : pct < 14 ? Blocks.CRIMSON_NYLIUM : Blocks.NETHERRACK;
            case 6 -> pct < 5 ? ModBlocks.SCANLINE_BLOCK : pct < 9 ? Blocks.CYAN_TERRACOTTA : pct < 13 ? Blocks.MAGENTA_TERRACOTTA : pct < 28 ? Blocks.GRAY_CONCRETE : Blocks.BLACK_CONCRETE;
            default -> pct < 6 ? ModBlocks.CORRUPTED_STONE : pct < 10 ? ModBlocks.CORRUPTED_GRASS : pct < 24 ? Blocks.POLISHED_BLACKSTONE : Blocks.BLACKSTONE;
        };
    }

    private static void terrainChunk(ServerWorld w, int idx, int cx, int cz) {
        BlockPos.Mutable m = new BlockPos.Mutable();
        BlockState air = Blocks.AIR.getDefaultState();
        BlockState fill = fillBlock(idx).getDefaultState();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = cx * 16 + lx, z = cz * 16 + lz;
                int h = height(idx, x, z);
                if (h == 0) continue;
                if (h > 0) {
                    for (int y = GROUND; y < GROUND + h; y++) w.setBlockState(m.set(x, y, z), fill, F);
                } else {
                    for (int y = GROUND + h + 1; y <= GROUND; y++) w.setBlockState(m.set(x, y, z), air, F);
                }
                w.setBlockState(m.set(x, GROUND + h, z), topBlock(idx, x, z).getDefaultState(), F);
            }
        }
    }

    // ------------------------------------------------------------------ холмистые миры

    private static void outdoor(ServerWorld w, WorldState st, int idx, int cx, int cz) {
        terrainChunk(w, idx, cx, cz);
        Random r = chunkRandom(idx, cx, cz, 1);
        long cd = (long) (cx * 16 + 8) * (cx * 16 + 8) + (long) (cz * 16 + 8) * (cz * 16 + 8);
        if (idx == 2 && cd < (long) (City.RADIUS + 16) * (City.RADIUS + 16)) {
            City.generateChunk(w, cx, cz); // Hollow City: улицы, площадь, кварталы
        } else {
            decor(w, idx, cx, cz, r);
        }
        if (r.nextInt(100) < 4) floatingDebris(w, idx, cx, cz, r);
    }

    private static void decor(ServerWorld w, int idx, int cx, int cz, Random r) {
        int n = 2 + r.nextInt(4);
        for (int i = 0; i < n; i++) {
            int x = cx * 16 + 1 + r.nextInt(13), z = cz * 16 + 1 + r.nextInt(13);
            if (Math.abs(x) < 8 && Math.abs(z) < 8) continue;
            int g = gy(idx, x, z);
            if (r.nextInt(100) < 18) {
                extraDecor(w, idx, x, g, z, r);
                continue;
            }
            switch (idx) {
                case 0 -> {
                    if (r.nextBoolean()) fill(w, x, g + 1, z, x, g + 3 + r.nextInt(9), z, color(r));
                    else {
                        Block b = color(r);
                        for (int dx = 0; dx <= 2; dx++)
                            for (int dz = 0; dz <= 2; dz++)
                                set(w, x + dx, gy(idx, x + dx, z + dz), z + dz, b);
                    }
                }
                case 2 -> {
                    if (r.nextInt(4) == 0) {
                        fill(w, x, g + 1, z, x, g + 3, z, Blocks.OAK_FENCE);
                        set(w, x, g + 4, z, Blocks.SOUL_LANTERN);
                    }
                }
                case 4 -> {
                    if (r.nextInt(3) == 0) fill(w, x, g + 1, z, x + r.nextInt(2), g + 1 + r.nextInt(2), z + r.nextInt(2), Blocks.REDSTONE_BLOCK);
                    else if (r.nextInt(18) == 0) bigCross(w, x, g + 1, z, 7 + r.nextInt(4), 2, 2, r.nextBoolean());
                }
                case 6 -> {
                    if (r.nextBoolean()) fill(w, x, g + 1, z, x + 1, g + 3, z + 1, color(r));
                    else fill(w, x, g + 1, z, x, g + 3 + r.nextInt(12), z, color(r));
                }
                default -> { // Black Garden: мёртвые деревья с плачущим обсидианом
                    int base = g + 1, h = 5 + r.nextInt(6);
                    fill(w, x, base, z, x, base + h - 1, z, Blocks.DARK_OAK_LOG);
                    set(w, x + 1, base + h - 3, z, Blocks.DARK_OAK_LOG);
                    set(w, x - 1, base + h - 2, z, Blocks.DARK_OAK_LOG);
                    set(w, x, base + h - 4, z + 1, Blocks.DARK_OAK_LOG);
                    set(w, x, base + h, z, Blocks.CRYING_OBSIDIAN);
                    if (r.nextInt(4) == 0) set(w, x + 1, base + h - 3, z + 1, ModBlocks.VOID_BLOCK);
                }
            }
        }
    }

    /** Кристаллы, круги из колонн, обломки стен и упавшие колонны: мир не должен выглядеть пустым. */
    private static void extraDecor(ServerWorld w, int idx, int x, int g, int z, Random r) {
        int pick = r.nextInt(4);
        if (pick == 0) {
            Block b = r.nextBoolean() ? ModBlocks.VOID_BLOCK : ModBlocks.RUNE_BLOCK;
            int hgt = 5 + r.nextInt(7);
            for (int dy = 1; dy <= hgt; dy++) {
                int rad = (hgt - dy) / 4;
                fill(w, x - rad, g + dy, z - rad, x + rad, g + dy, z + rad, b);
            }
        } else if (pick == 1) {
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3;
                int px = x + (int) Math.round(Math.cos(a) * 4), pz = z + (int) Math.round(Math.sin(a) * 4);
                int gg = gy(idx, px, pz);
                fill(w, px, gg + 1, pz, px, gg + 3 + r.nextInt(3), pz, ModBlocks.GLITCH_PILLAR);
            }
            set(w, x, g, z, ModBlocks.RUNE_BLOCK);
        } else if (pick == 2) {
            boolean ax = r.nextBoolean();
            int len = 5 + r.nextInt(5);
            for (int i = 0; i < len; i++) {
                int px = x + (ax ? i : 0), pz = z + (ax ? 0 : i);
                int gg = gy(idx, px, pz);
                fill(w, px, gg + 1, pz, px, gg + 1 + r.nextInt(4), pz, ModBlocks.CORRUPTED_BRICKS);
            }
        } else {
            boolean ax = r.nextBoolean();
            int len = 4 + r.nextInt(5);
            BlockState lying = ModBlocks.GLITCH_PILLAR.getDefaultState().with(PillarBlock.AXIS, ax ? Direction.Axis.X : Direction.Axis.Z);
            for (int i = 0; i < len; i++) {
                int px = x + (ax ? i : 0), pz = z + (ax ? 0 : i);
                setState(w, px, gy(idx, px, pz) + 1, pz, lying);
            }
        }
    }

    /** Парящие в небе обломки сломанного мира. */
    private static void floatingDebris(ServerWorld w, int idx, int cx, int cz, Random r) {
        int bx = cx * 16 + 4 + r.nextInt(8), bz = cz * 16 + 4 + r.nextInt(8);
        int by = gy(idx, bx, bz) + 28 + r.nextInt(50);
        Block[] pal = {ModBlocks.CORRUPTED_STONE, ModBlocks.VOID_BLOCK, ModBlocks.CORRUPTED_BRICKS, ModBlocks.CORRUPTED_DIRT, ModBlocks.RUNE_BLOCK};
        int n = 3 + r.nextInt(7);
        for (int i = 0; i < n; i++) {
            int dx = r.nextInt(11) - 5, dy = r.nextInt(7) - 3, dz = r.nextInt(11) - 5, s = 1 + r.nextInt(3);
            cfill(w, cx, cz, bx + dx, by + dy, bz + dz, bx + dx + s - 1, by + dy + s - 1, bz + dz + s - 1, pal[r.nextInt(pal.length)]);
        }
    }

    private static void bigCross(ServerWorld w, int x, int y0, int z, int height, int barY, int barHalf, boolean axisX) {
        fill(w, x, y0, z, x, y0 + height - 1, z, Blocks.NETHERRACK);
        for (int d = -barHalf; d <= barHalf; d++) {
            if (axisX) set(w, x + d, y0 + barY, z, Blocks.NETHERRACK);
            else set(w, x, y0 + barY, z + d, Blocks.NETHERRACK);
        }
        set(w, x, y0 + barY, z, Blocks.CRYING_OBSIDIAN);
    }

    // ------------------------------------------------------------------ постройки и деревня

    private static String[] structureNames(int idx) {
        return switch (idx) {
            case 0 -> new String[]{"castle", "obelisk", "arch", "well", "totem", "graveyard", "shell_house", "shell_house", "frame_house", "foundation_house", "skeleton_manor"};
            case 1 -> new String[]{"ring", "obelisk", "shrine", "totem"};
            case 2 -> new String[]{"ruin", "graveyard", "frame_house", "shell_house", "totem", "well", "castle", "tower"};
            case 4 -> new String[]{"tower", "pit", "obelisk", "castle", "gatehouse", "shrine", "skeleton_manor", "frame_house"};
            case 6 -> new String[]{"obelisk", "arch", "pit", "totem", "wall", "foundation_house", "shell_house"};
            case 8 -> new String[]{"ring", "tower", "ruin", "graveyard", "castle", "totem", "frame_house", "skeleton_manor", "shell_house"};
            case 10 -> new String[]{"obelisk", "ring", "shrine", "totem", "gatehouse", "castle", "skeleton_manor", "graveyard", "tower"};
            default -> new String[0];
        };
    }

    private static int roll(int idx, int cx, int cz) {
        return hash3(idx, cx, cz, 17) % 1000;
    }

    /** Имя постройки, стоящей в этом чанке (или null). Постройки редкие и не ближе ~2 чанков друг к другу. */
    private static String structureAt(int idx, int cx, int cz) {
        String[] list = structureNames(idx);
        if (list.length == 0) return null;
        int rr = roll(idx, cx, cz);
        if (rr >= STRUCT_THRESHOLD) return null;
        long d2 = (long) (cx * 16) * (cx * 16) + (long) (cz * 16) * (cz * 16);
        if (d2 < 48L * 48L) return null;
        if (idx == 10 && d2 > 250L * 250L) return null;
        if (idx == 2 && d2 < (long) (City.RADIUS + 60) * (City.RADIUS + 60)) return null;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) continue;
                int r2 = roll(idx, cx + dx, cz + dz);
                if (r2 < STRUCT_THRESHOLD && (r2 < rr || (r2 == rr && (dx < 0 || (dx == 0 && dz < 0))))) return null;
            }
        }
        return list[hash3(idx, cx, cz, 29) % list.length];
    }

    private static void maybeStructure(ServerWorld w, WorldState st, int idx, int cx, int cz) {
        String name = structureAt(idx, cx, cz);
        if (name == null) return;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                buildChunk(w, st, idx, cx + dx, cz + dz); // сначала рельеф вокруг, чтобы он не затёр постройку
        Random r = chunkRandom(idx, cx, cz, 77);
        int x = cx * 16 + 4 + r.nextInt(8), z = cz * 16 + 4 + r.nextInt(8);
        Structures.placeRaw(w, new BlockPos(x, gy(idx, x, z) + 1, z), name, r);
    }

    private static void villageHouses(ServerWorld w, WorldState st, int idx, int cx, int cz) {
        int x0 = cx * 16, z0 = cz * 16;
        for (int gx = Math.floorDiv(x0 - 6, 44); gx <= Math.floorDiv(x0 + 21, 44); gx++) {
            for (int gz = Math.floorDiv(z0 - 6, 44); gz <= Math.floorDiv(z0 + 21, 44); gz++) {
                int h = hash3(idx, gx, gz, 5);
                if (h % 100 >= 65) continue;
                int ax = gx * 44 + 8 + (h >> 8) % 28, az = gz * 44 + 8 + (h >> 16) % 28;
                if (Math.abs(ax) < 34 && Math.abs(az) < 34) continue;
                if ((ax >> 4) != cx || (az >> 4) != cz) continue;
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++)
                        buildChunk(w, st, idx, cx + dx, cz + dz);
                house(w, idx, ax, az);
            }
        }
    }

    private static void house(ServerWorld w, int idx, int hx, int hz) {
        int y0 = gy(idx, hx, hz) + 1;
        fill(w, hx - 5, y0, hz - 5, hx + 5, y0 + 7, hz + 5, Blocks.AIR);
        BlockPos.Mutable m = new BlockPos.Mutable();
        BlockState dirt = Blocks.DIRT.getDefaultState();
        for (int x = hx - 4; x <= hx + 4; x++)
            for (int z = hz - 4; z <= hz + 4; z++)
                for (int dy = 1; dy <= 12; dy++) {
                    m.set(x, y0 - dy, z);
                    BlockState s = w.getBlockState(m);
                    if (s.isAir() || !s.getFluidState().isEmpty()) w.setBlockState(m, dirt, F);
                    else break;
                }
        fill(w, hx - 4, y0 - 1, hz - 4, hx + 4, y0 - 1, hz + 4, Blocks.OAK_PLANKS);
        fill(w, hx - 4, y0, hz - 4, hx + 4, y0 + 4, hz + 4, Blocks.OAK_PLANKS);
        fill(w, hx - 3, y0, hz - 3, hx + 3, y0 + 3, hz + 3, Blocks.AIR);
        fill(w, hx - 4, y0 + 5, hz - 4, hx + 4, y0 + 5, hz + 4, Blocks.SPRUCE_PLANKS);
        if (Math.abs(hx) >= Math.abs(hz)) {
            int wx = hx + (hx > 0 ? -4 : 4);
            fill(w, wx, y0, hz, wx, y0 + 1, hz, Blocks.AIR);
        } else {
            int wz = hz + (hz > 0 ? -4 : 4);
            fill(w, hx, y0, wz, hx, y0 + 1, wz, Blocks.AIR);
        }
        set(w, hx + 1, y0 + 3, hz + 4, Blocks.GLASS);
        set(w, hx - 1, y0 + 3, hz - 4, Blocks.GLASS);
        set(w, hx, y0, hz, ModBlocks.GLITCH_LAMP);
    }

    // ------------------------------------------------------------------ плоские миры

    // 2. Mirror Hall: шахматный зал 1000x1000
    private static void mirrorHall(ServerWorld w, int cx, int cz) {
        final int B = 500;
        int x0 = Math.max(cx * 16, -B), x1 = Math.min(cx * 16 + 15, B);
        int z0 = Math.max(cz * 16, -B), z1 = Math.min(cz * 16 + 15, B);
        if (x0 <= x1 && z0 <= z1) {
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++)
                    set(w, x, GROUND, z, ((x + z) & 1) == 0 ? Blocks.WHITE_CONCRETE : Blocks.BLACK_CONCRETE);
            for (int x = Math.floorDiv(x0 + 9, 10) * 10; x <= x1; x += 10) {
                for (int z = Math.floorDiv(z0 + 9, 10) * 10; z <= z1; z += 10) {
                    if ((x == 0 && z == 0) || Math.abs(x) > B - 10 || Math.abs(z) > B - 10) continue;
                    fill(w, x, FLOOR, z, x, FLOOR + 8, z, hash3(1, x, z, 9) % 4 == 0 ? ModBlocks.GLITCH_PILLAR : Blocks.QUARTZ_PILLAR);
                }
            }
            Random r = chunkRandom(1, cx, cz, 3);
            if (r.nextInt(100) < 35) {
                int x = cx * 16 + 1 + r.nextInt(6), z = cz * 16 + 1 + r.nextInt(14);
                if (!(Math.abs(x) < 6 && Math.abs(z) < 6)) {
                    Block pane = r.nextInt(3) == 0 ? ModBlocks.VOID_GLASS : Blocks.GRAY_STAINED_GLASS;
                    if (r.nextBoolean()) fill(w, x, FLOOR, z, x + 8, FLOOR + 7, z, pane);
                    else fill(w, x, FLOOR, z, x, FLOOR + 7, Math.min(z + 8, cz * 16 + 15), pane);
                }
            }
            if (r.nextInt(100) < 4) floatingDebris(w, 1, cx, cz, r);
        }
        cfill(w, cx, cz, -B - 1, FLOOR, -B - 1, -B - 1, FLOOR + 30, B + 1, Blocks.BLACK_CONCRETE);
        cfill(w, cx, cz, B + 1, FLOOR, -B - 1, B + 1, FLOOR + 30, B + 1, Blocks.BLACK_CONCRETE);
        cfill(w, cx, cz, -B - 1, FLOOR, -B - 1, B + 1, FLOOR + 30, -B - 1, Blocks.BLACK_CONCRETE);
        cfill(w, cx, cz, -B - 1, FLOOR, B + 1, B + 1, FLOOR + 30, B + 1, Blocks.BLACK_CONCRETE);
    }

    private static void hall(ServerWorld w, int cx, int cz, int zc, Block wall, boolean torches) {
        cfill(w, cx, cz, -14, FLOOR, zc - 14, 14, FLOOR + 10, zc + 14, wall);
        cfill(w, cx, cz, -13, FLOOR, zc - 13, 13, FLOOR + 9, zc + 13, Blocks.AIR);
        for (int sx = -8; sx <= 8; sx += 16)
            for (int sz = -8; sz <= 8; sz += 16)
                cfill(w, cx, cz, sx, FLOOR, zc + sz, sx, FLOOR + 8, zc + sz, ModBlocks.GLITCH_PILLAR);
        cset(w, cx, cz, 0, FLOOR + 9, zc, ModBlocks.GLITCH_LAMP);
        if (torches && zc == 400 && (-11 >> 4) == cx && (zc >> 4) == cz) { // сундук с записью 4
            setState(w, -11, FLOOR, zc, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.EAST));
            Lore.fillChest(w, new BlockPos(-11, FLOOR, zc), 4, chunkRandom(3, cx, cz, 9));
        }
        if (torches) {
            BlockState torch = Blocks.REDSTONE_WALL_TORCH.getDefaultState();
            for (int z = zc - 12; z <= zc + 12; z += 4) {
                csetState(w, cx, cz, -13, FLOOR + 3, z, torch.with(HorizontalFacingBlock.FACING, Direction.EAST));
                csetState(w, cx, cz, 13, FLOOR + 3, z, torch.with(HorizontalFacingBlock.FACING, Direction.WEST));
            }
        }
    }

    // 4 и 10. Тоннели: Torchlit Corridor (2600 блоков, красные факелы) и Endless Corridor (3500 блоков)
    private static void tunnel(ServerWorld w, int cx, int cz, int len, Block wall, boolean torches, int[] halls) {
        if (cx < -1 || cx > 0) return;
        int zStart = cz * 16, zEnd = zStart + 15;
        if (zEnd < -6 || zStart > len) return;
        cfill(w, cx, cz, -5, FLOOR, -6, 5, FLOOR + 6, len, wall);
        cfill(w, cx, cz, -4, FLOOR, -4, 4, FLOOR + 5, len - 1, Blocks.AIR);
        for (int hz : halls) {
            if (hz + 14 < zStart || hz - 14 > zEnd) continue;
            hall(w, cx, cz, hz, wall, torches);
        }
        BlockState torch = Blocks.REDSTONE_WALL_TORCH.getDefaultState();
        for (int z = Math.max(zStart, 5); z <= Math.min(zEnd, len - 3); z++) {
            boolean inHall = false;
            for (int hz : halls) if (Math.abs(z - hz) <= 14) inHall = true;
            if (inHall) continue;
            if (torches) {
                if (Math.floorMod(z, 6) == 4) {
                    boolean left = (Math.floorDiv(z, 6) & 1) == 0;
                    if (left) csetState(w, cx, cz, -4, FLOOR + 2, z, torch.with(HorizontalFacingBlock.FACING, Direction.EAST));
                    else csetState(w, cx, cz, 4, FLOOR + 2, z, torch.with(HorizontalFacingBlock.FACING, Direction.WEST));
                }
                if (Math.floorMod(z, 24) == 0) {
                    cfill(w, cx, cz, -3, FLOOR, z, -3, FLOOR + 5, z, ModBlocks.GLITCH_PILLAR);
                    cfill(w, cx, cz, 3, FLOOR, z, 3, FLOOR + 5, z, ModBlocks.GLITCH_PILLAR);
                }
            } else {
                if (Math.floorMod(z, 14) == 6) cset(w, cx, cz, 0, FLOOR + 5, z, Blocks.GLOWSTONE);
                if (Math.floorMod(z, 17) == 3) {
                    cset(w, cx, cz, 4, FLOOR + 1, z, Blocks.CRACKED_STONE_BRICKS);
                    cset(w, cx, cz, -4, FLOOR + 2, z, hash3(9, 0, z, 4) % 3 == 0 ? ModBlocks.ERROR_BLOCK : Blocks.CRACKED_STONE_BRICKS);
                }
            }
        }
    }

    // 6. Floating Platforms: 140 парящих островов
    static int islandX(int i) {
        return i == 0 ? 0 : (int) Math.round(Math.sin(i * 1.3) * 9 + Math.sin(i * 0.31) * 14);
    }

    private static int islandR(int i) {
        return i == 0 ? 6 : (i % 5 == 4 ? 10 : 4 + (i % 3));
    }

    private static void platforms(ServerWorld w, int cx, int cz) {
        int zMin = cz * 16 - 14, zMax = cz * 16 + 30;
        for (int i = Math.max(0, Math.floorDiv(zMin, 10)); i <= Math.min(139, Math.floorDiv(zMax, 10)); i++) {
            int icx = islandX(i), icz = i * 10, rad = islandR(i);
            for (int dx = -rad; dx <= rad; dx++) {
                for (int dz = -rad; dz <= rad; dz++) {
                    if (dx * dx + dz * dz > rad * rad) continue;
                    int x = icx + dx, z = icz + dz;
                    if ((x >> 4) != cx || (z >> 4) != cz) continue;
                    set(w, x, GROUND, z, hash3(5, x, z, 2) % 7 == 0 ? ModBlocks.VOID_BLOCK : Blocks.OBSIDIAN);
                }
            }
            if ((icx >> 4) == cx && (icz >> 4) == cz) {
                set(w, icx, GROUND, icz, Blocks.CRYING_OBSIDIAN);
                Random pr = Random.create(500L + i);
                if (i % 10 == 4) Structures.placeRaw(w, new BlockPos(icx, FLOOR, icz), "ring", pr);
                else if (i % 10 == 9) Structures.placeRaw(w, new BlockPos(icx, FLOOR, icz), "shrine", pr);
                else if (i % 4 == 3) {
                    fill(w, icx, FLOOR, icz, icx, FLOOR + 4, icz, ModBlocks.GLITCH_PILLAR);
                    set(w, icx, FLOOR + 5, icz, ModBlocks.GLITCH_LAMP);
                }
            }
        }
    }

    // 8. Endless Library: гигантский зал 600x600 со сводом 30 блоков, шкафы до потолка, массивные столы, колонны и люстры
    private static void library(ServerWorld w, int cx, int cz) {
        final int H = 300, C = FLOOR + 30;
        int x0 = Math.max(cx * 16, -H), x1 = Math.min(cx * 16 + 15, H);
        int z0 = Math.max(cz * 16, -H), z1 = Math.min(cz * 16 + 15, H);
        if (x0 > x1 || z0 > z1) return;
        Block planks = Blocks.DARK_OAK_PLANKS;
        cfill(w, cx, cz, -H, FLOOR, -H, H, C, -H, planks);
        cfill(w, cx, cz, -H, FLOOR, H, H, C, H, planks);
        cfill(w, cx, cz, -H, FLOOR, -H, -H, C, H, planks);
        cfill(w, cx, cz, H, FLOOR, -H, H, C, H, planks);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int ax = Math.abs(x), az = Math.abs(z);
                set(w, x, GROUND, z, hash3(7, x, z, 1) % 11 == 0 ? Blocks.SPRUCE_PLANKS : planks);
                set(w, x, C, z, planks);
                if (ax < 10 || az < 10) { // главные проходы шириной 20 с ковровой дорожкой
                    if (ax < 3 || az < 3) set(w, x, FLOOR, z, Blocks.PURPLE_CARPET);
                    continue;
                }
                int ux = ax - 10, uz = az - 10;
                int quad = (x < 0 ? 1 : 0) * 2 + (z < 0 ? 1 : 0);
                int type = hash3(7, (ux / 24) * 4 + quad, uz / 24, 11) % 100;
                libraryColumn(w, x, z, ux % 24, uz % 24, type, C);
            }
        }
        Random r = chunkRandom(7, cx, cz, 5);
        BlockState chest = Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.SOUTH);
        for (int k = Math.floorDiv(x0 - 24, 48); k <= Math.floorDiv(x1 - 24, 48); k++) {
            int x = 24 + 48 * k;
            if (x < x0 || x > x1 || Math.abs(x) > 280) continue;
            int z = Math.floorMod(k, 2) == 0 ? 6 : -6;
            if (z < z0 || z > z1) continue;
            setState(w, x, FLOOR, z, chest);
            Lore.fillChest(w, new BlockPos(x, FLOOR, z), 0, r);
        }
        if (0 >= x0 && 0 <= x1 && 9 >= z0 && 9 <= z1) { // тетрадь Глича и запись 1 в центре зала
            setState(w, 0, FLOOR, 9, chest);
            Lore.fillChest(w, new BlockPos(0, FLOOR, 9), 1, r);
            for (int sx = -2; sx <= 2; sx += 4) {
                fill(w, sx, FLOOR, 9, sx, FLOOR + 3, 9, ModBlocks.GLITCH_PILLAR);
                set(w, sx, FLOOR + 4, 9, ModBlocks.GLITCH_LAMP);
            }
        }
    }

    /** Стеллажи в два слоя: колонна через каждые 4 блока, между ними шкафы, бочки и ниши, наверху карниз и фонари. */
    private static void libraryStacks(ServerWorld w, int x, int z, int lx, int lz) {
        boolean row1 = lz == 4 || lz == 5, row2 = lz == 18 || lz == 19;
        if (lx >= 4 && lx <= 22 && !(lx >= 10 && lx <= 13)) {
            if (row1 || row2) {
                boolean front = lz == 5 || lz == 18;      // слой, обращённый к проходу
                boolean pillar = lx % 4 == 0;
                int bay = lx / 4, rowId = row1 ? 1 : 2;
                for (int dy = 0; dy < 15; dy++) {
                    int y = FLOOR + dy;
                    if (pillar) { set(w, x, y, z, Blocks.DARK_OAK_LOG); continue; }
                    if (dy % 5 == 4) { set(w, x, y, z, Blocks.DARK_OAK_PLANKS); continue; } // полки-перекладины
                    int kind = hash3(7, bay * 4 + rowId, dy / 5, 23) % 100;
                    if (kind < 62) set(w, x, y, z, hash3(7, x, z, dy) % 70 == 0 ? ModBlocks.ERROR_BLOCK : Blocks.BOOKSHELF);
                    else if (kind < 78) { // ниша: книги только сзади, спереди пусто (с фонарём)
                        if (!front) set(w, x, y, z, Blocks.BOOKSHELF);
                        else if (dy % 5 == 1) set(w, x, y, z, Blocks.AIR);
                    } else if (kind < 90) { // шкаф-бочка внизу яруса
                        set(w, x, y, z, dy % 5 < 2 && front ? Blocks.BARREL : Blocks.BOOKSHELF);
                    } else set(w, x, y, z, Blocks.AIR);
                }
                setState(w, x, FLOOR + 15, z, Blocks.DARK_OAK_SLAB.getDefaultState().with(net.minecraft.block.SlabBlock.TYPE, net.minecraft.block.enums.SlabType.TOP));
                if (front && !pillar && lx % 8 == 2) // подвесной фонарь под карнизом
                    setState(w, x, FLOOR + 14, z, Blocks.LANTERN.getDefaultState().with(net.minecraft.block.LanternBlock.HANGING, true));
            }
        }
        // лестницы вдоль колонн со стороны прохода (каждая вторая колонна)
        if (lx >= 4 && lx <= 22 && lx % 8 == 4 && !(lx >= 10 && lx <= 13)) {
            if (lz == 6) for (int dy = 0; dy < 14; dy++) setState(w, x, FLOOR + dy, z, Blocks.LADDER.getDefaultState().with(HorizontalFacingBlock.FACING, Direction.SOUTH));
            if (lz == 17) for (int dy = 0; dy < 14; dy++) setState(w, x, FLOOR + dy, z, Blocks.LADDER.getDefaultState().with(HorizontalFacingBlock.FACING, Direction.NORTH));
        }
    }

    private static void libraryColumn(ServerWorld w, int x, int z, int lx, int lz, int type, int C) {
        if (lx < 3 && lz < 3) { // массивные колонны 3x3 на всю высоту, с поясом ламп
            for (int y = FLOOR; y < C; y++) set(w, x, y, z, y == FLOOR + 22 ? ModBlocks.GLITCH_LAMP : Blocks.DARK_OAK_LOG);
            return;
        }
        if (lx >= 11 && lx <= 12 && lz >= 11 && lz <= 12) { // люстра на цепи
            for (int y = C - 6; y < C; y++) set(w, x, y, z, Blocks.CHAIN);
            set(w, x, C - 7, z, ModBlocks.GLITCH_LAMP);
        }
        if (type < 40) { // стеллажи до потолка: двойные ряды, колонны, ниши, лестницы, карниз и лампы
            libraryStacks(w, x, z, lx, lz);
        } else if (type < 70) { // читальный зал: ковёр, массивный стол, стулья
            if (lx >= 3 && lx <= 20 && lz >= 3 && lz <= 20) set(w, x, FLOOR, z, Blocks.BLACK_CARPET);
            if (lx >= 6 && lx <= 17 && lz >= 10 && lz <= 13) set(w, x, FLOOR + 1, z, Blocks.DARK_OAK_PLANKS);
            if ((lx == 6 || lx == 17 || lx == 11 || lx == 12) && (lz == 10 || lz == 13)) set(w, x, FLOOR, z, Blocks.DARK_OAK_FENCE);
            if (lz == 9 && lx >= 7 && lx <= 16 && lx % 2 == 1)
                setState(w, x, FLOOR, z, Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.NORTH));
            if (lz == 14 && lx >= 7 && lx <= 16 && lx % 2 == 1)
                setState(w, x, FLOOR, z, Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH));
            if (lz == 11 && (lx == 8 || lx == 15)) set(w, x, FLOOR + 2, z, Blocks.LANTERN);
        } else if (type < 85) { // галерея: низкие стеллажи по кругу и обелиск
            boolean ring = lx >= 6 && lx <= 17 && lz >= 6 && lz <= 17 && (lx == 6 || lx == 17 || lz == 6 || lz == 17);
            if (ring && !(lx == 11 || lx == 12 || lz == 11 || lz == 12)) for (int dy = 0; dy < 4; dy++) set(w, x, FLOOR + dy, z, Blocks.BOOKSHELF);
            if (lx >= 11 && lx <= 12 && lz >= 11 && lz <= 12) {
                for (int dy = 0; dy < 9; dy++) set(w, x, FLOOR + dy, z, ModBlocks.GLITCH_PILLAR);
                set(w, x, FLOOR + 9, z, ModBlocks.GLITCH_LAMP);
            }
        } else if (type < 95) { // алтарь из рун
            if (lx >= 7 && lx <= 16 && lz >= 7 && lz <= 16) {
                set(w, x, GROUND, z, (lx + lz) % 3 == 0 ? ModBlocks.RUNE_BLOCK : ModBlocks.SCANLINE_BLOCK);
                if (lx >= 11 && lx <= 12 && lz >= 11 && lz <= 12) {
                    for (int dy = 0; dy < 10; dy++) set(w, x, FLOOR + dy, z, ModBlocks.GLITCH_PILLAR);
                    set(w, x, FLOOR + 10, z, ModBlocks.GLITCH_LAMP);
                } else if (hash3(7, x, z, 3) % 20 == 0) set(w, x, FLOOR, z, ModBlocks.ERROR_BLOCK);
            }
        }
    }

    // 11. The Core: арена радиуса 300, руны, колонны, гигантский крест, парящий "глаз" и постройки
    private static void core(ServerWorld w, int cx, int cz) {
        final int R = 300;
        int x0 = cx * 16, z0 = cz * 16;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                int d2 = x * x + z * z;
                if (d2 > R * R) continue;
                double d = Math.sqrt(d2);
                Block b;
                if (d2 >= (R - 5) * (R - 5)) b = Blocks.CRYING_OBSIDIAN;
                else {
                    int ring = (int) (d / 24);
                    double fr = d - ring * 24;
                    if (d > 30 && ring % 2 == 0 && fr < 1.8) b = ModBlocks.RUNE_BLOCK;
                    else if (d > 30 && ring % 4 == 1 && fr > 10 && fr < 12) b = ModBlocks.DATA_BLOCK;
                    else b = hash3(10, x, z, 2) % 90 == 0 ? ModBlocks.SCANLINE_BLOCK : Blocks.OBSIDIAN;
                }
                set(w, x, GROUND, z, b);
            }
        }
        for (int i = 0; i < 30; i++) { // внешнее кольцо колонн
            double ang = i * Math.PI * 2 / 30;
            int px = (int) Math.round(Math.cos(ang) * 230), pz = (int) Math.round(Math.sin(ang) * 230);
            if ((px >> 4) != cx || (pz >> 4) != cz) continue;
            fill(w, px, FLOOR, pz, px, FLOOR + 15, pz, i % 3 == 0 ? ModBlocks.GLITCH_PILLAR : Blocks.OBSIDIAN);
            set(w, px, FLOOR + 16, pz, i % 2 == 0 ? Blocks.CRYING_OBSIDIAN : ModBlocks.GLITCH_LAMP);
        }
        for (int i = 0; i < 12; i++) { // внутреннее кольцо гигантских колонн
            double ang = i * Math.PI * 2 / 12;
            int px = (int) Math.round(Math.cos(ang) * 150), pz = (int) Math.round(Math.sin(ang) * 150);
            if ((px >> 4) != cx || (pz >> 4) != cz) continue;
            fill(w, px - 1, FLOOR, pz - 1, px + 1, FLOOR + 26, pz + 1, ModBlocks.CORRUPTED_BRICKS);
            fill(w, px, FLOOR + 27, pz, px, FLOOR + 29, pz, ModBlocks.GLITCH_PILLAR);
            set(w, px, FLOOR + 30, pz, ModBlocks.GLITCH_LAMP);
        }
        cfill(w, cx, cz, 0, FLOOR, 120, 0, FLOOR + 39, 120, Blocks.NETHERRACK);
        cfill(w, cx, cz, -10, FLOOR + 12, 120, 10, FLOOR + 12, 120, Blocks.NETHERRACK);
        cset(w, cx, cz, 0, FLOOR + 12, 120, Blocks.CRYING_OBSIDIAN);
        cfill(w, cx, cz, -1, FLOOR + 39, 120, 1, FLOOR + 39, 120, Blocks.REDSTONE_BLOCK);
        if (cx == 0 && cz == 7) { // сундук у подножия креста: запись 3
            BlockPos cp = new BlockPos(0, FLOOR, 114);
            setState(w, 0, FLOOR, 114, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.NORTH));
            Lore.fillChest(w, cp, 3, chunkRandom(10, cx, cz, 5));
        }
        if (cx >= -1 && cx <= 0 && cz >= -1 && cz <= 0) { // огромный парящий "глаз", смотрит на точку появления
            int yc = FLOOR + 90;
            for (int x = Math.max(x0, -17); x <= Math.min(x0 + 15, 17); x++)
                for (int z = Math.max(z0, -17); z <= Math.min(z0 + 15, 17); z++)
                    for (int y = yc - 17; y <= yc + 17; y++) {
                        double dd = Math.sqrt((double) x * x + (double) (y - yc) * (y - yc) + (double) z * z);
                        if (dd > 16.5 || dd < 14.5) continue;
                        boolean front = z < -9;
                        double ir2 = (double) x * x + (double) (y - yc) * (y - yc);
                        Block b = ModBlocks.VOID_BLOCK;
                        if (front && ir2 < 9) b = ModBlocks.VOID_BLOCK;
                        else if (front && ir2 < 49) b = ModBlocks.GLITCH_LAMP;
                        else if (hash3(10, x, z, y) % 9 == 0) b = ModBlocks.CORRUPTED_STONE;
                        set(w, x, y, z, b);
                    }
        }
    }

    // ------------------------------------------------------------------ население

    private static BlockPos spotNear(ServerWorld lw, int idx, ServerPlayerEntity p, int minR, int maxR) {
        if (!hilly(idx)) return GlitchDirector.findSpotAround(lw, p.getBlockPos(), minR, maxR);
        Random r = lw.random;
        for (int i = 0; i < 20; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            int d = minR + r.nextInt(Math.max(1, maxR - minR));
            int x = p.getBlockX() + (int) (Math.cos(ang) * d), z = p.getBlockZ() + (int) (Math.sin(ang) * d);
            BlockPos pos = new BlockPos(x, gy(idx, x, z) + 1, z);
            if (lw.getBlockState(pos).isAir() && lw.getBlockState(pos.up()).isAir() && lw.getBlockState(pos.down()).isSolidBlock(lw, pos.down())) return pos;
        }
        return null;
    }

    private static void spawnMinion(ServerWorld lw, BlockPos s) {
        GlitchMinionEntity m = GlitchMod.MINION.create(lw);
        if (m == null) return;
        m.refreshPositionAndAngles(s.getX() + 0.5, s.getY(), s.getZ() + 0.5, lw.random.nextFloat() * 360f, 0f);
        lw.spawnEntity(m);
    }

    /** Приспешники поддерживаются вокруг игрока по мере его движения (мир огромный). */
    public static void maintainMinions(ServerWorld lw, int idx, ServerPlayerEntity p) {
        if (idx < 0) return;
        Locations.Loc loc = Locations.get(idx);
        if (loc.minions() == 0) return;
        int target = Math.min(loc.minions(), 10);
        Box box = p.getBoundingBox().expand(90);
        if (lw.getEntitiesByClass(GlitchMinionEntity.class, box, e -> true).size() >= target) return;
        BlockPos s = spotNear(lw, idx, p, 30, 70);
        if (s != null) spawnMinion(lw, s);
    }

    private static int creatureTarget(int idx) {
        return switch (idx) {
            case 0 -> 2; case 1 -> 1; case 2 -> 3; case 4 -> 3; case 6 -> 3; case 7 -> 2; case 8 -> 4; case 10 -> 4;
            default -> 0;
        };
    }

    /** Walker и Crawler бродят и в некоторых измерениях (не в тоннелях и на островах). */
    public static void maintainCreatures(ServerWorld lw, int idx, ServerPlayerEntity p) {
        if (idx < 0) return;
        int target = creatureTarget(idx);
        if (target == 0 || lw.random.nextInt(4) != 0) return;
        Box box = p.getBoundingBox().expand(100);
        int n = lw.getEntitiesByClass(GlitchWalkerEntity.class, box, e -> true).size()
                + lw.getEntitiesByClass(GlitchCrawlerEntity.class, box, e -> true).size();
        if (n >= target) return;
        BlockPos s = spotNear(lw, idx, p, 35, 75);
        if (s == null) return;
        MobEntity e = lw.random.nextInt(100) < 45 ? GlitchMod.WALKER.create(lw) : GlitchMod.CRAWLER.create(lw);
        if (e == null) return;
        e.refreshPositionAndAngles(s.getX() + 0.5, s.getY(), s.getZ() + 0.5, lw.random.nextFloat() * 360f, 0f);
        lw.spawnEntity(e);
    }

    public static void populate(ServerWorld lw, int idx, ServerPlayerEntity p, long visitTicks) {
        Locations.Loc loc = Locations.get(idx);
        int first = Math.min(loc.minions(), 8);
        for (int i = 0; i < first; i++) {
            BlockPos s = spotNear(lw, idx, p, 20, 60);
            if (s != null) spawnMinion(lw, s);
        }
        if (loc.glitch() != null) {
            long delay = loc.glitch() == GlitchEntity.Mode.WATCH ? 40 : 100 + lw.random.nextInt(100);
            Dreams.scheduleGlitch(p, lw, loc.glitch(), delay, (int) visitTicks + 200);
        }
    }
}
