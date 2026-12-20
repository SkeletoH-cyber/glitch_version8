package com.ruslan.glitch.world;

import com.ruslan.glitch.GlitchMod;
import com.ruslan.glitch.entity.GlitchEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Таблица из 11 миров Глича (порядок = порядок посещения). Измерения лежат в data/glitchmod/dimension/loc_01..loc_11.json.
 * glitch == null: Глича нет. minions == 0: только сам Глич.
 * seconds: минимальная длительность визита (к ней добавляются случайные 0-40 секунд, итого около 2 минут).
 * area: радиус, в котором появляются приспешники. special "chase": Глич появляется сзади через 40 блоков пути.
 */
public final class Locations {
    public record Loc(String id, String name, String subtitle, int minions, GlitchEntity.Mode glitch,
                      Vec3d spawn, int seconds, int area, String special) {}

    private static Vec3d at(double x, double z) {
        return new Vec3d(x, 63, z);
    }

    public static final Loc[] ALL = {
            new Loc("loc_01", "The Static Plains", "Everything flickers here.", 20, null, at(0.5, 0.5), 100, 130, ""),
            new Loc("loc_02", "The Mirror Hall", "Someone is standing very far away.", 0, GlitchEntity.Mode.WATCH, at(0.5, 0.5), 100, 100, ""),
            new Loc("loc_03", "The Hollow City", "Nobody is home.", 14, null, at(0.5, 0.5), 100, 110, ""),
            new Loc("loc_04", "The Torchlit Corridor", "Keep walking. Don't look back.", 0, null, at(0.5, 0.5), 100, 20, "chase"),
            new Loc("loc_05", "The Red Wasteland", "The crosses are watching.", 22, null, at(0.5, 0.5), 100, 120, ""),
            new Loc("loc_06", "The Floating Platforms", "Don't look down.", 0, GlitchEntity.Mode.WATCH, at(0.5, 0.5), 100, 20, ""),
            new Loc("loc_07", "The Pixel Canyon", "It will only need one hit.", 0, GlitchEntity.Mode.STRIKE, at(0.5, 0.5), 100, 120, ""),
            new Loc("loc_08", "The Endless Library", "Quiet. Please.", 12, GlitchEntity.Mode.WATCH, at(0.5, 0.5), 100, 52, ""),
            new Loc("loc_09", "The Black Garden", "Nothing grows here. Everything stares.", 24, GlitchEntity.Mode.STRIKE, at(0.5, 0.5), 100, 120, ""),
            new Loc("loc_10", "The Endless Corridor", "It's coming.", 0, GlitchEntity.Mode.HUNT, at(0.5, 0.5), 100, 20, ""),
            new Loc("loc_11", "The Core", "This is where it lives.", 0, GlitchEntity.Mode.HUNT, at(0.5, -285.5), 130, 20, "")
    };

    public static final int COUNT = ALL.length;

    private Locations() {}

    public static Loc get(int i) {
        return ALL[i];
    }

    public static RegistryKey<World> worldKey(int i) {
        return RegistryKey.of(RegistryKeys.WORLD, GlitchMod.id(ALL[i].id()));
    }
}
