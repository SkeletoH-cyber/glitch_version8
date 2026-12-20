package com.ruslan.glitch.world;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/**
 * Мелкие "шрамы" Глича, которые генерируются вместе с миром.
 * Возле спавна их нет совсем, дальше они встречаются всё чаще: мир будто уже заражён.
 */
public class GlitchScarFeature extends Feature<DefaultFeatureConfig> {
    public GlitchScarFeature() {
        super(DefaultFeatureConfig.CODEC);
    }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
        if (!Infection.active) return false; // до захода Глича мир чист
        StructureWorldAccess w = context.getWorld();
        BlockPos o = context.getOrigin();
        Random r = context.getRandom();

        double dist = Math.sqrt((double) o.getX() * o.getX() + (double) o.getZ() * o.getZ());
        if (dist < 150) return false; // возле спавна ничего нет

        BlockState below = w.getBlockState(o.down());
        if (below.isAir() || !below.getFluidState().isEmpty()) return false; // не в воде и не в воздухе

        String name;
        if (Structures.regionAllows(o, 8, 1) && r.nextInt(100) < (dist < 500 ? 20 : 35)) {
            // недостроенные дома и средние постройки: не чаще одной на регион 128x128 блоков
            name = Structures.MEDIUM_NAMES[r.nextInt(Structures.MEDIUM_NAMES.length)];
        } else if (Structures.regionAllows(o, 4, 0) && r.nextInt(100) < 45) {
            name = Structures.SMALL_NAMES[r.nextInt(Structures.SMALL_NAMES.length)];
        } else {
            return false;
        }
        return Structures.placeRaw(w, o, name, r);
    }
}
