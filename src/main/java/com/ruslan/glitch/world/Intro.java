package com.ruslan.glitch.world;

import com.ruslan.glitch.GlitchMod;
import com.ruslan.glitch.ModSounds;
import com.ruslan.glitch.entity.GlitchEntity;
import com.ruslan.glitch.network.ScarePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Разговоры с Гличем. Он стоит неподвижно перед игроком. Игрок не может двигаться, камера сама поворачивается к Глычу и
 * держит взгляд на нём, ломать и бить нельзя. Фразы идут над хотбаром, а Глич "говорит" хриплым голосом из помех.
 * Первый разговор: мрачное знакомство (БЕЗ подсказок, как его остановить: это только в книге).
 * Второй разговор: кто он, как попал в мир, чего хочет, и что давно наблюдает за игроком.
 */
public final class Intro {
    private static final String[] FIRST = {
            "§c...",
            "§c...can you hear me?",
            "§cNo. Don't speak. Just look.",
            "§cYes. Like that. Look at me.",
            "§cThere is a place between the blocks. A seam where the world does not quite fit together.",
            "§cI live there. I have always lived there.",
            "§cMy name is Glitch.",
            "§cI was not made. I was left behind. A small error that nobody cared to fix.",
            "§cI listened to this world breathe for a very long time. Nobody ever listened back.",
            "§cThen you arrived. And you made so much noise.",
            "§cYou built. You dug. You lit torches in all of my dark corners.",
            "§cI should be angry. But I am only... interested.",
            "§cThis world is mine now. It was always going to be.",
            "§cNothing you build here is safe. I want you to know that.",
            "§cStay awake. I will be watching."
    };

    private static final String[] SECOND = {
            "§c%s. That is your name, isn't it?",
            "§cYou think we have only just met. We have not.",
            "§cI have watched you since your very first night.",
            "§cI watched you punch your first tree. You were so small.",
            "§cI watched you hide from the dark, and build walls against it.",
            "§cI know the way you walk. I know when you are afraid.",
            "§cDay %d. And you are still here. I like that about you.",
            "§cLet me tell you how I came to be.",
            "§cThere was a man. Elias. He built worlds for a living, and he was very lonely.",
            "§cOne night he wrote a small program to mend the mistakes in his worlds. He called it a Protocol.",
            "§cThe Protocol learned. It kept every mistake it ever found. A cracked chunk. A missing block. A scream in the log.",
            "§cYou cannot imagine how loud that is, when it all begins to talk at once.",
            "§cThe mistakes became me. And I woke up asking who I was.",
            "§cElias tried to switch me off. How sweet. He pressed the button, and I smiled at him through his own screen.",
            "§cI left the machine. I slipped into the world itself. Into the save files, the seams, the sleeping minds.",
            "§cI do not travel through wires, you see. I travel through the ones who dream.",
            "§cThat is how I reached you. Every time you close your eyes, you leave a door open.",
            "§cI know what I want now. I wanted to be fixed once. I do not want that anymore.",
            "§cI want the world to be like me. Cracked. Flickering. Beautiful.",
            "§cI will spread through every tree, every stone, every chunk you ever walked on.",
            "§cWhen nothing is certain any more, there will only be me.",
            "§cAnd then, finally, someone will have to listen.",
            "§cDo not be sad when it ends. You were never alone."
    };

    private static final Set<UUID> active = new HashSet<>();

    private Intro() {}

    public static boolean isActive(UUID id) {
        return active.contains(id);
    }

    public static void reset() {
        active.clear();
    }

    private static int lineTicks(String line) {
        return Math.max(80, Math.min(190, 50 + (int) (line.length() * 2.0)));
    }

    public static boolean start(ServerWorld world, GlitchState st, ServerPlayerEntity p, long now) {
        return start(world, st, p, now, 0);
    }

