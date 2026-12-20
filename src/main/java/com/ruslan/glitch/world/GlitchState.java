package com.ruslan.glitch.world;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;

import java.util.ArrayList;
import java.util.List;

/**
 * Сохраняемое состояние мира (файл data/glitchmod_state.dat).
 * До первого сна и первого мира Глича (joined = false) мод полностью молчит.
 * Стадии считаются от момента, когда Глич "зашёл в игру":
 * 0 первые полдня, 1 мелкие странности, 2 наблюдение и кресты, 3 Глич появляется, 4 чанки исчезают, 5 финал.
 */
public class GlitchState extends PersistentState {
    private static final String KEY = "glitchmod_state";

    public static final long DAY = 24000L;
    public static final int ANCHORS_NEEDED = 4;
    public static final int MAX_CROSSES = 5;
    /** Когда (в тиках от захода Глича) начинается каждая стадия. Меняй под себя. */
    public static final long[] STAGE_START = {0, DAY / 2, 3 * DAY, 6 * DAY, 10 * DAY, 14 * DAY};

    public boolean joined = false;
    /** Состоялась ли первая встреча с Гличем (сцена знакомства). */
    public boolean met = false;
    /** Состоялся ли второй разговор (Глич рассказывает о себе и об игроке). */
    public boolean met2 = false;
    public long lastMusicTick = 0;
    /** Время (по времени суток) захода Глича. */
    public long startTick = -1;
    public int stage = 0;
    public boolean banished = false;
    public boolean destroyed = false;
    public int ritualProgress = 0;
    public long banishAtTick = -1;
    /** 0: якоря ещё не все; 1: идёт бой с Гличем; 2: Глич побеждён, идёт финальная сцена. */
    public int bossPhase = 0;
    public long collapseStart = -1;
    public long lastEventTick = 0;
    public long lastScareTick = -100000;
    public long lastGlitchTick = 0;
    public long lastCrossTick = 0;
    public int crossesSpawned = 0;
    public int visited = 0;
    public long lastVisitDay = -10;
    public int built = 0;
    public int structuresSpawned = 0;
    public long lastStructureTick = 0;
    public long lastSkyTick = 0;
    public long lastDecoTick = 0;
    public int skyCrosses = 0;
    public long lastUltimateDay = -1;
    public final List<Long> crosses = new ArrayList<>();
    public final List<Long> structurePositions = new ArrayList<>();
    /** Чанки, где бывали игроки: заражение расползается и по ним, а не только вокруг игрока. */
    public final List<Long> visitedChunks = new ArrayList<>();
    /** Недостроенные дома, поставленные Гличем: позиция (с Y) и размеры. Глич может перевернуть их вверх ногами. */
    public final List<Long> houseOrigins = new ArrayList<>();
    public final List<Long> houseDims = new ArrayList<>();

    private static final PersistentState.Type<GlitchState> TYPE =
            new PersistentState.Type<>(GlitchState::new, GlitchState::fromNbt, null);

