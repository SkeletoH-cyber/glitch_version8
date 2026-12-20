package com.ruslan.glitch.network;

import com.ruslan.glitch.GlitchMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Сервер -> клиент: текст над хотбаром (с переносом строк): строка на английском и, при желании, под ней на русском. */
public record HudTextPayload(String eng, String rus, int ticks) implements CustomPayload {
    public static final CustomPayload.Id<HudTextPayload> ID = new CustomPayload.Id<>(GlitchMod.id("hud_text"));
    public static final PacketCodec<RegistryByteBuf, HudTextPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.STRING, HudTextPayload::eng,
            PacketCodecs.STRING, HudTextPayload::rus,
            PacketCodecs.VAR_INT, HudTextPayload::ticks,
            HudTextPayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
