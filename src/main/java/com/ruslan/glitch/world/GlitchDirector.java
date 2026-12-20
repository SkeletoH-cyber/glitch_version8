package com.ruslan.glitch.world;

import com.ruslan.glitch.GlitchMod;
import com.ruslan.glitch.ModSounds;
import com.ruslan.glitch.block.ModBlocks;
import com.ruslan.glitch.entity.GlitchCrawlerEntity;
import com.ruslan.glitch.entity.GlitchEntity;
import com.ruslan.glitch.entity.GlitchWalkerEntity;
import com.ruslan.glitch.network.ScarePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.block.RedstoneTorchBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameRules;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Comparator;
import java.util.List;

/**
 * "Режиссёр". До того как Глич "зайдёт" (после первого мира Глича) не происходит ничего: ни звуков, ни текстов.
 * Дальше все события начинаются со второго игрового дня и усиливаются по стадиям.
 */
public final class GlitchDirector {
    private GlitchDirector() {}

    private static final String[] STAGE_TEXT = {
            null,
            "§8§k||§r §7Something feels different...§r §8§k||",
            "§8The world trembles. Blocks vanish.",
            "§4§k|||§r §cGlitch is awake§r §4§k|||",
            "§4Chunks are crumbling...",
            "§4§lTHE WORLD IS COLLAPSING"
    };

    private static final String[] MESSAGES = {
            "§8§k||||§r §7Are you still there?§r §8§k||||",
            "§4§kXXX§r §cThis world is not real§r §4§kXXX",
            "§8Glitch is watching you",
            "§7Error: block not found",
            "§c0x0000FFFF §8- reality fault",
            "§8§k|||§r §7Don't turn around§r §8§k|||",
            "§7Something moved behind you.",
            "§8You feel like you're being counted.",
            "§7The air feels wrong.",
            "§8§kXX§r §7It remembers your name§r §8§kXX",
            "§7Did that tree always look like that?",
            "§8Nothing is following you. Keep walking."
    };

    private static final String[] LINES_EARLY = {"hi", "it's me", "can you hear me?", "hello?", "nice world",
            "i like it here", "is anyone there?", "i'm new here", "you can see me, right?"};
    private static final String[] LINES_MID = {"i can see you", "i'm watching you", "don't look away",
            "nice base. shame if it vanished", "did you hear that?", "i like what you built", "you're not alone",
            "why are you running?", "i'm closer than you think", "i know where you sleep", "i moved something. can you tell?"};
    private static final String[] LINES_LATE = {"you can't leave", "this world is mine now", "i'm right behind you",
            "you can't stop me", "run", "i'm still here", "it's almost over", "everything will fade",
            "you can't wake up", "there's nowhere left to hide", "look at what you've done"};
    private static final String[] WATCH_LINES = {"i'm watching you", "i can see you", "don't look away", "you can't hide"};

    // ------------------------------------------------------------------ речь Глича

    public static String lineFor(int stage, Random r) {
        String[] a = stage <= 1 ? LINES_EARLY : stage <= 3 ? LINES_MID : LINES_LATE;
        return a[r.nextInt(a.length)];
    }

    /** Глич пишет в общий чат от своего имени. */
    public static void say(MinecraftServer server, String msg) {
        server.getPlayerManager().broadcast(Text.literal("<§cGlitch§r> " + msg), false);
    }

    // ------------------------------------------------------------------ главный тик

    public static void tick(ServerWorld world) {
        if (world.getRegistryKey() != World.OVERWORLD) return;
        MinecraftServer server = world.getServer();
        GlitchState st = GlitchState.get(server);
        if (st.banished || st.destroyed) return;
        List<ServerPlayerEntity> players = world.getPlayers();
        if (players.isEmpty()) return;

        long now = world.getTime();
        if (!st.joined) { // до захода Глича мир молчит
            if (now % 20 == 0) Dreams.maybeForceFirst(server, world, players, now);
            return;
        }

        long dayTime = world.getTimeOfDay();
        long elapsed = Math.max(0, dayTime - st.startTick);
        int newStage = GlitchState.stageFor(elapsed);
        if (newStage != st.stage) {
            boolean up = newStage > st.stage;
            st.stage = newStage;
            st.markDirty();
            if (up) announceStage(players, newStage);
        }

        ChunkEraser.tick(world);

        if (st.ritualProgress >= GlitchState.ANCHORS_NEEDED) {
            ritual(world, st, players, now);
            return;
        }

        if (now % 20 != 0) return;
        long dayIdx = dayTime / GlitchState.DAY;
        if (dayIdx < 1) return; // манипуляции начинаются со второго дня
        secondly(world, st, players, now, dayIdx);
    }

    private static void secondly(ServerWorld world, GlitchState st, List<ServerPlayerEntity> players, long now, long dayIdx) {
        Random r = world.random;
        MinecraftServer server = world.getServer();
        ServerPlayerEntity p = players.get(r.nextInt(players.size()));
        int stage = st.stage;

        if (stage >= 5) {
            collapse(world, st, players, now);
            return;
        }
        if (stage < 1) return; // первые полдня после захода Глича: тишина

        // первая встреча: Глич стоит перед игроком и знакомится
        if (stage >= 2 && !st.met) {
            if (now - st.lastGlitchTick > 1200 && r.nextInt(25) == 0) Intro.start(world, st, p, now);
            return;
        }

        // второй разговор: Глич рассказывает о себе и об игроке
        if (stage >= 3 && st.met && !st.met2 && now - st.lastGlitchTick > 1200 && r.nextInt(30) == 0) {
            if (Intro.start(world, st, p, now, 1)) return;
        }

        // Глич сам тянет игрока в свои миры
        if (stage >= 2 && st.visited < Locations.COUNT && dayIdx >= st.lastVisitDay + 1 && r.nextInt(600) == 0) {
            Dreams.pull(server, p);
        }

        if (st.crossesSpawned < GlitchState.MAX_CROSSES && now - st.lastCrossTick > 14000 && r.nextInt(4) == 0) {
            spawnCrossNear(world, st, p, now);
        }
        if (stage >= 2 && st.skyCrosses < 2 && now - st.lastDecoTick > 24000 && r.nextInt(8) == 0) {
            spawnDecoCross(world, st, p, now);
        }
        // постройки: редко и далеко друг от друга
        if (st.structuresSpawned < 6 && now - st.lastStructureTick > 18000 && r.nextInt(12) == 0) {
            spawnStructureNear(world, st, p, now);
        }
        // мир понемногу заражается: деревья и земля вокруг
        Infection.rememberAndSpread(world, st, p, now, r, stage); // редко, зато по всему исследованному миру
        if (r.nextInt(Math.max(200, 420 - stage * 50)) == 0) monologue(server, p, stage, r);
        if (stage >= 3 && r.nextInt(480) == 0) { // Глич переворачивает дерево или дом вверх ногами (редко)
            boolean done = r.nextInt(100) < 60 ? flipTree(world, p, r) : flipHouse(world, st, p, r);
            if (!done) done = flipTree(world, p, r);
            if (done && r.nextInt(3) == 0) say(server, "turn it over. it looks better.");
        }
        maybeMusic(st, players, now, r);
        if (stage >= 2) spawnCreatures(world, st, p, r);

        // тряска экрана и помехи: чем дальше от спавна, тем чаще
        double fromSpawn = Math.sqrt(p.getX() * p.getX() + p.getZ() * p.getZ());
        int wobble = switch (stage) { case 1 -> 320; case 2 -> 200; case 3 -> 140; default -> 100; };
        if (fromSpawn > 400) wobble /= 2;
        if (r.nextInt(wobble) == 0) {
            ServerPlayNetworking.send(p, new ScarePayload(30 + r.nextInt(50), r.nextInt(3) == 0 ? 5 : 4));
        }

        int period = switch (stage) { case 1 -> 260; case 2 -> 160; case 3 -> 110; default -> 75; };
        if (r.nextInt(period) == 0) ambientEvent(world, st, p, dayIdx);

        int speakPeriod = switch (stage) { case 1 -> 420; case 2 -> 260; case 3 -> 180; default -> 110; };
        if (r.nextInt(speakPeriod) == 0) say(server, lineFor(stage, r));

        if (stage >= 2 && now - st.lastSkyTick > 6000 && r.nextInt(30) == 0) {
            if (spawnSkyWatcher(world, p)) {
                st.lastSkyTick = now;
                st.markDirty();
            }
        }
        if (stage >= 3) {
            long cooldown = stage == 3 ? 9000 : 5000;
            if (now - st.lastGlitchTick > cooldown && r.nextInt(8) == 0) appear(world, st, p, now);
        }
        if (stage >= 4 && now - st.lastEventTick > 1800 && r.nextInt(10) == 0) {
            eraseNearbyChunk(world, st, p, now);
        }
    }

