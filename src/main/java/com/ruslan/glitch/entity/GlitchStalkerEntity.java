package com.ruslan.glitch.entity;

import com.ruslan.glitch.ModSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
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
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Glitch Stalker: высокое бледное существо с застывшей улыбкой. Пока на него смотрят, он стоит неподвижно
 * и не может нападать. Стоит отвернуться, он стремительно подбирается ближе.
 */
public class GlitchStalkerEntity extends HostileEntity {
    private static final TrackedData<Boolean> FROZEN = DataTracker.registerData(GlitchStalkerEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private int whisperCooldown = 100;

    public GlitchStalkerEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 10;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 36.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.46)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 40.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.5);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(FROZEN, false);
    }

    public boolean isFrozen() {
        return this.dataTracker.get(FROZEN);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new MeleeAttackGoal(this, 1.2, false));
        this.goalSelector.add(2, new WanderAroundFarGoal(this, 0.7));
        this.goalSelector.add(3, new LookAtEntityGoal(this, PlayerEntity.class, 20.0f));
        this.targetSelector.add(1, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        World w = this.getWorld();
        if (w.isClient || !(w instanceof ServerWorld sw)) return;
        boolean seen = false;
        for (ServerPlayerEntity p : sw.getPlayers()) {
            if (p.isSpectator() || !p.isAlive() || this.squaredDistanceTo(p) > 52.0 * 52.0) continue;
            Vec3d look = p.getRotationVec(1.0f).normalize();
            Vec3d to = this.getEyePos().subtract(p.getEyePos());
            double len = to.length();
            if (len < 0.01) continue;
            if (look.dotProduct(to.multiply(1.0 / len)) > 0.55 && p.canSee(this)) {
                seen = true;
                break;
            }
        }
        if (seen != this.isFrozen()) this.dataTracker.set(FROZEN, seen);
        this.setAiDisabled(seen);
        if (seen) {
            this.getNavigation().stop();
            this.setVelocity(0.0, Math.min(0.0, this.getVelocity().y), 0.0);
        } else if (--whisperCooldown <= 0 && this.getTarget() != null && this.squaredDistanceTo(this.getTarget()) < 18.0 * 18.0) {
            whisperCooldown = 90 + this.random.nextInt(120);
            sw.playSound(null, this.getBlockPos(), ModSounds.ENTITY_AMBIENT, SoundCategory.HOSTILE, 0.6f, 0.5f + this.random.nextFloat() * 0.2f);
        }
    }

    @Override
    protected float getSoundVolume() {
        return 0.4f;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.ENTITY_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.ENTITY_HURT;
    }
}
