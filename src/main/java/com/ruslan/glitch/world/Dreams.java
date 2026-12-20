package com.ruslan.glitch.world;

import com.ruslan.glitch.entity.GlitchEntity;
import com.ruslan.glitch.entity.GlitchMinionEntity;
import com.ruslan.glitch.network.ScarePayload;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * "Сны": игрока затягивает в один из миров Глича, во сне (не чаще раза в два дня) или когда Глич сам тянет его к себе.
 * Через 5-10 минут игрок просыпается дома. "Смерть" во сне не настоящая. Первый визит заставляет Глича "зайти" в мир.
 */
public final class Dreams {
    /** chain: сколько миров уже пройдено в этом сне (через врата можно попасть в следующий, до MAX_CHAIN). */
    private record Visit(long returnAt, BlockPos returnPos, int idx, int chain) {
        Visit(long returnAt, BlockPos returnPos, int idx) {
            this(returnAt, returnPos, idx, 1);
        }
    }

    private static final int MAX_CHAIN = 3;

    private record Task(long at, Runnable run) {}

    /** true: "смерть" в мире Глича не настоящая: игрок просыпается дома, вещи и опыт целы. false: обычная смерть. */
    public static final boolean DREAM_DEATH_IS_SAFE = true;

    private static final String[] PULL_LINES = {"come with me", "i want to show you something", "follow me",
            "don't be afraid", "wake up", "look at me"};

    private static final Map<UUID, Long> wakeQueue = new HashMap<>();
    private static final Map<UUID, Long> pendingSleep = new HashMap<>();
    private static final Map<UUID, Long> pulls = new HashMap<>();
    private static final Map<UUID, BlockPos> sleepPos = new HashMap<>();
    private static final Map<UUID, Visit> visits = new HashMap<>();
    private static final Set<UUID> chaseDone = new HashSet<>();
    private static final List<Task> tasks = new ArrayList<>();

    private Dreams() {}

    public static boolean isGlitchWorld(World w) {
        return w.getRegistryKey().getValue().getNamespace().equals("glitchmod");
    }

