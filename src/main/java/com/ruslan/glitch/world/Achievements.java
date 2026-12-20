package com.ruslan.glitch.world;

import com.ruslan.glitch.GlitchMod;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/** Выдача достижений мода (описаны в data/glitchmod/advancement). */
public final class Achievements {
    private Achievements() {}

    public static void grant(ServerPlayerEntity p, String path, String criterion) {
        MinecraftServer s = p.getServer();
        if (s == null) return;
        AdvancementEntry adv = s.getAdvancementLoader().get(GlitchMod.id(path));
        if (adv == null) return;
        p.getAdvancementTracker().grantCriterion(adv, criterion);
    }
}
