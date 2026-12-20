package com.ruslan.glitch;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/** Собственные звуки мода (файлы в assets/glitchmod/sounds, описание в sounds.json). */
public final class ModSounds {
    public static final SoundEvent AMBIENT_STATIC = reg("ambient.static");
    public static final SoundEvent AMBIENT_BUZZ = reg("ambient.buzz");
    public static final SoundEvent AMBIENT_STUTTER = reg("ambient.stutter");
    public static final SoundEvent AMBIENT_DATA = reg("ambient.data");
    public static final SoundEvent AMBIENT_DRONE = reg("ambient.drone");
    public static final SoundEvent AMBIENT_WHISPER = reg("ambient.whisper");
    public static final SoundEvent AMBIENT_TEAR = reg("ambient.tear");
    public static final SoundEvent AMBIENT_HEART = reg("ambient.heart");
    public static final SoundEvent AMBIENT_POP = reg("ambient.pop");
    public static final SoundEvent SCARE_HIT = reg("scare.hit");
    public static final SoundEvent SCARE_SCREAM = reg("scare.scream");
    public static final SoundEvent SCARE_FLASH = reg("scare.flash");
    public static final SoundEvent SCARE_FINAL = reg("scare.final");
    public static final SoundEvent VOICE = reg("voice");
    public static final SoundEvent SIREN = reg("siren");
    public static final SoundEvent ENTITY_AMBIENT = reg("entity.ambient");
    public static final SoundEvent ENTITY_HURT = reg("entity.hurt");
    public static final SoundEvent ENTITY_TELEPORT = reg("entity.teleport");
    public static final SoundEvent MINION_HURT = reg("minion.hurt");

    public static final SoundEvent MUSIC_DARK_1 = reg("music.dark_1");
    public static final SoundEvent MUSIC_DARK_2 = reg("music.dark_2");
    public static final SoundEvent MUSIC_DARK_3 = reg("music.dark_3");
    public static final SoundEvent RECORD_TAPE_1 = reg("record.tape_1");
    public static final SoundEvent RECORD_TAPE_2 = reg("record.tape_2");
    public static final SoundEvent RECORD_TAPE_3 = reg("record.tape_3");
    public static final SoundEvent RECORD_TAPE_4 = reg("record.tape_4");

    /** Тёмная фоновая музыка (проигрывается после захода Глича). */
    public static final SoundEvent[] MUSIC = {MUSIC_DARK_1, MUSIC_DARK_2, MUSIC_DARK_3};

    /** Тихие атмосферные звуки для случайных событий. */
    public static final SoundEvent[] AMBIENT_POOL = {
            AMBIENT_STATIC, AMBIENT_BUZZ, AMBIENT_STUTTER, AMBIENT_DATA, AMBIENT_DRONE,
            AMBIENT_WHISPER, AMBIENT_TEAR, AMBIENT_HEART, AMBIENT_POP
    };

    private ModSounds() {}

    private static SoundEvent reg(String path) {
        Identifier id = GlitchMod.id(path);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    /** Вызов нужен, чтобы класс загрузился и звуки зарегистрировались. */
    public static void register() {
    }
}