    public static GlitchState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, KEY);
    }

    public static int stageFor(long elapsed) {
        for (int i = STAGE_START.length - 1; i >= 0; i--) {
            if (elapsed >= STAGE_START[i]) return i;
        }
        return 0;
    }

    public static GlitchState fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        GlitchState s = new GlitchState();
        s.joined = nbt.getBoolean("joined");
        s.met = nbt.getBoolean("met");
        s.met2 = nbt.getBoolean("met2");
        s.lastMusicTick = nbt.getLong("lastMusicTick");
        s.startTick = nbt.contains("startTick") ? nbt.getLong("startTick") : -1;
        s.stage = nbt.getInt("stage");
        s.banished = nbt.getBoolean("banished");
        s.destroyed = nbt.getBoolean("destroyed");
        s.ritualProgress = nbt.getInt("ritualProgress");
        s.banishAtTick = nbt.contains("banishAtTick") ? nbt.getLong("banishAtTick") : -1;
        s.bossPhase = nbt.getInt("bossPhase");
        s.collapseStart = nbt.contains("collapseStart") ? nbt.getLong("collapseStart") : -1;
        s.lastEventTick = nbt.getLong("lastEventTick");
        s.lastScareTick = nbt.contains("lastScareTick") ? nbt.getLong("lastScareTick") : -100000;
        s.lastGlitchTick = nbt.getLong("lastGlitchTick");
        s.lastCrossTick = nbt.getLong("lastCrossTick");
        s.crossesSpawned = nbt.getInt("crossesSpawned");
        s.visited = nbt.getInt("visited");
        s.lastVisitDay = nbt.contains("lastVisitDay") ? nbt.getLong("lastVisitDay") : -10;
        s.built = nbt.getInt("built");
        s.structuresSpawned = nbt.getInt("structuresSpawned");
        s.lastStructureTick = nbt.getLong("lastStructureTick");
        s.lastSkyTick = nbt.getLong("lastSkyTick");
        s.lastDecoTick = nbt.getLong("lastDecoTick");
        s.skyCrosses = nbt.getInt("skyCrosses");
        s.lastUltimateDay = nbt.contains("lastUltimateDay") ? nbt.getLong("lastUltimateDay") : -1;
        for (long l : nbt.getLongArray("crosses")) s.crosses.add(l);
        for (long l : nbt.getLongArray("structurePositions")) s.structurePositions.add(l);
        for (long l : nbt.getLongArray("visitedChunks")) s.visitedChunks.add(l);
        for (long l : nbt.getLongArray("houseOrigins")) s.houseOrigins.add(l);
        for (long l : nbt.getLongArray("houseDims")) s.houseDims.add(l);
        return s;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        nbt.putBoolean("joined", joined);
        nbt.putBoolean("met", met);
        nbt.putBoolean("met2", met2);
        nbt.putLong("lastMusicTick", lastMusicTick);
        nbt.putLong("startTick", startTick);
        nbt.putInt("stage", stage);
        nbt.putBoolean("banished", banished);
        nbt.putBoolean("destroyed", destroyed);
        nbt.putInt("ritualProgress", ritualProgress);
        nbt.putLong("banishAtTick", banishAtTick);
        nbt.putInt("bossPhase", bossPhase);
        nbt.putLong("collapseStart", collapseStart);
        nbt.putLong("lastEventTick", lastEventTick);
        nbt.putLong("lastScareTick", lastScareTick);
        nbt.putLong("lastGlitchTick", lastGlitchTick);
        nbt.putLong("lastCrossTick", lastCrossTick);
        nbt.putInt("crossesSpawned", crossesSpawned);
        nbt.putInt("visited", visited);
        nbt.putLong("lastVisitDay", lastVisitDay);
        nbt.putInt("built", built);
        nbt.putInt("structuresSpawned", structuresSpawned);
        nbt.putLong("lastStructureTick", lastStructureTick);
        nbt.putLong("lastSkyTick", lastSkyTick);
        nbt.putLong("lastDecoTick", lastDecoTick);
        nbt.putInt("skyCrosses", skyCrosses);
        nbt.putLong("lastUltimateDay", lastUltimateDay);
        long[] arr = new long[crosses.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = crosses.get(i);
        nbt.putLongArray("crosses", arr);
        long[] sp = new long[structurePositions.size()];
        for (int i = 0; i < sp.length; i++) sp[i] = structurePositions.get(i);
        nbt.putLongArray("structurePositions", sp);
        long[] vc = new long[visitedChunks.size()];
        for (int i = 0; i < vc.length; i++) vc[i] = visitedChunks.get(i);
        nbt.putLongArray("visitedChunks", vc);
        long[] ho = new long[houseOrigins.size()], hd = new long[houseDims.size()];
        for (int i = 0; i < ho.length; i++) { ho[i] = houseOrigins.get(i); hd[i] = houseDims.get(i); }
        nbt.putLongArray("houseOrigins", ho);
        nbt.putLongArray("houseDims", hd);
        return nbt;
    }

    /** Можно ли поставить новую постройку в точке x,z: до всех прежних не ближе minDist блоков. */
    public boolean farFromStructures(int x, int z, int minDist) {
        for (long l : structurePositions) {
            BlockPos b = BlockPos.fromLong(l);
            double dx = b.getX() - x, dz = b.getZ() - z;
            if (dx * dx + dz * dz < (double) minDist * minDist) return false;
        }
        return true;
    }

    /** Запоминает чанк, где был игрок (не больше 2500 штук). */
    public void rememberChunk(long chunkPosLong, net.minecraft.util.math.random.Random r) {
        if (visitedChunks.contains(chunkPosLong)) return;
        if (visitedChunks.size() >= 5000) visitedChunks.set(r.nextInt(visitedChunks.size()), chunkPosLong);
        else visitedChunks.add(chunkPosLong);
        markDirty();
    }

    public void addStructure(int x, int z) {
        structurePositions.add(new BlockPos(x, 0, z).asLong());
        markDirty();
    }

    public void addCross(BlockPos center) {
        crosses.add(center.asLong());
        markDirty();
    }

    public boolean removeCross(BlockPos center) {
        boolean r = crosses.remove(Long.valueOf(center.asLong()));
        if (r) markDirty();
        return r;
    }

    public BlockPos nearestCross(BlockPos from) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (long l : crosses) {
            BlockPos p = BlockPos.fromLong(l);
            double d = p.getSquaredDistance(from);
            if (d < bd) { bd = d; best = p; }
        }
        return best;
    }

    /** Для команды /glitch stage N: Глич "заходит", часы сдвигаются так, будто стадия N только началась. */
    public void jumpToStage(MinecraftServer server, int n) {
        long day = server.getOverworld().getTimeOfDay();
        joined = true;
        startTick = day - STAGE_START[n];
        stage = n;
        if (n < 5) collapseStart = -1;
        Infection.active = true;
        markDirty();
    }

    public void reset() {
        joined = false; met = false; met2 = false; lastMusicTick = 0; houseOrigins.clear(); houseDims.clear(); visitedChunks.clear(); structurePositions.clear(); startTick = -1; stage = 0; banished = false; destroyed = false;
        ritualProgress = 0; banishAtTick = -1; bossPhase = 0; collapseStart = -1;
        lastEventTick = 0; lastScareTick = -100000; lastGlitchTick = 0;
        lastCrossTick = 0; crossesSpawned = 0; crosses.clear();
        visited = 0; lastVisitDay = -10; built = 0; structuresSpawned = 0; lastStructureTick = 0;
        lastSkyTick = 0; lastDecoTick = 0; skyCrosses = 0; lastUltimateDay = -1;
        Infection.active = false;
        markDirty();
    }
}
