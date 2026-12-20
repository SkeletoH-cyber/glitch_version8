package com.ruslan.glitch.world;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/** Заражает деревья и землю в только что созданных чанках (после того как Глич зашёл в мир). */
public class GlitchInfectionFeature extends Feature<DefaultFeatureConfig> {
    public GlitchInfectionFeature() {
        super(DefaultFeatureConfig.CODEC);
    }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
        if (!Infection.active) return false;
        StructureWorldAccess w = context.getWorld();
        BlockPos o = context.getOrigin();
        Random r = context.getRandom();
        double dist = Math.sqrt((double) o.getX() * o.getX() + (double) o.getZ() * o.getZ());
        int chance = dist < 80 ? 0 : 18; // процентов на чанк: ошибки редкие, зато встречаются по всему новому миру
        if (chance == 0 || r.nextInt(100) >= chance) return false;
        int n = 1;
        for (int i = 0; i < n; i++) {
            Infection.infectColumn(w, o.getX() + r.nextInt(17) - 8, o.getZ() + r.nextInt(17) - 8, r);
        }
        return true;
    }
}
