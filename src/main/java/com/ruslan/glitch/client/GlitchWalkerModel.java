package com.ruslan.glitch.client;

import com.google.common.collect.Iterables;
import com.ruslan.glitch.GlitchMod;
import com.ruslan.glitch.entity.GlitchWalkerEntity;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.math.MathHelper;

import java.util.Arrays;

/** Человекоподобное тело с шестью лишними "ветками"-конечностями, которые колышутся. */
public class GlitchWalkerModel extends BipedEntityModel<GlitchWalkerEntity> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(GlitchMod.id("glitch_walker"), "main");
    private static final int BRANCHES = 6;

    private final ModelPart[] branches = new ModelPart[BRANCHES];
    private final float[] baseRoll = new float[BRANCHES];
    private final float[] basePitch = new float[BRANCHES];

    public GlitchWalkerModel(ModelPart root) {
        super(root);
        for (int i = 0; i < BRANCHES; i++) {
            branches[i] = root.getChild("branch" + i);
            baseRoll[i] = branches[i].roll;
            basePitch[i] = branches[i].pitch;
        }
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = BipedEntityModel.getModelData(Dilation.NONE, 0.0f);
        ModelPartData root = data.getRoot();
        for (int i = 0; i < BRANCHES; i++) {
            float side = i % 2 == 0 ? -1f : 1f;
            int level = i / 2;
            ModelPartData branch = root.addChild("branch" + i,
                    ModelPartBuilder.create().uv(0, 0).cuboid(-1.0f, 0.0f, -1.0f, 2.0f, 13.0f, 2.0f),
                    ModelTransform.of(side * 4.0f, 2.0f + level * 3.0f, 0.0f, -0.5f + 0.35f * level, 0.0f, side * (1.2f + 0.25f * level)));
            branch.addChild("tip",
                    ModelPartBuilder.create().uv(8, 0).cuboid(-1.0f, 0.0f, -1.0f, 2.0f, 11.0f, 2.0f),
                    ModelTransform.of(0.0f, 13.0f, 0.0f, -0.6f, 0.0f, side * -0.5f));
        }
        return TexturedModelData.of(data, 64, 64);
    }

    @Override
    protected Iterable<ModelPart> getBodyParts() {
        return Iterables.concat(super.getBodyParts(), Arrays.asList(branches));
    }

    @Override
    public void setAngles(GlitchWalkerEntity entity, float limbAngle, float limbDistance, float animationProgress,
                          float headYaw, float headPitch) {
        super.setAngles(entity, limbAngle, limbDistance, animationProgress, headYaw, headPitch);
        float move = Math.min(1f, limbDistance * 2f);                       // в движении конечности машут сильнее
        float twitch = ((entity.age / 7) % 6 == 0) ? 1f : 0f;                // короткие "глитч-подёргивания"
        for (int i = 0; i < BRANCHES; i++) {
            float sign = i % 2 == 0 ? 1f : -1f;
            float phase = animationProgress * (0.15f + 0.1f * move) + i * 1.3f;
            branches[i].roll = baseRoll[i] + (0.18f + 0.45f * move) * MathHelper.sin(phase) + twitch * 0.5f * sign;
            branches[i].pitch = basePitch[i] + (0.12f + 0.3f * move) * MathHelper.cos(phase * 0.8f) + twitch * 0.3f;
            branches[i].getChild("tip").pitch = -0.6f + 0.5f * MathHelper.sin(phase * 1.7f);
        }
        this.head.yaw += twitch * 0.5f * MathHelper.sin(animationProgress);
        this.head.roll = 0.12f * MathHelper.sin(animationProgress * 0.07f) * (1f + twitch);
        this.body.roll = 0.06f * MathHelper.sin(animationProgress * 0.1f);
    }
}
