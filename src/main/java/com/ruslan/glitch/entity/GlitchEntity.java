package com.ruslan.glitch.entity;

import com.ruslan.glitch.ModSounds;
import com.ruslan.glitch.network.ScarePayload;
import com.ruslan.glitch.world.Achievements;
import com.ruslan.glitch.world.Dreams;
import com.ruslan.glitch.world.GlitchDirector;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Glitch: бессмертная сущность. Убить нельзя, изгнать можно только ритуалом.
 * Режимы: HUNT (преследует и бьёт), STRIKE (один удар и исчезает), WATCH (наблюдает с земли),
 * SKY (висит высоко в небе и смотрит; исчезает, когда на него посмотрят, или через минуту).
 * Если игрок погиб, Глич пропадает. Когда на Глича смотрят, игрок получает достижение "It's Watching Me".
 */
public class GlitchEntity extends HostileEntity {
    public enum Mode { HUNT, STRIKE, WATCH, SKY, INTRO, BOSS }

    private static final String[] HUNT_LINES = {"it's me", "i can see you", "i found you", "hi", "i'm right here",
            "run", "don't stop now"};
    private static final String[] WATCH_LINES = {"i'm watching you", "i can see you", "don't look away", "you can't hide"};

    public int lifeTicks = 12000;
    private Mode mode = Mode.HUNT;
    private int hopCooldown = 60;
    private int speakCooldown = 100;
    private int lookTicks = 0;
    private final Set<UUID> awarded = new HashSet<>();
    private ServerBossBar bossBar = null;
    private int bossTimer = 80;
    private int bossPhase = 1;

