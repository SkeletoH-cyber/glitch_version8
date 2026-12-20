package com.ruslan.glitch.client;

import com.ruslan.glitch.GlitchMod;
import com.ruslan.glitch.entity.GlitchCrawlerEntity;
import com.ruslan.glitch.entity.GlitchMimicEntity;
import com.ruslan.glitch.entity.GlitchStalkerEntity;
import com.ruslan.glitch.entity.GlitchWalkerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import java.util.Random;

/** Рендеры новых существ: Walker (три "шашечных" скина) и Crawler. */
public final class GlitchCreatureRenderers {
    private GlitchCreatureRenderers() {}

    public static class Walker extends MobEntityRenderer<GlitchWalkerEntity, GlitchWalkerModel> {
        private static final Identifier[] TEXTURES = {
                GlitchMod.id("textures/entity/glitch_walker_0.png"),
                GlitchMod.id("textures/entity/glitch_walker_1.png"),
                GlitchMod.id("textures/entity/glitch_walker_2.png")
        };

        public Walker(EntityRendererFactory.Context ctx) {
            super(ctx, new GlitchWalkerModel(ctx.getPart(GlitchWalkerModel.LAYER)), 0.6f);
        }

        @Override
        public Identifier getTexture(GlitchWalkerEntity entity) {
            return TEXTURES[Math.floorMod(entity.getId(), TEXTURES.length)];
        }

        @Override
        protected void scale(GlitchWalkerEntity entity, MatrixStack matrices, float amount) {
            matrices.scale(1.1f, 1.4f, 1.1f);
        }

        @Override
        public void render(GlitchWalkerEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                           VertexConsumerProvider vertexConsumers, int light) {
            Random r = new Random(entity.age / 3L * 17L + entity.getId());
            if (r.nextInt(100) < 18) matrices.translate((r.nextDouble() - 0.5) * 0.2, 0, (r.nextDouble() - 0.5) * 0.2);
            super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
        }
    }

    public static class Crawler extends MobEntityRenderer<GlitchCrawlerEntity, GlitchCrawlerModel> {
        private static final Identifier TEXTURE = GlitchMod.id("textures/entity/glitch_crawler.png");

        public Crawler(EntityRendererFactory.Context ctx) {
            super(ctx, new GlitchCrawlerModel(ctx.getPart(GlitchCrawlerModel.LAYER)), 0.8f);
        }

        @Override
        public Identifier getTexture(GlitchCrawlerEntity entity) {
            return TEXTURE;
        }

        @Override
        protected void scale(GlitchCrawlerEntity entity, MatrixStack matrices, float amount) {
            matrices.scale(1.15f, 1.15f, 1.15f);
        }
    }

    public static class Stalker extends MobEntityRenderer<GlitchStalkerEntity, GlitchStalkerModel> {
        private static final Identifier TEXTURE = GlitchMod.id("textures/entity/glitch_stalker.png");

        public Stalker(EntityRendererFactory.Context ctx) {
            super(ctx, new GlitchStalkerModel(ctx.getPart(GlitchStalkerModel.LAYER)), 0.4f);
        }

        @Override
        public Identifier getTexture(GlitchStalkerEntity entity) {
            return TEXTURE;
        }

        @Override
        protected void scale(GlitchStalkerEntity entity, MatrixStack matrices, float amount) {
            matrices.scale(0.9f, 1.22f, 0.9f);
        }
    }

    public static class Mimic extends MobEntityRenderer<GlitchMimicEntity, GlitchMimicModel> {
        private static final Identifier TEXTURE = GlitchMod.id("textures/entity/glitch_mimic.png");

        public Mimic(EntityRendererFactory.Context ctx) {
            super(ctx, new GlitchMimicModel(ctx.getPart(GlitchMimicModel.LAYER)), 0.5f);
        }

        @Override
        public Identifier getTexture(GlitchMimicEntity entity) {
            return TEXTURE;
        }
    }
}
