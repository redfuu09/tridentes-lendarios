package com.redfu.tridentes;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Projétil próprio dos tridentes lendários (lealdade/retorno reimplementados). */
public class ModThrownTrident extends AbstractArrow {
    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(ModThrownTrident.class, EntityDataSerializers.INT);
    private boolean dealtDamage;
    private boolean returning;
    private int returnTicks;

    public ModThrownTrident(EntityType<? extends ModThrownTrident> type, Level level) {
        super(type, level);
    }

    public ModThrownTrident(Level level, LivingEntity owner, ItemStack stack, TridentVariant variant) {
        super(TridentesMod.THROWN_TRIDENT, owner, level, stack.copy(), stack.copy());
        this.entityData.set(VARIANT, variant.ordinal());
        this.setBaseDamage(variant.damage);
        this.pickup = AbstractArrow.Pickup.ALLOWED;
    }

    public TridentVariant variant() {
        return TridentVariant.byOrdinal(this.entityData.get(VARIANT));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0);
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(TridentesMod.tridentItem(variant()));
    }

    @Override
    public void tick() {
        Entity owner = this.getOwner();
        int loyalty = TridentesMod.enchantLevel(this.level(), this.getWeaponItem(), Enchantments.LOYALTY);
        if (!this.level().isClientSide() && loyalty > 0 && owner instanceof Player player && player.isAlive()) {
            if (this.isInGround() || this.dealtDamage || this.getY() < -64) this.returning = true;
            if (this.returning) {
                this.setNoPhysics(true);
                Vec3 to = player.getEyePosition().subtract(this.position());
                double speed = variant() == TridentVariant.PRISMARINE ? 1.6 : 0.9;
                speed *= 0.6 + loyalty * 0.25;
                this.setDeltaMovement(to.normalize().scale(speed));
                if (variant() == TridentVariant.PRISMARINE && this.level() instanceof ServerLevel sl) {
                    // Lealdade puxa itens dropados no trajeto
                    for (var item : sl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            this.getBoundingBox().inflate(2.5))) {
                        item.setDeltaMovement(item.position().subtract(this.position()).normalize().scale(-0.4));
                    }
                }
                if (to.length() < 1.2 || ++this.returnTicks > 400) {
                    ItemStack stack = this.getPickupItemStackOrigin();
                    if (!player.getInventory().add(stack.copy())) player.spawnAtLocation((ServerLevel) this.level(), stack.copy());
                    this.discard();
                    return;
                }
            }
        }
        super.tick();
        if (this.level() instanceof ServerLevel sl && this.tickCount % 2 == 0) {
            var p = switch (variant()) {
                case PRISMARINE -> ParticleTypes.BUBBLE_POP;
                case KINGS_GOLD -> ParticleTypes.WAX_ON;
                case LIVING_ABYSS -> ParticleTypes.SCULK_SOUL;
            };
            sl.sendParticles(p, this.getX(), this.getY(), this.getZ(), 2, 0.1, 0.1, 0.1, 0.01);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = this.getOwner();
        float dmg = (float) variant().damage;
        if (variant() == TridentVariant.PRISMARINE && target instanceof LivingEntity le
                && le.getType().builtInRegistryHolder().is(net.minecraft.tags.EntityTypeTags.AQUATIC)) dmg *= 1.4f;
        DamageSource source = this.damageSources().trident(this, owner == null ? this : owner);
        if (target.hurtServer((ServerLevel) this.level(), source, dmg)) {
            this.dealtDamage = true;
            if (target instanceof LivingEntity le) {
                this.doPostHurtEffects(le);
                triggerActive(le);
            }
        }
        this.setDeltaMovement(this.getDeltaMovement().scale(-0.01));
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (this.level() instanceof ServerLevel sl) triggerActive(null);
    }

    private void triggerActive(LivingEntity direct) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        Entity owner = this.getOwner();
        Vec3 pos = direct != null ? direct.position() : this.position();
        switch (variant()) {
            case PRISMARINE -> {
                int mare = TridentesMod.customLevel(sl, this.getWeaponItem(), "mare_alta");
                double radius = 4 + mare;
                sl.sendParticles(ParticleTypes.BUBBLE_POP, pos.x, pos.y + 1, pos.z, 60, radius / 2, 1, radius / 2, 0.05);
                sl.sendParticles(ParticleTypes.GLOW, pos.x, pos.y + 1, pos.z, 20, 1, 1, 1, 0.02);
                sl.playSound(null, this.blockPosition(), SoundEvents.CONDUIT_ACTIVATE, SoundSource.PLAYERS, 1f, 1f);
                for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class,
                        new AABB(pos, pos).inflate(radius), e -> e != owner && e.isAlive())) {
                    Vec3 pull = pos.subtract(le.position());
                    if (pull.lengthSqr() > 0.01) le.setDeltaMovement(le.getDeltaMovement().add(pull.normalize().scale(0.55)));
                    le.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 1));
                }
            }
            case KINGS_GOLD -> {
                if (direct == null) break;
                if (owner instanceof Player p && p.getCooldowns().isOnCooldown(this.getWeaponItem())) break;
                if (owner instanceof Player p) p.getCooldowns().addCooldown(this.getWeaponItem(), 160);
                strike(sl, direct);
                int channeling = TridentesMod.enchantLevel(sl, this.getWeaponItem(), Enchantments.CHANNELING);
                if (channeling > 0 && sl.isThundering()) {
                    List<LivingEntity> near = sl.getEntitiesOfClass(LivingEntity.class,
                            direct.getBoundingBox().inflate(8), e -> e != direct && e != owner && e.isAlive());
                    near.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(direct)));
                    for (int i = 0; i < Math.min(3, near.size()); i++) strike(sl, near.get(i));
                }
                sl.playSound(null, this.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1f, 1f);
                sl.sendParticles(ParticleTypes.SMALL_FLAME, pos.x, pos.y + 1, pos.z, 25, 0.4, 0.6, 0.4, 0.02);
            }
            case LIVING_ABYSS -> {
                // Eco sônico é disparado no arremesso carregado (ModTridentItem); aqui só impacto
                sl.sendParticles(ParticleTypes.SCULK_SOUL, pos.x, pos.y + 1, pos.z, 30, 0.5, 0.5, 0.5, 0.03);
                if (direct != null) direct.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
            }
        }
    }

    private void strike(ServerLevel sl, LivingEntity target) {
        LightningBolt bolt = new LightningBolt(net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, sl);
        bolt.setPos(target.getX(), target.getY(), target.getZ());
        bolt.setVisualOnly(false);
        sl.addFreshEntity(bolt);
        target.igniteForSeconds(5);
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
    }
}