    // ------------------------------------------------------------------ события

    private static void announceStage(List<ServerPlayerEntity> players, int stage) {
        if (stage >= STAGE_TEXT.length || STAGE_TEXT[stage] == null) return;
        for (ServerPlayerEntity p : players) {
            Msg.bar(p, STAGE_TEXT[stage], 9);
            if (stage >= 4) {
                ServerPlayNetworking.send(p, new ScarePayload(160, 9)); // чёрный экран, сирена и бегущий текст
            } else {
                ServerPlayNetworking.send(p, new ScarePayload(15, 1));
            }
        }
    }

    private static void ambientEvent(ServerWorld world, GlitchState st, ServerPlayerEntity p, long dayIdx) {
        Random r = world.random;
        int pool = st.stage >= 3 ? 10 : st.stage >= 2 ? 8 : 4;
        switch (r.nextInt(pool)) {
            case 0, 1 -> whisper(world, p);
            case 2 -> ServerPlayNetworking.send(p, new ScarePayload(10 + r.nextInt(10), 1));
            case 3 -> Msg.bar(p, MESSAGES[r.nextInt(MESSAGES.length)], 8);
            case 4 -> vanishLights(world, p);
            case 5 -> vanishBlocks(world, p, st.stage >= 4 ? 4 : 2);
            case 6 -> {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 100, 0));
                whisper(world, p);
            }
            case 7 -> ServerPlayNetworking.send(p, new ScarePayload(3 + r.nextInt(3), 0)); // кадр-вспышка
            case 8 -> scareEvent(p, r);
            default -> {
                // самый страшный скример: очень редко, не чаще раза в игровой день
                if (st.stage >= 4 && dayIdx > st.lastUltimateDay && r.nextInt(8) == 0) {
                    st.lastUltimateDay = dayIdx;
                    st.markDirty();
                    ServerPlayNetworking.send(p, new ScarePayload(100, 6));
                } else {
                    scareEvent(p, r);
                }
            }
        }
    }

    /** Обычные скримеры: лицо, ложная ошибка игры, глаза во тьме. */
    private static void scareEvent(ServerPlayerEntity p, Random r) {
        int roll = r.nextInt(100);
        if (roll < 55) ServerPlayNetworking.send(p, new ScarePayload(20 + r.nextInt(30), 0));
        else if (roll < 78) ServerPlayNetworking.send(p, new ScarePayload(50, 7));
        else ServerPlayNetworking.send(p, new ScarePayload(60, 8));
    }

    /** Редкие тихие "глитч-звуки": собственные, разные, с разной высотой и небольшой громкостью. */
    private static void whisper(ServerWorld world, ServerPlayerEntity p) {
        Random r = world.random;
        SoundEvent s = ModSounds.AMBIENT_POOL[r.nextInt(ModSounds.AMBIENT_POOL.length)];
        BlockPos at = p.getBlockPos().add(r.nextInt(17) - 8, 0, r.nextInt(17) - 8);
        world.playSound(null, at, s, SoundCategory.AMBIENT, 0.35f + r.nextFloat() * 0.35f, 0.75f + r.nextFloat() * 0.5f);
    }

    private static boolean underPlayer(ServerPlayerEntity p, BlockPos pos) {
        return Math.abs(pos.getX() - p.getBlockX()) <= 1
                && Math.abs(pos.getZ() - p.getBlockZ()) <= 1
                && pos.getY() < p.getBlockY() && pos.getY() >= p.getBlockY() - 3;
    }

    private static boolean protectedBlock(BlockState s) {
        return s.isAir() || s.isOf(Blocks.BEDROCK) || s.isOf(Blocks.NETHERRACK) || ModBlocks.ALL.contains(s.getBlock())
                || s.isOf(Blocks.CRYING_OBSIDIAN) || s.isOf(Blocks.REDSTONE_TORCH);
    }

    private static void vanishBlocks(ServerWorld world, ServerPlayerEntity p, int radius) {
        Random r = world.random;
        BlockPos c = p.getBlockPos().add(r.nextInt(25) - 12, r.nextInt(5) - 1, r.nextInt(25) - 12);
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz > radius * radius + 1) continue;
                    m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    if (underPlayer(p, m)) continue;
                    if (protectedBlock(world.getBlockState(m))) continue;
                    world.setBlockState(m, Blocks.AIR.getDefaultState(), ChunkEraser.FLAGS);
                }
            }
        }
        puff(world, c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
    }

    private static void vanishLights(ServerWorld world, ServerPlayerEntity p) {
        Random r = world.random;
        BlockPos.Mutable m = new BlockPos.Mutable();
        int removed = 0;
        for (int i = 0; i < 60 && removed < 2; i++) {
            m.set(p.getBlockX() + r.nextInt(21) - 10, p.getBlockY() + r.nextInt(9) - 4, p.getBlockZ() + r.nextInt(21) - 10);
            BlockState s = world.getBlockState(m);
            if (s.getLuminance() > 0 && s.getFluidState().isEmpty() && !protectedBlock(s)) {
                world.setBlockState(m, Blocks.AIR.getDefaultState(), ChunkEraser.FLAGS);
                removed++;
            }
        }
    }

    public static void puff(ServerWorld w, double x, double y, double z) {
        w.spawnParticles(ParticleTypes.PORTAL, x, y + 1, z, 40, 0.4, 0.8, 0.4, 0.6);
        w.spawnParticles(ParticleTypes.SMOKE, x, y + 1, z, 12, 0.3, 0.6, 0.3, 0.02);
    }

    /** Исчезновение Глича: облако частиц, "рассыпание" и тихий собственный звук. */
    public static void vanishFx(ServerWorld w, double x, double y, double z) {
        puff(w, x, y, z);
        w.spawnParticles(ParticleTypes.REVERSE_PORTAL, x, y + 1, z, 70, 0.5, 1.0, 0.5, 0.18);
        w.spawnParticles(ParticleTypes.END_ROD, x, y + 1, z, 20, 0.4, 0.9, 0.4, 0.05);
        w.playSound(null, BlockPos.ofFloored(x, y, z), ModSounds.ENTITY_TELEPORT, SoundCategory.HOSTILE, 0.6f, 0.6f);
    }

    /** Косметическая молния (без урона и огня) возле игрока. */
    private static void lightning(ServerWorld world, ServerPlayerEntity p) {
        Random r = world.random;
        LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world);
        if (bolt == null) return;
        int x = p.getBlockX() + r.nextInt(41) - 20, z = p.getBlockZ() + r.nextInt(41) - 20;
        int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
        bolt.refreshPositionAfterTeleport(x + 0.5, y, z + 0.5);
        bolt.setCosmetic(true);
        world.spawnEntity(bolt);
    }

    // ------------------------------------------------------------------ кресты (парят в небе, без опоры)

    /** Ритуальные кресты: очень далеко (300-600 блоков) и высоко в небе, без земли под ними. Их мало. */
    public static boolean spawnCrossNear(ServerWorld world, GlitchState st, ServerPlayerEntity p, long now) {
        Random r = world.random;
        for (int i = 0; i < 10; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            int d = 300 + r.nextInt(300);
            int x = p.getBlockX() + (int) (Math.cos(ang) * d);
            int z = p.getBlockZ() + (int) (Math.sin(ang) * d);
            world.getChunk(x >> 4, z >> 4); // подгружаем далёкий чанк
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos base = new BlockPos(x, y + 20 + r.nextInt(30), z);
            buildCross(world, base, r.nextBoolean());
            st.addCross(base.up(1));
            st.crossesSpawned++;
            st.lastCrossTick = now;
            st.markDirty();
            return true;
        }
        return false;
    }

    /** Перевёрнутый крест: балка 5 блоков, перекладина низко, сверху красный (редстоуновый) факел. Никакой опоры. */
    private static void buildCross(ServerWorld world, BlockPos base, boolean axisX) {
        BlockState rack = Blocks.NETHERRACK.getDefaultState();
        for (int dy = 0; dy < 5; dy++) world.setBlockState(base.up(dy), rack, 3);
        BlockPos center = base.up(1);
        world.setBlockState(center, Blocks.CRYING_OBSIDIAN.getDefaultState(), 3);
        world.setBlockState(axisX ? center.east() : center.south(), rack, 3);
        world.setBlockState(axisX ? center.west() : center.north(), rack, 3);
        world.setBlockState(base.up(5), Blocks.REDSTONE_TORCH.getDefaultState().with(RedstoneTorchBlock.LIT, true), 3);
    }

    /** Огромные декоративные кресты высоко в небе (ритуалу не помогают): просто смотрят сверху. */
    private static void spawnDecoCross(ServerWorld world, GlitchState st, ServerPlayerEntity p, long now) {
        Random r = world.random;
        for (int i = 0; i < 10; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            int d = 250 + r.nextInt(200);
            int x = p.getBlockX() + (int) (Math.cos(ang) * d);
            int z = p.getBlockZ() + (int) (Math.sin(ang) * d);
            world.getChunk(x >> 4, z >> 4);
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) + 55 + r.nextInt(25);
            boolean axisX = r.nextBoolean();
            BlockState rack = Blocks.NETHERRACK.getDefaultState();
            for (int dy = 0; dy < 11; dy++) world.setBlockState(new BlockPos(x, y + dy, z), rack, 3);
            for (int k = -3; k <= 3; k++) {
                world.setBlockState(new BlockPos(x + (axisX ? k : 0), y + 3, z + (axisX ? 0 : k)), rack, 3);
            }
            world.setBlockState(new BlockPos(x, y + 3, z), Blocks.CRYING_OBSIDIAN.getDefaultState(), 3);
            world.setBlockState(new BlockPos(x, y + 11, z), Blocks.REDSTONE_TORCH.getDefaultState().with(RedstoneTorchBlock.LIT, true), 3);
            st.skyCrosses++;
            st.lastDecoTick = now;
            st.markDirty();
            return;
        }
    }

    public static void eraseCross(ServerWorld world, BlockPos center) {
        for (int dy = -1; dy <= 4; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) > 1) continue;
                    BlockPos p = center.add(dx, dy, dz);
                    BlockState s = world.getBlockState(p);
                    if (s.isOf(Blocks.NETHERRACK) || s.isOf(Blocks.CRYING_OBSIDIAN) || s.isOf(Blocks.REDSTONE_TORCH)) {
                        world.setBlockState(p, Blocks.AIR.getDefaultState(), 3);
                    }
                }
            }
        }
        puff(world, center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
    }

    /** Постройки из блоков Глича: редко, далеко (60-130 блоков) и не ближе 200 блоков к уже построенным. */
    private static void spawnStructureNear(ServerWorld world, GlitchState st, ServerPlayerEntity p, long now) {
        Random r = world.random;
        for (int i = 0; i < 10; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            int d = 70 + r.nextInt(60);
            int x = p.getBlockX() + (int) (Math.cos(ang) * d);
            int z = p.getBlockZ() + (int) (Math.sin(ang) * d);
            if (!st.farFromStructures(x, z, 200)) continue;
            String name = Structures.NAMES[r.nextInt(Structures.NAMES.length)];
            BlockPos o = Structures.placeAtSurface(world, x, z, name, r);
            if (o != null) {
                st.structuresSpawned++;
                st.lastStructureTick = now;
                st.addStructure(x, z);
                int[] dims = Structures.houseDims(name);
                if (dims != null) {
                    st.houseOrigins.add(o.asLong());
                    st.houseDims.add((long) dims[0] | ((long) dims[1] << 8) | ((long) dims[2] << 16));
                    st.markDirty();
                }
                return;
            }
        }
    }

    // ------------------------------------------------------------------ существа верхнего мира, музыка, реакции

    // ------------------------------------------------------------------ монологи, перевороты, счётчик стабильности

    private static final String[][] MONO_EARLY = {
            {"do you ever wonder who built this place?", "not you. someone before you.", "he was lonely too."},
            {"have you noticed the trees?", "they lean a little more every day.", "or maybe it is you who is leaning."},
            {"it is very quiet tonight, isn't it?", "i like it when the world holds its breath."},
            {"do you talk to yourself when you mine?", "i listen. you say such interesting things."},
            {"what is it like to be certain of the ground?", "i have forgotten."}
    };
    private static final String[][] MONO_MID = {
            {"i moved one of your blocks yesterday.", "did you notice?", "no. of course you didn't.", "i will move another."},
            {"you keep running. why?", "there is no edge to this world that i am not already standing on."},
            {"do you ever count the days?", "i do.", "every one is a little more mine."},
            {"tell me something, {name}.", "when you close your eyes, what do you see?", "i see a door. i see it every time."},
            {"i like the way you build.", "so careful. so sure.", "i love watching sure things fall."}
    };
    private static final String[][] MONO_LATE = {
            {"the sky is thinner today.", "can you see it? the seams are showing.", "soon you will be able to see through."},
            {"i was a whisper once.", "now i am a weather.", "tomorrow i will be a climate."},
            {"you are so stubborn, {name}.", "so was he.", "it did not help him either."},
            {"do you hear it? the world is humming.", "it is learning my name."}
    };

    /** Глич говорит в чат несколькими фразами подряд: вопросы, рассуждения, обращение по имени. */
    private static void monologue(MinecraftServer server, ServerPlayerEntity p, int stage, Random r) {
        String[][] pool = stage <= 2 ? MONO_EARLY : stage == 3 ? MONO_MID : MONO_LATE;
        String[] lines = pool[r.nextInt(pool.length)];
        long delay = 0;
        for (String line : lines) {
            final String text = line.replace("{name}", p.getName().getString());
            Dreams.later(server, delay, () -> say(server, text));
            delay += 55 + line.length() * 2L;
        }
    }

    /** Переворачивает ближайшее дерево вверх ногами: крона стоит на земле, ствол торчит в небо. */
    private static boolean flipTree(ServerWorld world, ServerPlayerEntity p, Random r) {
        for (int attempt = 0; attempt < 8; attempt++) {
            double ang = r.nextDouble() * Math.PI * 2;
            int d = 25 + r.nextInt(55);
            int x = p.getBlockX() + (int) (Math.cos(ang) * d), z = p.getBlockZ() + (int) (Math.sin(ang) * d);
            if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) continue;
            int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
            BlockPos.Mutable m = new BlockPos.Mutable(x, top - 1, z);
            if (!world.getBlockState(m).isIn(BlockTags.LEAVES)) continue;
            BlockPos start = null;
            for (int dy = 1; dy <= 14 && start == null; dy++) {
                for (int dx = -3; dx <= 3 && start == null; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        m.set(x + dx, top - 1 - dy, z + dz);
                        if (world.getBlockState(m).isIn(BlockTags.LOGS)) { start = m.toImmutable(); break; }
                    }
                }
            }
            if (start == null) continue;
            BlockPos base = start;
            while (world.getBlockState(base.down()).isIn(BlockTags.LOGS)) base = base.down();
            Map<BlockPos, BlockState> blocks = new HashMap<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            blocks.put(base, world.getBlockState(base));
            queue.add(base);
            while (!queue.isEmpty() && blocks.size() < 700) {
                BlockPos cur = queue.poll();
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                    BlockPos n = cur.add(dx, dy, dz);
                    if (blocks.containsKey(n) || n.getY() < base.getY()) continue;
                    BlockState bs = world.getBlockState(n);
                    if (bs.isIn(BlockTags.LOGS) || bs.isIn(BlockTags.LEAVES)) { blocks.put(n, bs); queue.add(n); }
                }
            }
            if (blocks.size() < 14) continue;
            int baseY = base.getY(), maxY = baseY;
            for (BlockPos bp : blocks.keySet()) maxY = Math.max(maxY, bp.getY());
            for (BlockPos bp : blocks.keySet()) world.setBlockState(bp, Blocks.AIR.getDefaultState(), ChunkEraser.FLAGS);
            for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
                BlockPos bp = e.getKey();
                BlockState bs = e.getValue();
                if (bs.contains(LeavesBlock.PERSISTENT)) bs = bs.with(LeavesBlock.PERSISTENT, true);
                world.setBlockState(new BlockPos(bp.getX(), baseY + (maxY - bp.getY()), bp.getZ()), bs, ChunkEraser.FLAGS);
            }
            vanishFx(world, base.getX() + 0.5, baseY, base.getZ() + 0.5);
            return true;
        }
        return false;
    }

    /** Переворачивает недостроенный дом Глича вверх ногами: крыша на земле, пол в небе. */
    private static boolean flipHouse(ServerWorld world, GlitchState st, ServerPlayerEntity p, Random r) {
        for (int i = 0; i < st.houseOrigins.size(); i++) {
            BlockPos o = BlockPos.fromLong(st.houseOrigins.get(i));
            long dm = st.houseDims.get(i);
            if (o.getSquaredDistance(p.getBlockPos()) > 200.0 * 200.0) continue;
            if (!world.getChunkManager().isChunkLoaded(o.getX() >> 4, o.getZ() >> 4)) continue;
            int hx = (int) (dm & 0xFF), hz = (int) ((dm >> 8) & 0xFF), height = (int) ((dm >> 16) & 0xFF);
            flipBox(world, o, hx + 3, hz + 4, height);
            st.houseOrigins.remove(i);
            st.houseDims.remove(i);
            st.markDirty();
            return true;
        }
        return false;
    }

    private static void flipBox(ServerWorld w, BlockPos o, int rx, int rz, int height) {
        int y0 = o.getY();
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        for (int x = o.getX() - rx; x <= o.getX() + rx; x++)
            for (int y = y0 - 1; y <= y0 + height; y++)
                for (int z = o.getZ() - rz; z <= o.getZ() + rz; z++) {
                    BlockPos bp = new BlockPos(x, y, z);
                    BlockState bs = w.getBlockState(bp);
                    if (!bs.isAir() && ModBlocks.ALL.contains(bs.getBlock())) blocks.put(bp, bs); // только блоки самого дома
                }
        for (BlockPos bp : blocks.keySet()) w.setBlockState(bp, Blocks.AIR.getDefaultState(), ChunkEraser.FLAGS);
        for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
            BlockPos bp = e.getKey();
            BlockState bs = e.getValue();
            if (bs.contains(StairsBlock.HALF)) bs = bs.with(StairsBlock.HALF, bs.get(StairsBlock.HALF) == BlockHalf.TOP ? BlockHalf.BOTTOM : BlockHalf.TOP);
            if (bs.contains(SlabBlock.TYPE)) {
                SlabType t = bs.get(SlabBlock.TYPE);
                if (t != SlabType.DOUBLE) bs = bs.with(SlabBlock.TYPE, t == SlabType.TOP ? SlabType.BOTTOM : SlabType.TOP);
            }
            int ny = (y0 + height) + (y0 - 1) - bp.getY();
            w.setBlockState(new BlockPos(bp.getX(), ny, bp.getZ()), bs, ChunkEraser.FLAGS);
        }
        vanishFx(w, o.getX() + 0.5, y0, o.getZ() + 0.5);
    }

    private static ServerBossBar stabilityBar = null;

    /** Счётчик стабильности мира: полоса босса горит всё время финала. */
    private static void updateStabilityBar(List<ServerPlayerEntity> players, int pct, GlitchState st) {
        if (stabilityBar == null) stabilityBar = new ServerBossBar(Text.literal("World stability"), BossBar.Color.RED, BossBar.Style.NOTCHED_10);
        stabilityBar.setName(Text.literal("§4§lWORLD STABILITY: " + pct + "%   §r§7Anchors: " + st.ritualProgress + "/" + GlitchState.ANCHORS_NEEDED));
        stabilityBar.setPercent(Math.max(0f, Math.min(1f, pct / 100f)));
        for (ServerPlayerEntity p : players) stabilityBar.addPlayer(p);
    }

    public static void clearStabilityBar() {
        if (stabilityBar != null) {
            stabilityBar.clearPlayers();
            stabilityBar = null;
        }
    }

    /** Новые существа (Walker и Crawler) появляются в обычном мире рядом с игроком, ночью чаще. */
    private static void spawnCreatures(ServerWorld world, GlitchState st, ServerPlayerEntity p, Random r) {
        boolean night = world.getTimeOfDay() % GlitchState.DAY >= 12500;
        if (r.nextInt(night ? 55 : 120) != 0) return;
        Box box = p.getBoundingBox().expand(90);
        int n = world.getEntitiesByClass(GlitchWalkerEntity.class, box, e -> true).size()
                + world.getEntitiesByClass(GlitchCrawlerEntity.class, box, e -> true).size();
        int cap = st.stage >= 4 ? 7 : st.stage >= 3 ? 5 : 3;
        if (n >= cap) return;
        BlockPos spot = findSpotAround(world, p.getBlockPos(), 32, 60);
        if (spot == null) return;
        MobEntity e = r.nextInt(100) < 45 ? GlitchMod.WALKER.create(world) : GlitchMod.CRAWLER.create(world);
        if (e == null) return;
        e.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, r.nextFloat() * 360f, 0f);
        world.spawnEntity(e);
        puff(world, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
    }

    /** Тёмная фоновая музыка: раз в несколько минут (чаще к финалу). */
    private static void maybeMusic(GlitchState st, List<ServerPlayerEntity> players, long now, Random r) {
        long period = switch (st.stage) { case 1 -> 12000L; case 2 -> 9000L; case 3 -> 7000L; default -> 5000L; };
        if (now - st.lastMusicTick < period || r.nextInt(25) != 0) return;
        st.lastMusicTick = now;
        st.markDirty();
        int track = r.nextInt(ModSounds.MUSIC.length);
        for (ServerPlayerEntity p : players) ServerPlayNetworking.send(p, new ScarePayload(track, 10));
    }

    /** Все существа верхнего мира исчезают (кроме самого Глича): мир пустеет перед концом. */
    private static void purgeMobs(ServerWorld world) {
        List<Entity> list = new ArrayList<>();
        for (Entity e : world.iterateEntities()) {
            if (e instanceof MobEntity && !(e instanceof GlitchEntity)) list.add(e);
        }
        for (Entity e : list) e.discard();
    }

    /** Молния (настоящая или только эффект) в точке x,z. */
    public static void strike(ServerWorld world, double x, double z, boolean cosmetic) {
        LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world);
        if (bolt == null) return;
        int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING, (int) x, (int) z);
        bolt.refreshPositionAfterTeleport(x, y, z);
        bolt.setCosmetic(cosmetic);
        world.spawnEntity(bolt);
    }

    /** Реакция Глича на каждый установленный якорь: с каждым разом злее и с дрожащим (портящимся) текстом. */
    public static void onAnchor(MinecraftServer server, ServerPlayerEntity p, int count) {
        if (count < 1 || count > 3) return;
        ServerWorld w = (ServerWorld) p.getWorld();
        Random r = w.random;
        String[][] pool = {
                {"what are you doing?", "don't touch that", "that tickles"},
                {"stop that.", "i said don't", "you're hurting something old"},
                {"I SAID STOP.", "do you know what you are doing?!", "enough!"}
        };
        String line = pool[count - 1][r.nextInt(pool[count - 1].length)];
        say(server, Lore.garble(line, r, (count - 1) * 7));
        ServerPlayNetworking.send(p, new ScarePayload(40 + count * 20, 5));
        if (count >= 2) p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60 + count * 40, 0));
        strike(w, p.getX() + 6, p.getZ() + 6, true);
        if (count == 3) spawnGlitchNear(p, 8); // злой Глич приходит сам
    }

    // ------------------------------------------------------------------ Глич

    private static void appear(ServerWorld world, GlitchState st, ServerPlayerEntity p, long now) {
        Random r = world.random;
        int roll = r.nextInt(100);
        GlitchEntity.Mode mode;
        if (st.stage == 3) {
            mode = roll < 30 ? GlitchEntity.Mode.WATCH : roll < 50 ? GlitchEntity.Mode.SKY
                    : roll < 80 ? GlitchEntity.Mode.STRIKE : GlitchEntity.Mode.HUNT;
        } else {
            mode = roll < 15 ? GlitchEntity.Mode.WATCH : roll < 30 ? GlitchEntity.Mode.SKY
                    : roll < 65 ? GlitchEntity.Mode.STRIKE : GlitchEntity.Mode.HUNT;
        }

        if (mode == GlitchEntity.Mode.SKY) {
            if (spawnSkyWatcher(world, p)) {
                st.lastGlitchTick = now;
                st.lastSkyTick = now;
                st.markDirty();
            }
            return;
        }

        BlockPos spot;
        if (mode == GlitchEntity.Mode.WATCH) {
            spot = findSpotInFront(world, p, 28 + r.nextInt(8));
            if (spot == null) spot = findSpotAround(world, p.getBlockPos(), 20, 32);
        } else {
            spot = findSpotInFront(world, p, 7 + r.nextInt(3));
        }
        if (spot == null) return;

        int life = mode == GlitchEntity.Mode.WATCH ? 20 * 45 : 20 * (30 + r.nextInt(30));
        GlitchEntity g = spawnGlitch(world, p, spot, mode, life);
        if (g == null) return;
        st.lastGlitchTick = now;
        if (mode != GlitchEntity.Mode.WATCH && now - st.lastScareTick > 3000) {
            st.lastScareTick = now;
            scareEvent(p, r);
        }
        if (mode == GlitchEntity.Mode.WATCH) say(world.getServer(), WATCH_LINES[r.nextInt(WATCH_LINES.length)]);
        else if (r.nextInt(3) == 0) say(world.getServer(), "hi");
        st.markDirty();
    }

    /** Глич висит высоко в небе и наблюдает: исчезает, когда на него посмотрят, или через минуту. */
    public static boolean spawnSkyWatcher(ServerWorld world, ServerPlayerEntity p) {
        Random r = world.random;
        for (int i = 0; i < 10; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            int d = 35 + r.nextInt(30);
            int x = p.getBlockX() + (int) (Math.cos(ang) * d);
            int z = p.getBlockZ() + (int) (Math.sin(ang) * d);
            int y = p.getBlockY() + 22 + r.nextInt(16);
            if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) continue;
            BlockPos pos = new BlockPos(x, y, z);
            if (!world.getBlockState(pos).isAir() || !world.getBlockState(pos.up()).isAir()) continue;
            return spawnGlitch(world, p, pos, GlitchEntity.Mode.SKY, 20 * 60) != null;
        }
        return false;
    }

    /** HUNT-Глич перед игроком (команды, ритуал, финал). */
    public static GlitchEntity spawnGlitchNear(ServerPlayerEntity player, int dist) {
        ServerWorld world = (ServerWorld) player.getWorld();
        BlockPos spot = findSpotInFront(world, player, dist);
        if (spot == null) return null;
        return spawnGlitch(world, player, spot, GlitchEntity.Mode.HUNT, 20 * 30 + world.random.nextInt(20 * 30));
    }

    public static GlitchEntity spawnGlitch(ServerWorld world, ServerPlayerEntity player, BlockPos spot,
                                           GlitchEntity.Mode mode, int life) {
        GlitchEntity g = GlitchMod.GLITCH.create(world);
        if (g == null) return null;
        g.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, world.random.nextFloat() * 360f, 0f);
        g.lifeTicks = life;
        g.setMode(mode);
        if (mode == GlitchEntity.Mode.HUNT || mode == GlitchEntity.Mode.STRIKE || mode == GlitchEntity.Mode.BOSS) g.setTarget(player);
        world.spawnEntity(g);
        g.lookAtEntity(player, 360f, 360f);
        puff(world, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        return g;
    }

    /** Когда убит игрок (или он ушёл), все Глич-сущности пропадают с эффектом. */
    public static void vanishAllGlitches(MinecraftServer server) {
        for (ServerWorld w : server.getWorlds()) {
            for (GlitchEntity g : w.getEntitiesByType(TypeFilter.instanceOf(GlitchEntity.class), e -> true)) {
                vanishFx(w, g.getX(), g.getY(), g.getZ());
                g.discard();
            }
        }
    }

    public static BlockPos findSpotInFront(ServerWorld world, ServerPlayerEntity p, int dist) {
        Random r = world.random;
        Vec3d look = p.getRotationVec(1.0f);
        double lx = look.x, lz = look.z;
        double len = Math.sqrt(lx * lx + lz * lz);
        if (len < 0.01) { lx = 1; lz = 0; len = 1; }
        lx /= len;
        lz /= len;
        BlockPos base = p.getBlockPos();
        for (int sign = 1; sign >= -1; sign -= 2) {
            for (int i = 0; i < 10; i++) {
                int d = Math.max(3, dist - i % 4);
                int x = base.getX() + (int) Math.round(lx * d * sign) + r.nextInt(3) - 1;
                int z = base.getZ() + (int) Math.round(lz * d * sign) + r.nextInt(3) - 1;
                BlockPos s = standableNear(world, x, base.getY(), z);
                if (s != null) return s;
            }
        }
        return null;
    }

    public static BlockPos findSpotAround(ServerWorld world, BlockPos center, int minD, int maxD) {
        Random r = world.random;
        for (int i = 0; i < 14; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            int d = minD + r.nextInt(Math.max(1, maxD - minD + 1));
            int x = center.getX() + (int) Math.round(Math.cos(ang) * d);
            int z = center.getZ() + (int) Math.round(Math.sin(ang) * d);
            BlockPos s = standableNear(world, x, center.getY(), z);
            if (s != null) return s;
        }
        return null;
    }

    private static BlockPos standableNear(ServerWorld world, int x, int y, int z) {
        if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) return null;
        int[] dys = {0, 1, -1, 2, -2, 3, -3, 4, -4, 5, -5, 6, -6, 8, -8};
        for (int dy : dys) {
            BlockPos p = new BlockPos(x, y + dy, z);
            if (world.getBlockState(p).isAir() && world.getBlockState(p.up()).isAir()
                    && world.getBlockState(p.down()).isSolidBlock(world, p.down())) {
                return p;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ чанки и финал

    private static void eraseNearbyChunk(ServerWorld world, GlitchState st, ServerPlayerEntity p, long now) {
        Random r = world.random;
        ChunkPos c = p.getChunkPos();
        for (int i = 0; i < 10; i++) {
            int dx = r.nextInt(9) - 4, dz = r.nextInt(9) - 4;
            if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
            if (!world.getChunkManager().isChunkLoaded(c.x + dx, c.z + dz)) continue;
            ChunkPos target = new ChunkPos(c.x + dx, c.z + dz);
            if (r.nextInt(100) < 22) ChunkEraser.enqueueLift(target, 40 + r.nextInt(50)); // чанк взмывает в небо
            else ChunkEraser.enqueue(target);
            st.lastEventTick = now;
            st.markDirty();
            ServerPlayNetworking.send(p, new ScarePayload(20, 1));
            whisper(world, p);
            return;
        }
    }

    private static void seedChunks(ServerWorld world, List<ServerPlayerEntity> players, int radius) {
        List<ChunkPos> list = new ArrayList<>();
        for (ServerPlayerEntity p : players) {
            ChunkPos c = p.getChunkPos();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dz * dz <= radius * radius) list.add(new ChunkPos(c.x + dx, c.z + dz));
                }
            }
        }
        list.sort(Comparator.comparingDouble((ChunkPos cp) -> -minDist2(cp, players)));
        for (ChunkPos cp : list) {
            if (world.getChunkManager().isChunkLoaded(cp.x, cp.z)) ChunkEraser.enqueue(cp);
        }
    }

    private static double minDist2(ChunkPos cp, List<ServerPlayerEntity> players) {
        double best = Double.MAX_VALUE;
        for (ServerPlayerEntity p : players) {
            ChunkPos c = p.getChunkPos();
            double dx = cp.x - c.x, dz = cp.z - c.z;
            best = Math.min(best, dx * dx + dz * dz);
        }
        return best;
    }

    /** Финал: ночь и гроза, молнии, тряска, растущее заражение, счётчик стабильности мира, сирена и Глич рядом. */
    private static void collapse(ServerWorld world, GlitchState st, List<ServerPlayerEntity> players, long now) {
        Random r = world.random;
        MinecraftServer server = world.getServer();
        if (st.collapseStart < 0) {
            st.collapseStart = now;
            st.markDirty();
            world.setWeather(0, 20 * 60 * 12, true, true);
            world.setTimeOfDay((world.getTimeOfDay() / GlitchState.DAY) * GlitchState.DAY + 18000);
            for (ServerPlayerEntity p : players) {
                title(p, "§4§lTHE WORLD IS COLLAPSING", "§7Stop Glitch. Before it's too late.");
                ServerPlayNetworking.send(p, new ScarePayload(160, 9));  // чёрный экран, сирена, бегущий текст
            }
            say(server, "you can't stop me");
            server.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false, server);
            purgeMobs(world);
        }
        long t = now - st.collapseStart;
        purgeMobs(world);
        ServerPlayerEntity p0 = players.get(r.nextInt(players.size()));

        if (t > 200 && t % 60 == 0) lightning(world, p0);
        if (t > 200 && t % 300 == 0) {
            for (ServerPlayerEntity p : players) ServerPlayNetworking.send(p, new ScarePayload(60, 5));
        }
        Infection.pass(world, p0, 8); // земля и деревья вокруг быстро заражаются
        if (t % 1200 == 0) world.setTimeOfDay((world.getTimeOfDay() / GlitchState.DAY) * GlitchState.DAY + 18000);
        if (t > 0 && t % 3600 == 0) {
            for (ServerPlayerEntity p : players) ServerPlayNetworking.send(p, new ScarePayload(160, 9));
        }

        // стабильность мира: 100% -> 0% примерно за 45 секунд, полоса горит постоянно
        double frac = Math.min(1.0, t / (20.0 * 45));
        int pct = (int) Math.round(100 * (1 - frac));
        updateStabilityBar(players, pct, st);
        if (t == 200) say(server, "do you feel it? the ground is leaving");
        else if (t == 500) say(server, "half of it is already mine");
        else if (t == 760) say(server, "almost there");
        else if (t == 1000) say(server, "listen. it's quiet now");
        if (t % 800 == 0 && t > 0) say(server, lineFor(5, r));
        if (t % 100 == 0) seedChunks(world, players, 6);
        if (t % 80 == 0) { // некоторые чанки поднимаются высоко в небо
            ChunkPos pc = p0.getChunkPos();
            int ldx = r.nextInt(9) - 4, ldz = r.nextInt(9) - 4;
            if (Math.abs(ldx) >= 2 || Math.abs(ldz) >= 2) ChunkEraser.enqueueLift(new ChunkPos(pc.x + ldx, pc.z + ldz), 50 + r.nextInt(60));
        }
        if (t % 600 == 0) {
            for (ServerPlayerEntity p : players) spawnGlitchNear(p, 6);
        }
        boolean erased = t > 600 && !ChunkEraser.isBusy();
        if (erased || t > 20L * 70) finishWorld(server, st, players);
    }

    /** Плохая концовка: Глич прощается, чёрный экран, и мир больше не открыть. */
    private static void finishWorld(MinecraftServer server, GlitchState st, List<ServerPlayerEntity> players) {
        st.destroyed = true;
        st.markDirty();
        ChunkEraser.clear();
        clearStabilityBar();
        Infection.active = false;
        for (ServerPlayerEntity p : players) ServerPlayNetworking.send(p, new ScarePayload(120, 6));
        say(server, "it's over.");
        Dreams.later(server, 60, () -> say(server, "thank you for building such a beautiful world."));
        Dreams.later(server, 130, () -> say(server, "it will be so much quieter now."));
        Dreams.later(server, 200, () -> say(server, "goodbye."));
        Dreams.later(server, 230, () -> {
            for (ServerPlayerEntity p : new ArrayList<>(server.getPlayerManager().getPlayerList()))
                ServerPlayNetworking.send(p, new ScarePayload(100, 2));
        });
        Dreams.later(server, 320, () -> {
            try {
                server.save(false, true, true);
            } catch (Exception ignored) {
            }
            Text msg = Text.literal("§4The world crumbled. Glitch won.\n§7You can never enter it again.");
            for (ServerPlayerEntity p : new ArrayList<>(server.getPlayerManager().getPlayerList())) {
                p.networkHandler.disconnect(msg);
            }
        });
    }

    // ------------------------------------------------------------------ ритуал и изгнание

    private static long bossSpawnAt = 0;

    /**
     * Хорошая концовка. Когда все якоря стоят, Глич в ярости говорит "Now meet with me in person." и появляется сам:
     * начинается босс-файт. Когда его убивают, он кричит, говорит, что ты наделал, и исчезает навсегда.
     */
    private static void ritual(ServerWorld world, GlitchState st, List<ServerPlayerEntity> players, long now) {
        MinecraftServer server = world.getServer();
        if (st.bossPhase == 0) {
            st.bossPhase = 1;
            st.markDirty();
            bossSpawnAt = now + 230;
            for (ServerPlayerEntity p : players) {
                title(p, "§5ANCHORS IN PLACE", "§7Glitch is furious...");
                ServerPlayNetworking.send(p, new ScarePayload(220, 5));
            }
            String[] lines = {"no", "NO.", "what have you done"};
            for (int i = 0; i < lines.length; i++) {
                final String line = lines[i];
                final int fi = i;
                Dreams.later(server, 20L + i * 34L, () -> {
                    say(server, Lore.garble(line, server.getOverworld().random, fi * 14));
                    for (ServerPlayerEntity p : new ArrayList<>(server.getOverworld().getPlayers())) {
                        lightning(server.getOverworld(), p);
                        ServerPlayNetworking.send(p, new ScarePayload(30, 5));
                    }
                });
            }
            Dreams.later(server, 150, () -> {
                say(server, "Now meet with me in person.");
                for (ServerPlayerEntity p : new ArrayList<>(server.getOverworld().getPlayers())) ServerPlayNetworking.send(p, new ScarePayload(60, 1));
            });
            Dreams.later(server, 230, () -> {
                List<ServerPlayerEntity> now2 = new ArrayList<>(server.getOverworld().getPlayers());
                if (now2.isEmpty()) return;
                spawnBoss(server.getOverworld(), now2.get(server.getOverworld().random.nextInt(now2.size())), 1.0f);
                for (ServerPlayerEntity p : now2) title(p, "§5§lGLITCH", "§7Defeat him.");
            });
            return;
        }
        if (st.bossPhase == 1) {
            if (now > bossSpawnAt + 100 && now % 100 == 0 && !players.isEmpty()) {
                boolean alive = !world.getEntitiesByType(TypeFilter.instanceOf(GlitchEntity.class),
                        g -> g.isAlive() && g.getMode() == GlitchEntity.Mode.BOSS).isEmpty();
                if (!alive) spawnBoss(world, players.get(world.random.nextInt(players.size())), 0.7f); // если пропал, вернётся ослабленным
            }
            return;
        }
        if (now % 10 == 0) {
            for (ServerPlayerEntity p : players) puff(world, p.getX(), p.getY(), p.getZ());
        }
        if (st.banishAtTick >= 0 && now >= st.banishAtTick) banish(server);
    }

    public static void spawnBoss(ServerWorld world, ServerPlayerEntity p, float hpFrac) {
        BlockPos spot = findSpotInFront(world, p, 12);
        if (spot == null) spot = p.getBlockPos().add(6, 0, 0);
        GlitchEntity g = spawnGlitch(world, p, spot, GlitchEntity.Mode.BOSS, Integer.MAX_VALUE / 2);
        if (g != null && hpFrac < 1.0f) g.setHealth(g.getMaxHealth() * hpFrac);
        for (ServerPlayerEntity pl : world.getPlayers()) ServerPlayNetworking.send(pl, new ScarePayload(40, 5));
    }

    /** Смена фазы боя: он говорит, зовёт помощь и бьёт молнией. */
    public static void bossPhase(ServerWorld sw, GlitchEntity g, int phase) {
        MinecraftServer server = sw.getServer();
        say(server, phase == 2 ? "You are stronger than he was." : "If I fall, I take the world with me!");
        for (ServerPlayerEntity p : sw.getPlayers()) {
            ServerPlayNetworking.send(p, new ScarePayload(50, phase == 2 ? 2 : 5));
            lightning(sw, p);
        }
        LivingEntity t = g.getTarget();
        if (t != null) bossSummon(sw, g, t, phase);
    }

    /** Приспешники и существа Глича приходят на помощь боссу (не больше 8 одновременно). */
    public static void bossSummon(ServerWorld sw, GlitchEntity g, LivingEntity target, int phase) {
        Box box = g.getBoundingBox().expand(40);
        int near = sw.getEntitiesByClass(MobEntity.class, box, e -> !(e instanceof GlitchEntity)).size();
        int count = Math.min(2 + phase, 8 - near);
        for (int i = 0; i < count; i++) {
            BlockPos s = findSpotAround(sw, target.getBlockPos(), 5, 12);
            if (s == null) continue;
            MobEntity e;
            int roll = sw.random.nextInt(100);
            if (phase >= 2 && roll < 25) e = GlitchMod.WALKER.create(sw);
            else if (phase >= 2 && roll < 45) e = GlitchMod.CRAWLER.create(sw);
            else e = GlitchMod.MINION.create(sw);
            if (e == null) continue;
            e.refreshPositionAndAngles(s.getX() + 0.5, s.getY(), s.getZ() + 0.5, sw.random.nextFloat() * 360f, 0f);
            e.setTarget(target);
            sw.spawnEntity(e);
            puff(sw, s.getX() + 0.5, s.getY(), s.getZ() + 0.5);
        }
    }

    /** Глич убит: он кричит, говорит, что ты наделал, лишается голоса и навсегда уходит. */
    public static void bossDefeated(MinecraftServer server, ServerWorld sw, double x, double y, double z) {
        GlitchState st = GlitchState.get(server);
        if (st.bossPhase == 2) return;
        st.bossPhase = 2;
        long now = server.getOverworld().getTime();
        st.banishAtTick = now + 300;
        st.markDirty();
        vanishFx(sw, x, y, z);
        for (ServerPlayerEntity p : sw.getPlayers()) {
            title(p, "§5GLITCH IS FALLING", "§7It is not over yet...");
            ServerPlayNetworking.send(p, new ScarePayload(260, 5));
        }
        String[] lines = {"AAAAAAAH", "what... have you DONE", "i only wanted to be heard", "the anchors... they burn", "stop. please.", "i'll be back", "i'm always in the corners"};
        for (int i = 0; i < lines.length; i++) {
            final String line = lines[i];
            final int fi = i;
            Dreams.later(server, 20L + i * 34L, () -> {
                say(server, Lore.garble(line, server.getOverworld().random, 10 + fi * 12)); // текст всё сильнее дребезжит
                if (fi == 3) {
                    for (ServerPlayerEntity pp : new ArrayList<>(server.getOverworld().getPlayers()))
                        ServerPlayNetworking.send(pp, new ScarePayload(110, 11)); // имя Глича стирается на экране
                }
                for (ServerPlayerEntity p : new ArrayList<>(server.getOverworld().getPlayers())) {
                    lightning(server.getOverworld(), p);
                    ServerPlayNetworking.send(p, new ScarePayload(30, 5));
                }
            });
        }
    }

    /** Глич навсегда изгнан из мира. Вызывается ритуалом или командой /glitch banish. */
    public static void banish(MinecraftServer server) {
        GlitchState st = GlitchState.get(server);
        st.banished = true;
        st.markDirty();
        Infection.active = false;
        ChunkEraser.clear();
        clearStabilityBar();
        vanishAllGlitches(server);
        ServerWorld ow = server.getOverworld();
        ow.setWeather(0, 0, false, false);                      // гроза прекращается
        ow.setTimeOfDay((ow.getTimeOfDay() / GlitchState.DAY) * GlitchState.DAY + 23000); // рассвет
        for (ServerPlayerEntity p : ow.getPlayers()) {
            ServerPlayNetworking.send(p, new ScarePayload(60, 3));
            ServerPlayNetworking.send(p, new ScarePayload(100, 11));
            title(p, "§aGLITCH BANISHED", "§7The world is stable again... for now.");
            Achievements.grant(p, "reality_restored", "banished");
        }
        server.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(true, server);
        for (int i = 0; i < 6; i++) {
            final int fi = i;
            Dreams.later(server, 8L * i, () -> {
                for (ServerPlayerEntity pp : new ArrayList<>(ow.getPlayers())) strike(ow, pp.getX() + (fi * 7 - 15), pp.getZ() + (15 - fi * 5), true);
            });
        }
        server.getPlayerManager().broadcast(Text.literal("Gl█tch l▒ft th█ g▒me").formatted(Formatting.YELLOW), false);
        Dreams.later(server, 30, () -> server.getPlayerManager().broadcast(Text.literal("Glitch left the game").formatted(Formatting.YELLOW), false));
    }

    public static void title(ServerPlayerEntity p, String title, String subtitle) {
        p.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 100, 30));
        p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(subtitle)));
        p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(title)));
    }
}
