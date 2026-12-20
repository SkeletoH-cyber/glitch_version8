package com.ruslan.glitch.world;

import com.ruslan.glitch.block.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.StairsBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Hollow City: настоящий город в ровной долине. Улицы с разметкой и фонарями, площадь у точки появления,
 * кварталы разных типов: особняки с интерьером, высотки, ряды домов (часть недостроена), склады, парки, руины.
 * Всё генерируется по столбцам, детерминированно (от координат), поэтому чанки не зависят от порядка постройки.
 */
public final class City {
    private static final int F = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static final int GROUND = 62;
    private static final int FLOOR = GROUND + 1;
    private static final int CELL = 56;
    private static final int ROAD = 10;
    public static final int RADIUS = 420;

    private City() {}

    private static void set(ServerWorld w, int x, int y, int z, Block b) {
        w.setBlockState(new BlockPos(x, y, z), b.getDefaultState(), F);
    }

    private static void setState(ServerWorld w, int x, int y, int z, BlockState s) {
        w.setBlockState(new BlockPos(x, y, z), s, F);
    }

    private static int h3(int a, int b, int c, int salt) {
        int h = a * 73856093 ^ b * 19349663 ^ c * 83492791 ^ salt * 2654435;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return h & 0x7fffffff;
    }

    public static void generateChunk(ServerWorld w, int cx, int cz) {
        for (int x = cx * 16; x < cx * 16 + 16; x++) {
            for (int z = cz * 16; z < cz * 16 + 16; z++) {
                if ((long) x * x + (long) z * z > (long) RADIUS * RADIUS) continue;
                column(w, x, z);
            }
        }
    }

    private static void column(ServerWorld w, int x, int z) {
        if (Math.abs(x) < 44 && Math.abs(z) < 44) {
            plaza(w, x, z);
            return;
        }
        int fx = Math.floorMod(x, CELL), fz = Math.floorMod(z, CELL);
        boolean roadX = fx < ROAD, roadZ = fz < ROAD;
        if (roadX || roadZ) road(w, x, z, fx, fz, roadX, roadZ);
        else lot(w, x, z, Math.floorDiv(x, CELL), Math.floorDiv(z, CELL), fx - ROAD, fz - ROAD);
    }

    private static void post(ServerWorld w, int x, int z, int height) {
        for (int dy = 1; dy <= height; dy++) set(w, x, GROUND + dy, z, Blocks.OAK_FENCE);
        set(w, x, GROUND + height + 1, z, Blocks.SOUL_LANTERN);
    }

    private static void road(ServerWorld w, int x, int z, int fx, int fz, boolean roadX, boolean roadZ) {
        Block b = Blocks.GRAY_CONCRETE;
        boolean sidewalk = (roadX && (fx == 0 || fx == 9)) || (roadZ && (fz == 0 || fz == 9));
        if (sidewalk) b = Blocks.STONE_BRICKS;
        else if (roadX && !roadZ && fx == 5 && Math.floorMod(z, 6) < 3) b = Blocks.WHITE_CONCRETE;
        else if (roadZ && !roadX && fz == 5 && Math.floorMod(x, 6) < 3) b = Blocks.WHITE_CONCRETE;
        else if (h3(x, z, 0, 3) % 100 < 3) b = Blocks.BLACK_CONCRETE;
        set(w, x, GROUND, z, b);
        if (!(roadX && roadZ)) {
            if (roadX && (fx == 0 || fx == 9) && Math.floorMod(z, 14) == 7) post(w, x, z, 4);
            if (roadZ && (fz == 0 || fz == 9) && Math.floorMod(x, 14) == 7) post(w, x, z, 4);
        }
    }

