package com.ruslan.glitch.client;

import com.ruslan.glitch.GlitchMod;
import com.ruslan.glitch.entity.GlitchMimicEntity;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.util.math.MathHelper;

/** Mimic: сундук с крышкой на петле. Спит с закрытой крышкой, проснувшись, раскрывает зубастую пасть и "жуёт". */
public class GlitchMimicModel extends SinglePartEntityModel<GlitchMimicEntity> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(GlitchMod.id("glitch_mimic"), "main");
    private final ModelPart root;
    private final ModelPart lid;

    public GlitchMimicModel(ModelPart root) {
        this.root = root;
        this.lid = root.getChild("lid");
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();
        root.addChild("base", ModelPartBuilder.create().uv(0, 19).cuboid(-7.0f, 14.0f, -7.0f, 14.0f, 10.0f, 14.0f)
                        .uv(0, 45).cuboid(-6.0f, 12.0f, -7.0f, 2.0f, 2.0f, 1.0f)
                        .cuboid(-2.0f, 12.0f, -7.0f, 2.0f, 2.0f, 1.0f)
                        .cuboid(2.0f, 12.0f, -7.0f, 2.0f, 2.0f, 1.0f)
                        .uv(8, 45).cuboid(-3.0f, 13.5f, -3.0f, 6.0f, 0.5f, 8.0f),
                ModelTransform.NONE);
        ModelPartData lid = root.addChild("lid", ModelPartBuilder.create().uv(0, 0).cuboid(-7.0f, -5.0f, -14.0f, 14.0f, 5.0f, 14.0f),
                ModelTransform.pivot(0.0f, 14.0f, 7.0f));
        lid.addChild("teeth", ModelPartBuilder.create().uv(0, 45).cuboid(-6.0f, 0.0f, -14.0f, 2.0f, 2.0f, 1.0f)
                        .cuboid(-2.0f, 0.0f, -14.0f, 2.0f, 2.0f, 1.0f)
                        .cuboid(2.0f, 0.0f, -14.0f, 2.0f, 2.0f, 1.0f),
                ModelTransform.NONE);
        return TexturedModelData.of(data, 64, 64);
    }

    @Override
    public ModelPart getPart() {
        return root;
    }

    @Override
    public void setAngles(GlitchMimicEntity entity, float limbAngle, float limbDistance, float animationProgress,
                          float headYaw, float headPitch) {
        this.lid.pitch = entity.isAwake()
                ? -0.55f - 0.45f * (0.5f + 0.5f * MathHelper.sin(animationProgress * 0.9f))
                : -0.03f * MathHelper.sin(animationProgress * 0.1f);
    }
}
