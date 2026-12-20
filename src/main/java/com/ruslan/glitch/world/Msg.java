package com.ruslan.glitch.world;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Надписи над хотбаром, которые висят дольше обычного (повторно показываются раз в секунду). */
public final class Msg {
    private static final class Pending {
        String text;
        long until;
        long next;
    }

    private static final Map<UUID, Pending> map = new HashMap<>();

    private Msg() {}

    public static void bar(ServerPlayerEntity p, String text) {
        bar(p, text, 7);
    }

    public static void bar(ServerPlayerEntity p, String text, int seconds) {
        p.sendMessage(Text.literal(text), true);
        MinecraftServer s = p.getServer();
        if (s == null) return;
        long now = s.getOverworld().getTime();
        Pending pd = new Pending();
        pd.text = text;
        pd.until = now + seconds * 20L;
        pd.next = now + 20;
        map.put(p.getUuid(), pd);
    }

    /** Текст над хотбаром с переносом строк: [Eng] сверху, [Rus] снизу (rus можно оставить пустым). */
    public static void line(ServerPlayerEntity p, String eng, String rus, int ticks) {
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,
                new com.ruslan.glitch.network.HudTextPayload(eng, rus == null ? "" : rus, ticks));
    }

    public static void tick(MinecraftServer server) {
        if (map.isEmpty()) return;
        long now = server.getOverworld().getTime();
        Iterator<Map.Entry<UUID, Pending>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Pending> e = it.next();
            Pending pd = e.getValue();
            if (now >= pd.until) {
                it.remove();
                continue;
            }
            if (now >= pd.next) {
                pd.next = now + 20;
                ServerPlayerEntity p = server.getPlayerManager().getPlayer(e.getKey());
                if (p != null) p.sendMessage(Text.literal(pd.text), true);
                else it.remove();
            }
        }
    }

    public static void clear() {
        map.clear();
    }
}