    private static void plaza(ServerWorld w, int x, int z) {
        set(w, x, GROUND, z, ((x + z) & 1) == 0 ? Blocks.BLACK_CONCRETE : Blocks.GRAY_CONCRETE);
        for (int sx = -20; sx <= 20; sx += 40) {
            for (int sz = -20; sz <= 20; sz += 40) {
                if (Math.abs(x - sx) <= 1 && Math.abs(z - sz) <= 1) {
                    for (int dy = 1; dy <= 12; dy++) set(w, x, GROUND + dy, z, ModBlocks.GLITCH_PILLAR);
                    set(w, x, GROUND + 13, z, ModBlocks.GLITCH_LAMP);
                }
            }
        }
        for (int px = -14; px <= 14; px += 14) {
            for (int pz = -14; pz <= 14; pz += 14) {
                if ((px != 0 || pz != 0) && x == px && z == pz) post(w, x, z, 4);
            }
        }
    }

    private static Block wallFor(int h) {
        return switch (h % 5) {
            case 0 -> ModBlocks.CORRUPTED_BRICKS;
            case 1 -> Blocks.DEEPSLATE_BRICKS;
            case 2 -> Blocks.STONE_BRICKS;
            case 3 -> Blocks.POLISHED_BLACKSTONE_BRICKS;
            default -> ModBlocks.CORRUPTED_BRICKS;
        };
    }

    private static void lot(ServerWorld w, int x, int z, int gx, int gz, int lx, int lz) {
        int h = h3(gx, gz, 0, 41);
        int type = h % 100;
        int ox = gx * CELL + ROAD, oz = gz * CELL + ROAD;
        set(w, x, GROUND, z, h3(x, z, 1, 7) % 100 < 12 ? ModBlocks.CORRUPTED_GRASS : Blocks.COARSE_DIRT);
        if (type < 30) { // особняк с интерьером
            building(w, x, z, ox + 3 + (h >> 4) % 3, oz + 3 + (h >> 8) % 3, 28 + (h >> 12) % 9, 22 + (h >> 16) % 7,
                    2 + (h >> 20) % 2, 5, wallFor(h), h % 5 == 0 ? 60 : 100, h, 0);
        } else if (type < 50) { // высотка (иногда недостроенная)
            int s = 12 + (h >> 12) % 4;
            building(w, x, z, ox + 14, oz + 14, s, s, 6 + (h >> 16) % 6, 5, wallFor(h), h % 3 == 0 ? 45 + (h >> 20) % 35 : 100, h, 2);
        } else if (type < 70) { // ряд домов: одни готовы, другие нет
            for (int i = 0; i < 3; i++) {
                int hi = h3(gx, gz, i, 59);
                int comp = hi % 3 == 0 ? 100 : hi % 3 == 1 ? 55 : 30;
                building(w, x, z, ox + 3 + i * 14, oz + 6, 11, 12 + hi % 5, 1 + (hi >> 6) % 2, 4, wallFor(hi), comp, hi, 0);
            }
        } else if (type < 78) { // склад
            building(w, x, z, ox + 4, oz + 8, 34, 22, 1, 9, wallFor(h), 100, h, 1);
        } else if (type < 88) { // парк с фонтаном и мёртвыми деревьями
            park(w, x, z, lx, lz, h);
        } else if (type < 96) { // огромный недостроенный каркас
            building(w, x, z, ox + 3, oz + 3, 30 + (h >> 4) % 8, 24 + (h >> 8) % 6, 3, 5, wallFor(h), 25 + (h >> 10) % 25, h, 0);
        } else { // руины с обелиском
            rubble(w, x, z, lx, lz, h);
        }
    }

