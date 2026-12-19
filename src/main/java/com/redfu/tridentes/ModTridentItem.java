package com.redfu.tridentes;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Consumer;

public class ModTridentItem extends TridentItem {
    public final TridentVariant variant;

    public ModTridentItem(TridentVariant variant, Item.Properties props) {
        super(props);
        this.variant = variant;
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof Player player)) return super.releaseUsing(stack, level, entity, remaining);
        int charge = this.getUseDuration(stack, entity) - remaining;
        if (charge < 10) return false;
        int riptide = TridentesMod.enchantLevel(level, stack, Enchantments.RIPTIDE);
        boolean wet = player.isInWaterOrRain();
        if (riptide > 0 && wet) return super.releaseUsing(stack, level, entity, remaining);
        if (riptide > 0 && !wet) {
            int mare = TridentesMod.customLevel(level, stack, "mare_alta");
            if (variant == TridentVariant.PRISMARINE && mare > 0
                    && !player.getCooldowns().isOnCooldown(stack)) {
                // Maré Alta: Correnteza fora d'água (cooldown 6s)
                player.getCooldowns().addCooldown(stack, 120);
                Vec3 look = player.getLookAngle();
                player.setDeltaMovement(look.scale(1.2 + riptide * 0.5).add(0, 0.25, 0));
                stack.hurtAndBreak(1, player, player.getUsedItemHand());
                return true;
            }
            return false;
        }
        if (level instanceof ServerLevel sl) {
            if (variant == TridentVariant.LIVING_ABYSS && charge >= 20
                    && !player.getCooldowns().isOnCooldown(stack)) {
                sonicBeam(sl, player, stack);
                player.getCooldowns().addCooldown(stack, 200);
            }
            ModThrownTrident thrown = new ModThrownTrident(sl, player, stack, variant);
            thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 2.5f, 1.0f);
            if (player.hasInfiniteMaterials()) thrown.pickup = ModThrownTrident.Pickup.CREATIVE_ONLY;
            sl.addFreshEntity(thrown);
            sl.playSound(null, player, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1f, 1f);
            if (!player.hasInfiniteMaterials()) {
                stack.hurtAndBreak(1, player, player.getUsedItemHand());
                player.getInventory().removeItem(stack);
            }
        }
        return true;
    }

    /** Eco Sônico: feixe reto que atravessa blocos/escudos, ignora 50% da armadura. */
    private void sonicBeam(ServerLevel sl, Player player, ItemStack stack) {
        int ressonancia = TridentesMod.customLevel(sl, stack, "ressonancia_profunda");
        double range = 14 + ressonancia * 4;
        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getLookAngle();
        for (double d = 1; d <= range; d += 1.0) {
            Vec3 p = eye.add(dir.scale(d));
            sl.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1f, 0.85f);
        AABB box = new AABB(eye, eye.add(dir.scale(range))).inflate(1.0);
        int hits = 0;
        for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive())) {
            Vec3 to = le.getEyePosition().subtract(eye);
            double along = to.dot(dir);
            if (along < 0 || along > range) continue;
            double perp = to.subtract(dir.scale(along)).length();
            if (perp > 1.2) continue;
            float dmg = 10f;
            le.hurtServer(sl, sl.damageSources().sonicBoom(player), dmg);
            le.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
            if (ressonancia > 0) le.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 0));
            if (++hits >= 1 + ressonancia) break;
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx,
                                net.minecraft.world.item.component.TooltipDisplay display,
                                Consumer<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, ctx, display, lines, flag);
        String base = "item.tridentes_lendarios." + variant.id;
        lines.accept(Component.translatable(base + ".passive"));
        lines.accept(Component.translatable(base + ".active"));
    }
}
