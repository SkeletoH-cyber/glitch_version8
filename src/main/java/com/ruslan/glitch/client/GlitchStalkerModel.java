package com.ruslan.glitch.client;

import com.ruslan.glitch.GlitchMod;
import com.ruslan.glitch.entity.GlitchStalkerEntity;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.math.MathHelper;

/** Stalker: застывшая поза с вытянутыми руками и склонённой головой, пока на него смотрят; на ходу руки болтаются. */
public class GlitchStalkerModel extends BipedEntityModel<GlitchStalkerEntity> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(GlitchMod.id("glitch_stalker"), "main");

    public GlitchStalkerModel(ModelPart root) {
        super(root);
    }

    public static TexturedModelData getTexturedModelData() {
        return TexturedModelData.of(BipedEntityModel.getModelData(Dilation.NONE, 0.0f), 64, 32);
    }

    @Override
    public void setAngles(GlitchStalkerEntity entity, float limbAngle, float limbDistance, float animationProgress,
                          float headYaw, float headPitch) {
        super.setAngles(entity, limbAngle, limbDistance, animationProgress, headYaw, headPitch);
        if (entity.isFrozen()) {
            this.rightArm.pitch = -1.5f;
            this.leftArm.pitch = -1.45f;
            this.rightArm.roll = 0.05f;
            this.leftArm.roll = -0.05f;
            this.head.roll = 0.38f;
            this.head.pitch = 0.12f;
            this.rightLeg.pitch = 0f;
            this.leftLeg.pitch = 0f;
        } else {
            this.head.roll = 0.25f * MathHelper.sin(animationProgress * 0.05f);
            this.head.pitch = 0.2f;
            this.rightArm.pitch = 0.2f + 0.9f * MathHelper.sin(limbAngle * 0.8f) * limbDistance;
            this.leftArm.pitch = 0.2f - 0.9f * MathHelper.sin(limbAngle * 0.8f) * limbDistance;
            this.rightArm.roll = 0.15f;
            this.leftArm.roll = -0.15f;
        }
    }
}