    private static void park(ServerWorld w, int x, int z, int lx, int lz, int h) {
        set(w, x, GROUND, z, h3(x, z, 2, 9) % 100 < 35 ? ModBlocks.CORRUPTED_GRASS : ModBlocks.CORRUPTED_DIRT);
        if (lx == 23 || lz == 23) set(w, x, GROUND, z, Blocks.STONE_BRICKS);
        int dx = lx - 23, dz = lz - 23;
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d <= 5.5) {
            if (d >= 4) {
                set(w, x, GROUND, z, ModBlocks.CORRUPTED_BRICKS);
                set(w, x, FLOOR, z, ModBlocks.CORRUPTED_BRICKS);
            } else {
                set(w, x, GROUND, z, ModBlocks.VOID_GLASS);
                if (dx == 0 && dz == 0) for (int dy = 1; dy <= 6; dy++) set(w, x, GROUND + dy, z, dy == 6 ? ModBlocks.GLITCH_LAMP : ModBlocks.GLITCH_PILLAR);
            }
        } else if (lx % 9 == 4 && lz % 9 == 4 && h3(lx, lz, h, 5) % 100 < 60) {
            int th = 5 + h3(lx, lz, h, 6) % 4;
            for (int dy = 1; dy <= th; dy++) set(w, x, GROUND + dy, z, Blocks.DARK_OAK_LOG);
            set(w, x, GROUND + th + 1, z, Blocks.CRYING_OBSIDIAN);
        }
    }

    private static void rubble(ServerWorld w, int x, int z, int lx, int lz, int h) {
        if (Math.abs(lx - 23) <= 1 && Math.abs(lz - 23) <= 1) {
            for (int dy = 1; dy <= 14; dy++) set(w, x, GROUND + dy, z, ModBlocks.GLITCH_PILLAR);
            set(w, x, GROUND + 15, z, ModBlocks.GLITCH_LAMP);
            return;
        }
        int r = h3(x, z, 3, 11) % 100;
        if (r < 9) {
            set(w, x, FLOOR, z, ModBlocks.CORRUPTED_BRICKS);
            if (r < 3) set(w, x, FLOOR + 1, z, ModBlocks.CORRUPTED_BRICKS_SLAB);
        } else if (r < 11) set(w, x, FLOOR, z, ModBlocks.ERROR_BLOCK);
        else if (r < 13) set(w, x, FLOOR, z, ModBlocks.CORRUPTED_STONE_STAIRS);
    }

    /** Здание. style: 0 жилое с комнатами, 1 склад, 2 высотка. completion < 100 даёт недостроенный дом. */
    private static void building(ServerWorld w, int x, int z, int x0, int z0, int wd, int dp, int floors, int fh,
                                 Block wall, int completion, int seed, int style) {
        int lx = x - x0, lz = z - z0;
        if (lx < 0 || lz < 0 || lx >= wd || lz >= dp) return;
        int total = floors * fh;
        set(w, x, GROUND, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
        boolean edgeX = lx == 0 || lx == wd - 1, edgeZ = lz == 0 || lz == dp - 1;
        int hh = h3(x, z, seed, 3);
        double comp = completion / 100.0;

        if (edgeX || edgeZ) {
            boolean pillar = (edgeX && edgeZ) || (edgeX && lz % 5 == 0) || (edgeZ && lx % 5 == 0);
            int height;
            if (completion >= 100) height = total;
            else if (pillar) height = (int) Math.round(total * (0.55 + 0.45 * ((hh % 100) / 100.0)));
            else height = (int) Math.round(total * comp * (0.4 + 0.9 * (((hh >> 8) % 100) / 100.0)));
            height = Math.min(height, total);
            for (int dy = 0; dy < height; dy++) {
                int y = FLOOR + dy;
                if (pillar) {
                    set(w, x, y, z, ModBlocks.GLITCH_PILLAR);
                    continue;
                }
                if (lz == 0 && lx >= wd / 2 - 2 && lx <= wd / 2 + 1 && dy < 4) continue; // дверной проём
                int row = dy % fh;
                boolean window = style != 1 && (row == 2 || row == 3) && (lx + lz) % 4 == 2;
                set(w, x, y, z, window ? ModBlocks.STATIC_GLASS : wall);
            }
            if (completion >= 100 && (lx + lz) % 2 == 0) set(w, x, FLOOR + total, z, wall);
            if (completion >= 100 && edgeX && edgeZ) set(w, x, FLOOR + total + 1, z, ModBlocks.GLITCH_LAMP);
            return;
        }

        for (int f = 0; f < floors; f++) {
            int base = FLOOR + f * fh;
            if (f > 0) {
                boolean hole = style != 1 && lx >= 1 && lx <= 3 && lz >= 1 && lz <= fh + 1;
                boolean place = completion >= 100 || (hh % 100) < 60;
                if (!hole && place) set(w, x, base - 1, z, ModBlocks.CORRUPTED_PLANKS);
            }
            if (completion < 100 && base > FLOOR + total * comp + 2 && (hh % 100) < 75) continue;
            interior(w, x, z, lx, lz, base, wd, dp, fh, seed, f, style, hh);
        }
        if (completion >= 100) set(w, x, FLOOR + total, z, ModBlocks.CORRUPTED_BRICKS);
        else if ((hh % 100) < 10 && lx % 2 == 0) set(w, x, FLOOR + total, z, ModBlocks.CORRUPTED_PLANKS);
    }

    private static void interior(ServerWorld w, int x, int z, int lx, int lz, int base, int wd, int dp, int fh,
                                 int seed, int f, int style, int hh) {
        if (style == 1) { // склад: колонны, ящики, светильники
            if (lx % 6 == 3 && lz % 6 == 3) {
                for (int dy = 0; dy < fh; dy++) set(w, x, base + dy, z, ModBlocks.GLITCH_PILLAR);
                return;
            }
            if ((hh % 100) < 6) {
                set(w, x, base, z, ModBlocks.CORRUPTED_PLANKS);
                if (hh % 7 == 0) set(w, x, base + 1, z, ModBlocks.CORRUPTED_PLANKS);
            }
            if (lx % 8 == 4 && lz % 8 == 4) set(w, x, base + fh - 1, z, ModBlocks.GLITCH_LAMP);
            return;
        }
        if (lx == 2 && lz >= 1 && lz <= fh) { // лестница на следующий этаж
            setState(w, x, base + lz - 1, z, Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH));
            return;
        }
        if (style == 2) { // высотка: центральная колонна и светильники
            if (lx == wd / 2 && lz == dp / 2) {
                for (int dy = 0; dy < fh; dy++) set(w, x, base + dy, z, ModBlocks.GLITCH_PILLAR);
            }
            if (lx % 5 == 2 && lz % 5 == 2) set(w, x, base + fh - 1, z, ModBlocks.GLITCH_LAMP);
            return;
        }
        if (lx % 9 == 0 && lx > 0 && lx < wd - 1) { // перегородка между комнатами с дверью
            boolean door = lz >= dp / 2 - 1 && lz <= dp / 2 + 1;
            if (!door) for (int dy = 0; dy < fh - 1; dy++) set(w, x, base + dy, z, ModBlocks.CORRUPTED_PLANKS);
            return;
        }
        int room = lx / 9, rx = lx % 9, mid = dp / 2;
        if (rx == 4 && lz == mid) set(w, x, base + fh - 1, z, ModBlocks.GLITCH_LAMP);
        switch (h3(seed, room, f, 91) % 4) {
            case 0 -> { // гостиная: стол и стулья
                if (rx >= 3 && rx <= 5 && lz >= mid - 1 && lz <= mid + 1) set(w, x, base + 1, z, Blocks.DARK_OAK_PLANKS);
                if ((rx == 3 || rx == 5) && (lz == mid - 1 || lz == mid + 1)) set(w, x, base, z, Blocks.DARK_OAK_FENCE);
                if (rx == 2 && lz == mid) setState(w, x, base, z, Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.WEST));
                if (rx == 6 && lz == mid) setState(w, x, base, z, Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.EAST));
                if (rx == 4 && lz == mid) set(w, x, base + 2, z, Blocks.LANTERN);
            }
            case 1 -> { // библиотека
                if (lz == dp - 2 && rx >= 1 && rx <= 7) for (int dy = 0; dy < 3; dy++) set(w, x, base + dy, z, Blocks.BOOKSHELF);
                if (rx == 4 && lz == dp - 4) set(w, x, base, z, Blocks.LECTERN);
            }
            case 2 -> { // спальня: ковёр и светильник
                if (rx >= 1 && rx <= 7 && lz >= 2 && lz <= dp - 3) set(w, x, base, z, Blocks.PURPLE_CARPET);
                if (rx == 7 && lz == 2) set(w, x, base + 1, z, Blocks.LANTERN);
            }
            default -> {
                if ((hh % 100) < 4) set(w, x, base, z, ModBlocks.ERROR_BLOCK);
            }
        }
    }
}