    public GlitchEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 0;
        this.setPersistent();
    }

    public static DefaultAttributeContainer.Builder createGlitchAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 200.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.32)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("GlitchLife", lifeTicks);
        nbt.putInt("GlitchMode", mode.ordinal());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("GlitchLife")) lifeTicks = nbt.getInt("GlitchLife");
        if (nbt.contains("GlitchMode")) {
            int i = nbt.getInt("GlitchMode");
            if (i >= 0 && i < Mode.values().length) setMode(Mode.values()[i]);
        }
    }

    public Mode getMode() {
        return mode;
    }

    public void setMode(Mode m) {
        this.mode = m;
        if (m == Mode.WATCH || m == Mode.SKY || m == Mode.INTRO) this.setAiDisabled(true);
        if (m == Mode.SKY) this.setNoGravity(true);
        if (m == Mode.BOSS) { // финальный бой: Глич смертен, у него полоса здоровья
            this.lifeTicks = Integer.MAX_VALUE / 2;
            EntityAttributeInstance hp = this.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
            if (hp != null) hp.setBaseValue(320.0);
            this.setHealth(320.0f);
            EntityAttributeInstance atk = this.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
            if (atk != null) atk.setBaseValue(9.0);
            if (bossBar == null) {
                bossBar = new ServerBossBar(Text.literal("§5§lGLITCH"), BossBar.Color.PURPLE, BossBar.Style.NOTCHED_10);
            }
        }
        if (m == Mode.STRIKE) {
            EntityAttributeInstance speed = this.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
            if (speed != null) speed.setBaseValue(0.42);
        }
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new MeleeAttackGoal(this, 1.2, false));
        this.goalSelector.add(2, new WanderAroundFarGoal(this, 0.8));
        this.goalSelector.add(3, new LookAtEntityGoal(this, PlayerEntity.class, 16.0f));
        this.targetSelector.add(1, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        World w = this.getWorld();
        if (w.isClient) {
            if (this.random.nextInt(3) == 0) {
                w.addParticle(ParticleTypes.REVERSE_PORTAL, this.getParticleX(0.5), this.getRandomBodyY(),
                        this.getParticleZ(0.5), 0, 0, 0);
            }
            return;
        }
        ServerWorld sw = (ServerWorld) w;
        if (mode != Mode.BOSS && (--lifeTicks <= 0) || this.getY() < sw.getBottomY() - 10) {
            vanish(sw);
            return;
        }
        LivingEntity target = this.getTarget();
        if (mode != Mode.BOSS && target != null && !target.isAlive()) { // убил игрока: исчезает
            vanish(sw);
            return;
        }
        if (this.age % 5 == 0) lookCheck(sw);
        if (mode == Mode.WATCH || mode == Mode.SKY || mode == Mode.INTRO) {
            watchTick(sw);
            return;
        }
        if (mode == Mode.BOSS) {
            bossTick(sw);
            return;
        }
        if (--hopCooldown <= 0) {
            hopCooldown = 50 + this.random.nextInt(100);
            glitchHop(sw);
        }
        if (--speakCooldown <= 0) {
            speakCooldown = 200 + this.random.nextInt(300);
            if (target != null && this.squaredDistanceTo(target) < 900) {
                GlitchDirector.say(sw.getServer(), HUNT_LINES[this.random.nextInt(HUNT_LINES.length)]);
            }
        }
    }

    /** Проверяет, смотрят ли на Глича: тогда игрок получает достижение, а небесный Глич скоро исчезнет. */
    private void lookCheck(ServerWorld sw) {
        boolean looked = false;
        for (ServerPlayerEntity pl : sw.getPlayers()) {
            if (this.squaredDistanceTo(pl) > 160.0 * 160.0) continue;
            Vec3d look = pl.getRotationVec(1.0f);
            Vec3d to = this.getEyePos().subtract(pl.getEyePos()).normalize();
            if (look.dotProduct(to) > 0.985 && pl.canSee(this)) {
                looked = true;
                if (awarded.add(pl.getUuid())) {
                    Achievements.grant(pl, "its_watching_me", "seen");
                }
            }
        }
        lookTicks = looked ? lookTicks + 5 : Math.max(0, lookTicks - 5);
    }

    /** WATCH и SKY: стоит на месте и смотрит на ближайшего игрока. */
    private void watchTick(ServerWorld sw) {
        PlayerEntity pl = sw.getClosestPlayer(this, 200);
        if (pl == null) return;
        this.lookAtEntity(pl, 360f, 360f);
        this.setBodyYaw(this.getYaw());
        this.setHeadYaw(this.getYaw());
        if (mode == Mode.INTRO) return; // знакомство: стоит неподвижно, пока идёт сцена
        if (mode == Mode.SKY) {
            if (lookTicks >= 25) vanish(sw); // посмотрели на него: растворяется
            return;
        }
        if (this.squaredDistanceTo(pl) < 36) {
            vanish(sw);
            return;
        }
        if (--speakCooldown <= 0) {
            speakCooldown = 300 + this.random.nextInt(400);
            GlitchDirector.say(sw.getServer(), WATCH_LINES[this.random.nextInt(WATCH_LINES.length)]);
        }
    }

    /** Можно ли появиться в точке: свободное место, и от цели до точки нет стен (в мирах Глича это обязательно). */
    private boolean safeSpot(ServerWorld sw, LivingEntity target, BlockPos spot) {
        if (!sw.getBlockState(spot).isAir() || !sw.getBlockState(spot.up()).isAir() || !sw.getBlockState(spot.up(2)).isAir()) return false;
        if (!Dreams.isGlitchWorld(sw)) return true;
        String path = sw.getRegistryKey().getValue().getPath();
        if (path.equals("loc_04") || path.equals("loc_10")) { // тоннели: только внутри коридора или зала, на уровне пола
            if (spot.getY() != 63 || Math.abs(spot.getX()) > 12) return false;
        }
        Vec3d from = target.getEyePos();
        Vec3d to = new Vec3d(spot.getX() + 0.5, spot.getY() + 1.5, spot.getZ() + 0.5);
        return sw.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, target))
                .getType() == HitResult.Type.MISS;
    }

    /** "Глич-прыжок": мгновенно оказывается рядом с целью (никогда не за стенами). */
    private void glitchHop(ServerWorld sw) {
        LivingEntity target = this.getTarget();
        if (target == null || this.squaredDistanceTo(target) < 25) return;
        BlockPos spot = null;
        for (int i = 0; i < 8 && spot == null; i++) {
            BlockPos c = GlitchDirector.findSpotAround(sw, target.getBlockPos(), 3, 6);
            if (c != null && safeSpot(sw, target, c)) spot = c;
        }
        if (spot == null) return;
        GlitchDirector.puff(sw, this.getX(), this.getY(), this.getZ());
        this.getNavigation().stop();
        this.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, this.getYaw(), 0f);
        this.lookAtEntity(target, 360f, 360f);
        sw.playSound(null, spot, ModSounds.ENTITY_TELEPORT, SoundCategory.HOSTILE, 0.7f, 0.9f + this.random.nextFloat() * 0.3f);
        GlitchDirector.puff(sw, this.getX(), this.getY(), this.getZ());
    }

    /** Босс: прыжки за спину, призыв приспешников и существ, молнии. Три фазы по здоровью. */
    private void bossTick(ServerWorld sw) {
        if (bossBar != null) {
            bossBar.setPercent(Math.max(0f, this.getHealth() / this.getMaxHealth()));
            if (this.age % 20 == 0) {
                for (ServerPlayerEntity pl : sw.getPlayers()) {
                    if (this.squaredDistanceTo(pl) < 120.0 * 120.0) bossBar.addPlayer(pl);
                    else bossBar.removePlayer(pl);
                }
            }
        }
        float frac = this.getHealth() / this.getMaxHealth();
        int phase = frac > 0.66f ? 1 : frac > 0.33f ? 2 : 3;
        if (phase != bossPhase) {
            bossPhase = phase;
            GlitchDirector.bossPhase(sw, this, phase);
        }
        if (--bossTimer > 0) return;
        bossTimer = 90 - phase * 15 + this.random.nextInt(40);
        LivingEntity target = this.getTarget();
        if (target == null) return;
        switch (this.random.nextInt(4)) {
            case 0 -> glitchHop(sw);
            case 1 -> GlitchDirector.bossSummon(sw, this, target, phase);
            case 2 -> {
                GlitchDirector.strike(sw, target.getX() + this.random.nextInt(7) - 3, target.getZ() + this.random.nextInt(7) - 3, phase < 3);
                if (target instanceof ServerPlayerEntity sp) ServerPlayNetworking.send(sp, new ScarePayload(18, 5));
            }
            default -> {
                if (target instanceof ServerPlayerEntity sp) {
                    ServerPlayNetworking.send(sp, new ScarePayload(30, 1));
                    sp.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0));
                    sp.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 1));
                }
                glitchHop(sw);
            }
        }
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (mode == Mode.BOSS && !this.getWorld().isClient && this.getWorld() instanceof ServerWorld sw) {
            if (bossBar != null) bossBar.clearPlayers();
            GlitchDirector.bossDefeated(sw.getServer(), sw, this.getX(), this.getY(), this.getZ());
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (bossBar != null) bossBar.clearPlayers();
        super.remove(reason);
    }

    private void vanish(ServerWorld sw) {
        GlitchDirector.vanishFx(sw, this.getX(), this.getY(), this.getZ());
        this.discard();
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        // /kill админа работает, всё остальное бессильно: Глич лишь "дёргается" и перескакивает
        if (source.isOf(DamageTypes.GENERIC_KILL)) return super.damage(source, amount);
        if (mode == Mode.BOSS) {
            boolean hurt = super.damage(source, Math.min(amount, 22.0f));
            if (hurt && !this.getWorld().isClient && this.random.nextInt(5) == 0) glitchHop((ServerWorld) this.getWorld());
            return hurt;
        }
        if (!this.getWorld().isClient && (mode == Mode.HUNT || mode == Mode.STRIKE) && this.random.nextInt(3) == 0) {
            glitchHop((ServerWorld) this.getWorld());
        }
        return false;
    }

    @Override
    public boolean tryAttack(Entity target) {
        boolean ok = super.tryAttack(target);
        if (ok && target instanceof ServerPlayerEntity sp) {
            ServerPlayNetworking.send(sp, new ScarePayload(14, 1));
            sp.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 80, 0));
            if (mode == Mode.STRIKE) { // один удар и исчезает
                this.lifeTicks = Math.min(this.lifeTicks, 8);
                this.getWorld().playSound(null, this.getBlockPos(), ModSounds.SCARE_SCREAM,
                        SoundCategory.HOSTILE, 0.6f, 0.9f);
            }
        }
        return ok;
    }

    @Override
    public boolean canHaveStatusEffect(StatusEffectInstance effect) {
        return false;
    }

    @Override
    protected float getSoundVolume() {
        return 0.5f; // тише обычного
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return (mode == Mode.HUNT || mode == Mode.STRIKE || mode == Mode.BOSS) ? ModSounds.ENTITY_AMBIENT : null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.ENTITY_HURT;
    }
}
