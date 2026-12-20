package com.ruslan.glitch.entity;

import com.ruslan.glitch.ModSounds;
import com.ruslan.glitch.world.GlitchDirector;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/** Glitch Walker: высокое существо с лишними конечностями. Умеет "прыгать" к цели, как сам Глич. */
public class GlitchWalkerEntity extends HostileEntity {
    private int hopCooldown = 120;

    public GlitchWalkerEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 8;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.4);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new MeleeAttackGoal(this, 1.1, false));
        this.goalSelector.add(2, new WanderAroundFarGoal(this, 0.8));
        this.goalSelector.add(3, new LookAtEntityGoal(this, PlayerEntity.class, 16.0f));
        this.targetSelector.add(1, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        World w = this.getWorld();
        if (w.isClient) {
            if (this.random.nextInt(5) == 0) {
                w.addParticle(ParticleTypes.REVERSE_PORTAL, this.getParticleX(0.5), this.getRandomBodyY(), this.getParticleZ(0.5), 0, 0, 0);
            }
            return;
        }
        if (--hopCooldown <= 0) {
            hopCooldown = 80 + this.random.nextInt(120);
            hop((ServerWorld) w);
        }
    }

    private void hop(ServerWorld sw) {
        LivingEntity t = this.getTarget();
        if (t == null || this.squaredDistanceTo(t) < 36) return;
        BlockPos spot = null;
        for (int i = 0; i < 6 && spot == null; i++) { // никогда не за стеной: нужна прямая видимость до цели
            BlockPos c = GlitchDirector.findSpotAround(sw, t.getBlockPos(), 3, 6);
            if (c == null) continue;
            Vec3d to = new Vec3d(c.getX() + 0.5, c.getY() + 1.5, c.getZ() + 0.5);
            if (sw.raycast(new RaycastContext(t.getEyePos(), to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, t)).getType() == HitResult.Type.MISS) spot = c;
        }
        if (spot == null) return;
        GlitchDirector.puff(sw, this.getX(), this.getY(), this.getZ());
        this.getNavigation().stop();
        this.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, this.getYaw(), 0f);
        sw.playSound(null, spot, ModSounds.ENTITY_TELEPORT, SoundCategory.HOSTILE, 0.6f, 0.8f + this.random.nextFloat() * 0.3f);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        boolean result = super.damage(source, amount);
        if (result && !this.getWorld().isClient && this.random.nextInt(4) == 0) hop((ServerWorld) this.getWorld());
        return result;
    }

    @Override
    protected float getSoundVolume() {
        return 0.45f;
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