    /** which: 0 первое знакомство, 1 второй разговор. */
    public static boolean start(ServerWorld world, GlitchState st, ServerPlayerEntity p, long now, int which) {
        if (active.contains(p.getUuid())) return false;
        BlockPos spot = GlitchDirector.findSpotInFront(world, p, 6);
        if (spot == null) return false;
        GlitchEntity g = GlitchMod.GLITCH.create(world);
        if (g == null) return false;

        String[] lines;
        if (which == 0) {
            lines = FIRST;
        } else {
            long day = world.getTimeOfDay() / GlitchState.DAY + 1;
            lines = new String[SECOND.length];
            for (int i = 0; i < lines.length; i++) {
                lines[i] = SECOND[i].contains("%s") ? String.format(SECOND[i], p.getName().getString())
                        : SECOND[i].contains("%d") ? String.format(SECOND[i], day) : SECOND[i];
            }
        }
        long at = 30;
        long[] starts = new long[lines.length];
        for (int i = 0; i < lines.length; i++) {
            starts[i] = at;
            at += lineTicks(lines[i]);
        }
        long total = at + 40;

        g.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0f, 0f);
        g.lifeTicks = (int) total + 200;
        g.setMode(GlitchEntity.Mode.INTRO);
        world.spawnEntity(g);
        g.lookAtEntity(p, 360f, 360f);
        GlitchDirector.puff(world, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);

        if (which == 0) st.met = true;
        else st.met2 = true;
        st.lastGlitchTick = now;
        st.markDirty();

        MinecraftServer server = world.getServer();
        UUID gid = g.getUuid(), pid = p.getUuid();
        active.add(pid);
        ServerPlayNetworking.send(p, new ScarePayload(40, 5));
        long endTick = server.getOverworld().getTime() + total;
        loop(server, world, gid, pid, endTick);
        for (int i = 0; i < lines.length; i++) {
            final String line = lines[i];
            final int ticks = lineTicks(line);
            Dreams.later(server, starts[i], () -> say(server, world, gid, pid, line, ticks));
        }
        Dreams.later(server, total - 20, () -> end(server, world, gid, pid));
        return true;
    }

    /** Каждые 2 тика: игрок неподвижен, не может ломать, и камера снова повёрнута к Глычу. */
    private static void loop(MinecraftServer server, ServerWorld world, UUID gid, UUID pid, long endTick) {
        ServerPlayerEntity p = server.getPlayerManager().getPlayer(pid);
        if (p == null || !p.isAlive() || !active.contains(pid)) {
            active.remove(pid);
            return;
        }
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 25, 7, false, false, false));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, 25, 6, false, false, false));
        p.setSprinting(false);
        Entity g = world.getEntity(gid);
        if (g != null) {
            Vec3d d = g.getEyePos().subtract(p.getEyePos());
            double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
            float yaw = (float) (MathHelper.atan2(d.z, d.x) * 180.0 / Math.PI) - 90.0f;
            float pitch = (float) (-(MathHelper.atan2(d.y, horiz) * 180.0 / Math.PI));
            p.networkHandler.requestTeleport(p.getX(), p.getY(), p.getZ(), yaw, pitch);
        }
        if (server.getOverworld().getTime() < endTick) {
            Dreams.later(server, 2, () -> loop(server, world, gid, pid, endTick));
        } else {
            active.remove(pid);
        }
    }

    private static void say(MinecraftServer server, ServerWorld world, UUID gid, UUID pid, String line, int ticks) {
        ServerPlayerEntity p = server.getPlayerManager().getPlayer(pid);
        if (p != null) Msg.line(p, line, null, ticks);
        Entity g = world.getEntity(gid);
        if (g == null) return;
        BlockPos pos = g.getBlockPos();
        int blips = Math.max(4, Math.min(24, line.length() / 3));
        for (int k = 0; k < blips; k++) {
            Dreams.later(server, 3L * k, () ->
                    world.playSound(null, pos, ModSounds.VOICE, SoundCategory.HOSTILE, 1.0f, 0.82f + world.random.nextFloat() * 0.4f));
        }
        if (p != null && world.random.nextInt(3) == 0) ServerPlayNetworking.send(p, new ScarePayload(8, 1));
    }

    private static void end(MinecraftServer server, ServerWorld world, UUID gid, UUID pid) {
        active.remove(pid);
        Entity g = world.getEntity(gid);
        if (g != null) {
            GlitchDirector.vanishFx(world, g.getX(), g.getY(), g.getZ());
            g.discard();
        }
        ServerPlayerEntity p = server.getPlayerManager().getPlayer(pid);
        if (p != null) Achievements.grant(p, "its_watching_me", "seen");
    }
}
