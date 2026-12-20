package com.ruslan.glitch.world;

import com.ruslan.glitch.GlitchMod;
import com.ruslan.glitch.block.ModBlocks;
import com.ruslan.glitch.entity.GlitchEntity;
import com.ruslan.glitch.network.ScarePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Врата: в каждом мире Глича есть выход (арка с лучом света). Чтобы попасть в следующий мир, нужно дойти до врат, а их
 * охраняют существа, которые просыпаются, когда игрок подходит. Спустя 15 секунд после прибытия игроку подсказывают
 * направление и расстояние до врат. Пройти сквозь врата значит попасть в следующий мир (до трёх миров за один сон).
 */
public final class Gates {
    private static final int F = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static final int[][] POS = {
            {170, 120}, {-225, 165}, {172, 116}, {0, 408}, {-190, 150}, {Integer.MIN_VALUE, 400},
            {200, -140}, {0, 285}, {-160, -170}, {0, 608}, {0, 255}
    };
    private static final Map<UUID, Long> arrival = new HashMap<>();
    private static final Map<UUID, Long> lastPass = new HashMap<>();
    private static final Set<String> ambushed = new HashSet<>();
    private static final String[] AMBUSH_LINES = {"the door is not for you", "go back", "you were never meant to leave", "they are hungry"};

    private Gates() {}

    public static void reset() {
        arrival.clear();
        lastPass.clear();
        ambushed.clear();
    }

    public static void arrived(UUID id, long now) {
        arrival.put(id, now);
        ambushed.removeIf(k -> k.startsWith(id.toString()));
    }

    /** Нижний блок врат (на уровне пола). */
    public static BlockPos pos(int idx) {
        int x = POS[idx][0], z = POS[idx][1];
        if (idx == 5) x = LocationBuilder.islandX(40);
        return new BlockPos(x, LocationBuilder.surfaceY(idx, x, z), z);
    }

    public static boolean isGateChunk(int idx, int cx, int cz) {
        if (idx < 0 || idx >= POS.length) return false;
        BlockPos g = pos(idx);
        return (g.getX() >> 4) == cx && (g.getZ() >> 4) == cz;
    }

    private static void set(ServerWorld w, int x, int y, int z, Block b) {
        w.setBlockState(new BlockPos(x, y, z), b.getDefaultState(), F);
    }

    private static void setState(ServerWorld w, int x, int y, int z, BlockState s) {
        w.setBlockState(new BlockPos(x, y, z), s, F);
    }

    /** Строит арку врат: рамка из колонн, рунический порог, маяк с лучом света над перемычкой. */
    public static void build(ServerWorld w, int idx) {
        BlockPos g = pos(idx);
        int gx = g.getX(), gz = g.getZ(), y0 = g.getY();
        BlockState dirt = Blocks.DIRT.getDefaultState();
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int x = gx - 5; x <= gx + 5; x++) { // площадка 11x11, опоры вниз
            for (int z = gz - 5; z <= gz + 5; z++) {
                set(w, x, y0 - 1, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
                for (int dy = 2; dy <= 14; dy++) {
                    m.set(x, y0 - dy, z);
                    BlockState s = w.getBlockState(m);
                    if (s.isAir() || !s.getFluidState().isEmpty()) w.setBlockState(m, dirt, F);
                    else break;
                }
                for (int dy = 0; dy <= 12; dy++) set(w, x, y0 + dy, z, Blocks.AIR);
            }
        }
        for (int x = gx - 3; x <= gx + 3; x++) for (int z = gz - 2; z <= gz + 2; z++) set(w, x, y0 - 1, z, ModBlocks.RUNE_BLOCK);
        for (int dy = 0; dy <= 5; dy++) { // колонны
            set(w, gx - 2, y0 + dy, gz, ModBlocks.GLITCH_PILLAR);
            set(w, gx + 2, y0 + dy, gz, ModBlocks.GLITCH_PILLAR);
        }
        for (int x = gx - 2; x <= gx + 2; x++) set(w, x, y0 + 5, gz, ModBlocks.CORRUPTED_BRICKS);
        set(w, gx - 2, y0 + 6, gz, ModBlocks.GLITCH_LAMP);
        set(w, gx + 2, y0 + 6, gz, ModBlocks.GLITCH_LAMP);
        set(w, gx, y0 + 6, gz, Blocks.BEACON);                 // луч света над вратами
        set(w, gx, y0 + 7, gz, Blocks.MAGENTA_STAINED_GLASS);
        for (int s = -1; s <= 1; s += 2) { // две лампы на земле у входа
            set(w, gx + s * 3, y0, gz - 3, Blocks.OBSIDIAN);
            set(w, gx + s * 3, y0 + 1, gz - 3, ModBlocks.GLITCH_LAMP);
        }
    }