    public static void register() {
        EntitySleepEvents.START_SLEEPING.register(Dreams::onStartSleep);
        EntitySleepEvents.ALLOW_SLEEPING.register(Dreams::allowSleep);
        ServerTickEvents.END_SERVER_TICK.register(Dreams::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register(Dreams::afterDeath);
        ServerLivingEntityEvents.ALLOW_DEATH.register(Dreams::allowDeath);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity p = handler.getPlayer();
            if (isGlitchWorld(p.getWorld()) && !visits.containsKey(p.getUuid())) {
                // игрок вышел из игры, пока был в мире Глича: вернём его домой
                visits.put(p.getUuid(), new Visit(server.getOverworld().getTime() + 100, null, -1));
            }
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            GlitchState st = GlitchState.get(server);
            Infection.active = st.joined && !st.banished && !st.destroyed;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            wakeQueue.clear();
            pendingSleep.clear();
            pulls.clear();
            sleepPos.clear();
            visits.clear();
            chaseDone.clear();
            tasks.clear();
            Infection.active = false;
            Msg.clear();
            Intro.reset();
            sleepPlan.clear();
            Gates.reset();
            GlitchDirector.clearStabilityBar();
            ChatReplies.reset();
            GlitchFx.clear();
            ChunkEraser.clear();
            LocationBuilder.clear();
        });
    }

    /** Выполнить действие через указанное число тиков. */
    public static void later(MinecraftServer server, long ticks, Runnable r) {
        tasks.add(new Task(server.getOverworld().getTime() + ticks, r));
    }

    // ------------------------------------------------------------------ сон

    private static void onStartSleep(LivingEntity entity, BlockPos pos) {
        if (!(entity instanceof ServerPlayerEntity p)) return;
        ServerWorld w = (ServerWorld) p.getWorld();
        if (w.getRegistryKey() != World.OVERWORLD) return;
        GlitchState st = GlitchState.get(w.getServer());
        if (st.banished || st.destroyed || st.stage >= 5 || st.visited >= Locations.COUNT) return;
        long day = w.getTimeOfDay() / GlitchState.DAY;
        if (day < st.lastVisitDay + 2) return; // через день: не чаще раза в два игровых дня
        pendingSleep.put(p.getUuid(), w.getTime() + 90);
        sleepPos.put(p.getUuid(), pos);
    }

    /** На игрока: {номер ночи, запрет до этого времени суток (или -1), число попыток}. */
    private static final Map<UUID, long[]> sleepPlan = new HashMap<>();
    private static final String[] DENY_LINES = {"Now is not the time to sleep", "I didn't allow it", "Why do you need to sleep?",
            "You don't need rest", "Stay awake. Stay with me", "Sleep is for those who have nothing to fear",
            "Not tonight", "I decide when you sleep"};
    private static int denyIndex = 0;

    /**
     * В мирах Глича спать нельзя. В обычном мире ночью Глич иногда не даёт уснуть; если упорно лезть в кровать,
     * он злится: сначала молния рядом, потом молния прямо в игрока.
     */
    private static PlayerEntity.SleepFailureReason allowSleep(PlayerEntity player, BlockPos pos) {
        if (isGlitchWorld(player.getWorld())) {
            if (player instanceof ServerPlayerEntity sp) Msg.bar(sp, "§8You can't sleep here.", 4);
            return PlayerEntity.SleepFailureReason.OTHER_PROBLEM;
        }
        if (player instanceof ServerPlayerEntity sp && sp.getWorld() instanceof ServerWorld w && w.getRegistryKey() == World.OVERWORLD) {
            MinecraftServer server = w.getServer();
            GlitchState st = GlitchState.get(server);
            long tod = w.getTimeOfDay() % GlitchState.DAY;
            long day = w.getTimeOfDay() / GlitchState.DAY;
            boolean night = tod >= 12500 && tod <= 23000;
            if (st.joined && !st.banished && !st.destroyed && night) {
                long[] plan = sleepPlan.get(sp.getUuid());
                if (plan == null || plan[0] != day) {
                    // Раз за ночь бросается кубик: запрет бывает примерно в одну ночь из пяти, и только до середины ночи.
                    boolean deny = tod < 17000 && w.random.nextInt(100) < 20;
                    plan = new long[]{day, deny ? 17750 : -1, 0};
                    sleepPlan.put(sp.getUuid(), plan);
                }
                if (plan[1] > 0 && tod < plan[1]) {
                    plan[2]++;
                    if (plan[2] == 1) {
                        GlitchDirector.say(server, DENY_LINES[denyIndex++ % DENY_LINES.length]);
                    } else if (plan[2] == 6) {
                        GlitchDirector.say(server, "Don't piss me off");
                        GlitchDirector.strike(w, sp.getX() + 5, sp.getZ() + 4, true);
                    } else if (plan[2] == 12) {
                        plan[2] = 0;
                        GlitchDirector.say(server, "You shouldn't have done that.");
                        GlitchDirector.strike(w, sp.getX(), sp.getZ(), false);
                    }
                    Msg.bar(sp, "§cYou have no right to sleep", 6);
                    return PlayerEntity.SleepFailureReason.OTHER_PROBLEM;
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ Глич тянет игрока сам

    /** Если за несколько дней игрок так и не уснул, Глич сам затягивает его в первый мир. */
    public static void maybeForceFirst(MinecraftServer server, ServerWorld world, List<ServerPlayerEntity> players, long now) {
        GlitchState st = GlitchState.get(server);
        if (st.visited > 0) return;
        long dayTime = world.getTimeOfDay();
        if (dayTime / GlitchState.DAY < 2 || dayTime % GlitchState.DAY < 13000) return;
        if (world.random.nextInt(40) != 0) return;
        pull(server, players.get(world.random.nextInt(players.size())));
    }

    public static boolean pull(MinecraftServer server, ServerPlayerEntity p) {
        GlitchState st = GlitchState.get(server);
        if (st.banished || st.destroyed || st.visited >= Locations.COUNT) return false;
        UUID id = p.getUuid();
        if (isGlitchWorld(p.getWorld()) || visits.containsKey(id) || pulls.containsKey(id) || wakeQueue.containsKey(id)) return false;
        ServerWorld ow = server.getOverworld();
        ServerPlayNetworking.send(p, new ScarePayload(70, 5));
        GlitchDirector.say(server, PULL_LINES[ow.random.nextInt(PULL_LINES.length)]);
        pulls.put(id, ow.getTime() + 70);
        return true;
    }

    // ------------------------------------------------------------------ вход и выход

    private static void startNaturalVisit(MinecraftServer server, ServerPlayerEntity p, BlockPos ret, long now) {
        GlitchState st = GlitchState.get(server);
        if (st.visited >= Locations.COUNT) return;
        long day = server.getOverworld().getTimeOfDay() / GlitchState.DAY;
        boolean ok = enter(server, p, st.visited, ret, now);
        st.lastVisitDay = day;
        if (ok) st.visited++;
        else Msg.bar(p, "§8Something tried to pull you in, but there is nowhere to go. Create a NEW world with this mod.");
        st.markDirty();
    }

    /** Телепортирует игрока в мир номер idx. Возвращает false, если такого измерения нет. */
    public static boolean enter(MinecraftServer server, ServerPlayerEntity p, int idx, BlockPos ret, long now) {
        return enterChain(server, p, idx, ret, now, 1);
    }

    private static boolean enterChain(MinecraftServer server, ServerPlayerEntity p, int idx, BlockPos ret, long now, int chain) {
        Locations.Loc loc = Locations.get(idx);
        ServerWorld lw = server.getWorld(Locations.worldKey(idx));
        if (lw == null) return false;
        GlitchState st = GlitchState.get(server);
        // мир строится кусками по мере движения игрока; вокруг точки появления кусок строится сразу
        Vec3d spawnPoint = loc.spawn();
        LocationBuilder.prepare(lw, idx, ((int) Math.floor(spawnPoint.x)) >> 4, ((int) Math.floor(spawnPoint.z)) >> 4);
        if ((st.built & (1 << idx)) == 0) {
            st.built |= (1 << idx);
            st.markDirty();
        }
        if (p.isSleeping()) p.wakeUp(false, true);
        Vec3d sp = loc.spawn();
        p.teleport(lw, sp.x, sp.y, sp.z, 0f, 0f);
        GlitchDirector.title(p, "§k#§r §5" + loc.name() + " §r§k#", "§7" + loc.subtitle());
        ServerPlayNetworking.send(p, new ScarePayload(40, 1));
        ServerPlayNetworking.send(p, new ScarePayload(idx, 10)); // тёмная музыка в мире Глича
        long visitTicks = (loc.seconds() + lw.random.nextInt(41)) * 20L; // около 2 минут
        LocationBuilder.populate(lw, idx, p, visitTicks);
        visits.put(p.getUuid(), new Visit(now + visitTicks, ret, idx, chain));
        chaseDone.remove(p.getUuid());
        Gates.arrived(p.getUuid(), now);
        return true;
    }

    private static void leave(MinecraftServer server, ServerPlayerEntity p, Visit v) {
        leave(server, p, v, null);
    }

    public static int visitIdx(UUID id) {
        Visit v = visits.get(id);
        return v == null ? -1 : v.idx();
    }

    /** Игрок вошёл во врата: если можно, попадает в следующий мир, иначе просыпается дома. */
    public static void passGate(MinecraftServer server, ServerPlayerEntity p) {
        Visit v = visits.get(p.getUuid());
        if (v == null || v.idx() < 0) return;
        GlitchState st = GlitchState.get(server);
        long now = server.getOverworld().getTime();
        int next = st.visited;
        boolean canChain = v.chain() < MAX_CHAIN && next < Locations.COUNT && next != v.idx();
        if (!canChain) {
            visits.remove(p.getUuid());
            leave(server, p, v, "§7The gate lets go of you. You wake up...");
            return;
        }
        if (p.getWorld() instanceof ServerWorld from && isGlitchWorld(from)) {
            for (GlitchEntity g : from.getEntitiesByType(TypeFilter.instanceOf(GlitchEntity.class), e -> true)) g.discard();
        }
        boolean ok = enterChain(server, p, next, v.returnPos(), now, v.chain() + 1);
        if (ok) {
            st.visited++;
            st.markDirty();
            Msg.bar(p, "§5The gate opens...", 4);
        } else {
            visits.remove(p.getUuid());
            leave(server, p, v, "§7The gate lets go of you. You wake up...");
        }
    }

    private static void leave(MinecraftServer server, ServerPlayerEntity p, Visit v, String message) {
        ServerWorld ow = server.getOverworld();
        if (p.getWorld() instanceof ServerWorld from && isGlitchWorld(from)) {
            for (GlitchEntity g : from.getEntitiesByType(TypeFilter.instanceOf(GlitchEntity.class), e -> true)) {
                g.discard();
            }
        }
        chaseDone.remove(p.getUuid());
        BlockPos r = (v != null && v.returnPos() != null) ? v.returnPos().up() : ow.getSpawnPos();
        p.teleport(ow, r.getX() + 0.5, r.getY(), r.getZ() + 0.5, p.getYaw(), p.getPitch());
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0));
        Msg.bar(p, message != null ? message : "§7You wake up in a cold sweat. Was it a dream?");

        GlitchState st = GlitchState.get(server);
        if (!st.joined && !st.banished && !st.destroyed) joinNow(server);
    }

    /** Глич "заходит" в мир: с этого момента начинаются звуки, тексты, структуры и всё остальное. */
    public static void joinNow(MinecraftServer server) {
        GlitchState st = GlitchState.get(server);
        st.joined = true;
        st.startTick = server.getOverworld().getTimeOfDay();
        st.stage = 0;
        st.markDirty();
        Infection.active = true;
        later(server, 40, () -> announceJoin(server));
    }

    private static void announceJoin(MinecraftServer server) {
        server.getPlayerManager().broadcast(Text.literal("Glitch joined the game").formatted(Formatting.YELLOW), false);
        for (ServerPlayerEntity p : new ArrayList<>(server.getPlayerManager().getPlayerList())) {
            Achievements.grant(p, "its_already_here", "joined");
            Lore.giveRecipeBook(p); // книга с рецептом Якоря реальности (с картинками)
        }
        later(server, 80, () -> GlitchDirector.say(server, "hi"));
    }

    // ------------------------------------------------------------------ Глич в мирах

    public static void scheduleGlitch(ServerPlayerEntity p, ServerWorld lw, GlitchEntity.Mode mode, long delayTicks, int life) {
        MinecraftServer server = lw.getServer();
        UUID id = p.getUuid();
        later(server, delayTicks, () -> {
            ServerPlayerEntity pp = server.getPlayerManager().getPlayer(id);
            if (pp != null && pp.getWorld() == lw) placeGlitch(lw, pp, mode, life);
        });
    }

    private static void placeGlitch(ServerWorld lw, ServerPlayerEntity p, GlitchEntity.Mode mode, int life) {
        BlockPos spot;
        if (mode == GlitchEntity.Mode.WATCH) {
            spot = GlitchDirector.findSpotInFront(lw, p, 30);
            if (spot == null) spot = GlitchDirector.findSpotAround(lw, p.getBlockPos(), 18, 32);
        } else {
            spot = GlitchDirector.findSpotInFront(lw, p, 14);
            if (spot == null) spot = GlitchDirector.findSpotAround(lw, p.getBlockPos(), 8, 16);
        }
        if (spot == null) spot = GlitchDirector.findSpotAround(lw, p.getBlockPos(), 4, 10);
        if (spot == null) return;
        GlitchDirector.spawnGlitch(lw, p, spot, mode, life);
        if (mode != GlitchEntity.Mode.WATCH) {
            ServerPlayNetworking.send(p, new ScarePayload(25 + lw.random.nextInt(25), 0));
        }
    }

    // ------------------------------------------------------------------ тик

    private static void tick(MinecraftServer server) {
        ServerWorld ow = server.getOverworld();
        long now = ow.getTime();
        Msg.tick(server);
        GlitchFx.tick();
        LocationBuilder.tick(server);
            Gates.tick(server);

        if (!tasks.isEmpty()) {
            List<Task> due = new ArrayList<>();
            for (Task t : tasks) if (now >= t.at()) due.add(t);
            tasks.removeAll(due);
            for (Task t : due) t.run().run();
        }

        List<UUID> sleepDue = new ArrayList<>();
        for (Map.Entry<UUID, Long> e : pendingSleep.entrySet()) if (now >= e.getValue()) sleepDue.add(e.getKey());
        for (UUID id : sleepDue) {
            pendingSleep.remove(id);
            BlockPos bed = sleepPos.remove(id);
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
            if (p != null && p.isSleeping()) startNaturalVisit(server, p, bed, now);
        }

        List<UUID> pullDue = new ArrayList<>();
        for (Map.Entry<UUID, Long> e : pulls.entrySet()) if (now >= e.getValue()) pullDue.add(e.getKey());
        for (UUID id : pullDue) {
            pulls.remove(id);
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
            if (p != null && !isGlitchWorld(p.getWorld())) startNaturalVisit(server, p, p.getBlockPos().down(), now);
        }

        List<UUID> returnDue = new ArrayList<>();
        for (Map.Entry<UUID, Visit> e : visits.entrySet()) if (now >= e.getValue().returnAt()) returnDue.add(e.getKey());
        for (UUID id : returnDue) {
            Visit v = visits.remove(id);
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
            if (p != null && isGlitchWorld(p.getWorld())) leave(server, p, v);
        }

        List<UUID> wakeDue = new ArrayList<>();
        for (Map.Entry<UUID, Long> e : wakeQueue.entrySet()) if (now >= e.getValue()) wakeDue.add(e.getKey());
        for (UUID id : wakeDue) {
            wakeQueue.remove(id);
            Visit v = visits.remove(id);
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
            if (p != null && isGlitchWorld(p.getWorld())) {
                leave(server, p, v, "§7You wake up in your bed, shaken. It felt real.");
            }
            GlitchDirector.vanishAllGlitches(server);
        }

        if (now % 20 == 0) perSecond(server, now);
    }

    private static void perSecond(MinecraftServer server, long now) {
        GlitchState st = GlitchState.get(server);
        for (ServerPlayerEntity p : new ArrayList<>(server.getPlayerManager().getPlayerList())) {
            if (!isGlitchWorld(p.getWorld())) continue;
            ServerWorld w = (ServerWorld) p.getWorld();
            UUID id = p.getUuid();
            if (p.getY() < 8) { // упал в пустоту: просыпается дома
                Visit v = visits.remove(id);
                leave(server, p, v);
                continue;
            }
            Visit vis = visits.get(id);
            if (vis != null) {
                long remaining = vis.returnAt() - now;
                if (remaining > 580 && remaining <= 600) {
                    Msg.bar(p, "§8The dream is fading...");
                } else if (remaining > 80 && remaining <= 100) {
                    Msg.bar(p, "§8You feel yourself waking up...", 5);
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 100, 0));
                }
                // Torchlit Corridor: пройдёшь 40 блоков, и Глич появится сзади
                if (vis.idx() >= 0 && "chase".equals(Locations.get(vis.idx()).special())
                        && !chaseDone.contains(id) && p.getZ() >= 40) {
                    chaseDone.add(id);
                    BlockPos spot = new BlockPos(0, 63, (int) p.getZ() - 16);
                    GlitchDirector.spawnGlitch(w, p, spot, GlitchEntity.Mode.HUNT, (int) Math.max(600, remaining));
                    ServerPlayNetworking.send(p, new ScarePayload(45, 0));
                    GlitchDirector.say(server, "i'm right behind you");
                }
            }
            Random r = w.random;
            GlitchFx.spawn(w, p, 6);
            LocationBuilder.maintainMinions(w, vis != null ? vis.idx() : -1, p);
            LocationBuilder.maintainCreatures(w, vis != null ? vis.idx() : -1, p);
            if (vis != null) Gates.hint(p, vis.idx(), now);
            if (r.nextInt(60) == 0) GlitchDirector.say(server, GlitchDirector.lineFor(Math.max(2, st.stage), r));
            if (r.nextInt(40) == 0) ServerPlayNetworking.send(p, new ScarePayload(8 + r.nextInt(14), 1));
            if (r.nextInt(120) == 0) ServerPlayNetworking.send(p, new ScarePayload(20 + r.nextInt(30), 0));
        }
    }

    // ------------------------------------------------------------------ смерть игрока

    /** Смертельный урон в мире Глича отменяется: игрок "умирает во сне" и просыпается в обычном мире. */
    private static boolean allowDeath(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity instanceof ServerPlayerEntity p)) return true;
        if (!DREAM_DEATH_IS_SAFE || !isGlitchWorld(p.getWorld())) return true;
        MinecraftServer server = p.getServer();
        if (server == null) return true;
        p.setHealth(6.0f);
        if (wakeQueue.containsKey(p.getUuid())) return false; // уже просыпается
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 80, 4));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 100, 0));
        String why = source.getAttacker() instanceof GlitchEntity ? "§4Glitch caught you."
                : source.getAttacker() instanceof GlitchMinionEntity ? "§4The minions caught you." : "§4You black out.";
        GlitchDirector.title(p, why, "§7...and you wake up.");
        ServerPlayNetworking.send(p, new ScarePayload(35, 0));
        wakeQueue.put(p.getUuid(), server.getOverworld().getTime() + 30);
        return false;
    }

    private static void afterDeath(LivingEntity entity, DamageSource source) {
        if (!(entity instanceof ServerPlayerEntity p)) return;
        wakeQueue.remove(p.getUuid());
        visits.remove(p.getUuid());
        pendingSleep.remove(p.getUuid());
        pulls.remove(p.getUuid());
        sleepPos.remove(p.getUuid());
        MinecraftServer server = p.getServer();
        if (server != null) GlitchDirector.vanishAllGlitches(server);
    }
}
