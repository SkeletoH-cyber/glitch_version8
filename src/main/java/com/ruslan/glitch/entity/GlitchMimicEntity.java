package com.ruslan.glitch.entity;

import com.ruslan.glitch.ModSounds;
import com.ruslan.glitch.network.ScarePayload;
import com.ruslan.glitch.world.GlitchDirector;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.World;

/**
 * Glitch Mimic: притворяется сундуком. Лежит неподвижно, пока рядом никого нет, а когда игрок подходит ближе
 * четырёх блоков, раскрывает пасть с зубами, прыгает и кусает.
 */
public class GlitchMimicEntity extends HostileEntity {
    private static final TrackedData<Boolean> AWAKE = DataTracker.registerData(GlitchMimicEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    public GlitchMimicEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 8;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 34.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.32)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.6);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(AWAKE, false);
    }

    public boolean isAwake() {
        return this.dataTracker.get(AWAKE);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new LeapAtTargetGoal(this, 0.5f));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.0, true));
        this.goalSelector.add(3, new WanderAroundFarGoal(this, 0.5));
        this.targetSelector.add(1, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    private void wake(ServerWorld sw, ServerPlayerEntity cause) {
        if (this.isAwake()) return;
        this.dataTracker.set(AWAKE, true);
        this.setAiDisabled(false);
        GlitchDirector.puff(sw, this.getX(), this.getY() + 0.5, this.getZ());
        sw.playSound(null, this.getBlockPos(), ModSounds.ENTITY_HURT, SoundCategory.HOSTILE, 1.0f, 0.5f);
        if (cause != null) {
            this.setTarget(cause);
            ServerPlayNetworking.send(cause, new ScarePayload(12, 3));
        }
    }

    @Override
    public void tick() {
        super.tick();
        World w = this.getWorld();
        if (w.isClient || !(w instanceof ServerWorld sw)) return;
        if (!this.isAwake()) {
            this.setAiDisabled(true);
            PlayerEntity near = sw.getClosestPlayer(this, 3.8);
            if (near instanceof ServerPlayerEntity sp && !sp.isSpectator() && !sp.isCreative()) wake(sw, sp);
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        boolean result = super.damage(source, amount);
        if (result && !this.getWorld().isClient && this.getWorld() instanceof ServerWorld sw) {
            wake(sw, source.getAttacker() instanceof ServerPlayerEntity sp ? sp : null);
        }
        return result;
    }

    @Override
    public boolean isPushable() {
        return this.isAwake();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return this.isAwake() ? ModSounds.ENTITY_AMBIENT : null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.ENTITY_HURT;
    }
}