    /** Каждые 5 тиков: проход сквозь врата и пробуждение стражей. */
    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 5 != 0) return;
        long now = server.getOverworld().getTime();
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!(p.getWorld() instanceof ServerWorld w) || !Dreams.isGlitchWorld(w)) continue;
            int idx = LocationBuilder.indexOf(w);
            if (idx < 0 || idx >= POS.length) continue;
            BlockPos g = pos(idx);
            double dx = p.getX() - (g.getX() + 0.5), dz = p.getZ() - (g.getZ() + 0.5), dy = p.getY() - g.getY();
            double dist2 = dx * dx + dz * dz;
            if (dist2 < 56.0 * 56.0) ambush(w, p, idx, g);
            if (dist2 < 4.0 * 4.0 && Math.abs(dx) <= 1.8 && Math.abs(dz) <= 1.4 && dy > -1 && dy < 5) {
                long last = lastPass.getOrDefault(p.getUuid(), -1000L);
                if (now - last > 100) {
                    lastPass.put(p.getUuid(), now);
                    Dreams.passGate(server, p);
                }
            }
            if (now % 10 == 0 && dist2 < 70.0 * 70.0) { // портал мерцает частицами
                w.spawnParticles(ParticleTypes.REVERSE_PORTAL, g.getX() + 0.5, g.getY() + 2.5, g.getZ() + 0.5, 12, 0.9, 1.6, 0.2, 0.05);
            }
        }
    }

    /** Подходишь к вратам: стражи просыпаются. Чем дальше мир, тем их больше и они страшнее. */
    private static void ambush(ServerWorld w, ServerPlayerEntity p, int idx, BlockPos gate) {
        String key = p.getUuid() + ":" + idx;
        if (!ambushed.add(key)) return;
        MinecraftServer server = w.getServer();
        GlitchDirector.say(server, AMBUSH_LINES[w.random.nextInt(AMBUSH_LINES.length)]);
        ServerPlayNetworking.send(p, new ScarePayload(40, 8));
        int count = Math.min(8, 3 + idx / 2);
        for (int i = 0; i < count; i++) {
            BlockPos s = GlitchDirector.findSpotAround(w, gate, 8, 22);
            if (s == null) continue;
            MobEntity e = make(w, guardKind(idx, w));
            if (e == null) continue;
            e.refreshPositionAndAngles(s.getX() + 0.5, s.getY(), s.getZ() + 0.5, w.random.nextFloat() * 360f, 0f);
            e.setTarget(p);
            w.spawnEntity(e);
            GlitchDirector.puff(w, s.getX() + 0.5, s.getY(), s.getZ() + 0.5);
        }
        if (idx % 2 == 1) Dreams.scheduleGlitch(p, w, GlitchEntity.Mode.HUNT, 30, 20 * 45);
    }

    private static int guardKind(int idx, ServerWorld w) {
        int[] pool = idx <= 1 ? new int[]{0, 0, 0, 1}
                : idx <= 3 ? new int[]{0, 1, 2}
                : idx <= 6 ? new int[]{1, 2, 2, 3}
                : idx <= 8 ? new int[]{2, 3, 3, 4}
                : new int[]{1, 3, 3, 4, 2};
        return pool[w.random.nextInt(pool.length)];
    }

    private static MobEntity make(ServerWorld w, int kind) {
        return switch (kind) {
            case 0 -> GlitchMod.MINION.create(w);
            case 1 -> GlitchMod.WALKER.create(w);
            case 2 -> GlitchMod.CRAWLER.create(w);
            case 3 -> GlitchMod.STALKER.create(w);
            default -> GlitchMod.MIMIC.create(w);
        };
    }

    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    /** Подсказка выхода: стрелка относительно взгляда и расстояние. Появляется через 15 секунд после прибытия. */
    public static void hint(ServerPlayerEntity p, int idx, long now) {
        if (idx < 0 || idx >= POS.length) return;
        Long t0 = arrival.get(p.getUuid());
        if (t0 == null || now - t0 < 300) return;
        BlockPos g = pos(idx);
        double dx = g.getX() + 0.5 - p.getX(), dz = g.getZ() + 0.5 - p.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) (MathHelper.atan2(-dx, dz) * 180.0 / Math.PI);
        float rel = MathHelper.wrapDegrees(targetYaw - p.getYaw());
        int k = Math.floorMod(Math.round(rel / 45f), 8);
        Msg.bar(p, "§8The way out: §7" + ARROWS[k] + " §8" + (int) dist + " m", 2);
    }
}
