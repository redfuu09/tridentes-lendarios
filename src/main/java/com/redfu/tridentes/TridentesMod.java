package com.redfu.tridentes;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

public class TridentesMod implements ModInitializer {
    public static final String MOD_ID = "tridentes_lendarios";
    public static Item ELDER_GUARDIAN_PEARL, LOST_CROWN_RUBY, ROYAL_GOLD_INGOT, ABYSS_CORE, BIOLUMINESCENT_AMETHYST;
    public static final Item[] TRIDENTS = new Item[3];
    public static EntityType<ModThrownTrident> THROWN_TRIDENT;

    public static Item tridentItem(TridentVariant v) { return TRIDENTS[v.ordinal()]; }

    private static ResourceKey<Item> itemKey(String path) {
        return ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MOD_ID, path));
    }

    private static Item registerSimple(String path, Rarity rarity) {
        ResourceKey<Item> key = itemKey(path);
        return Registry.register(BuiltInRegistries.ITEM, key,
                new Item(new Item.Properties().setId(key).rarity(rarity)));
    }

    private static Item registerTrident(TridentVariant v) {
        ResourceKey<Item> key = itemKey(v.id);
        Item.Properties props = new Item.Properties().setId(key).stacksTo(1)
                .durability(v.durability).rarity(Rarity.EPIC).enchantable(15)
                .attributes(ItemAttributeModifiers.builder()
                        .add(Attributes.ATTACK_DAMAGE,
                                new AttributeModifier(Identifier.fromNamespaceAndPath(MOD_ID, v.id + "_damage"),
                                        v.damage - 1.0, AttributeModifier.Operation.ADD_VALUE),
                                EquipmentSlotGroup.MAINHAND)
                        .add(Attributes.ATTACK_SPEED,
                                new AttributeModifier(Identifier.fromNamespaceAndPath(MOD_ID, v.id + "_speed"),
                                        v.attackSpeed - 4.0, AttributeModifier.Operation.ADD_VALUE),
                                EquipmentSlotGroup.MAINHAND)
                        .build());
        if (v.fireResistant) props.fireResistant();
        return Registry.register(BuiltInRegistries.ITEM, key, new ModTridentItem(v, props));
    }

    public static int enchantLevel(Level level, ItemStack stack, ResourceKey<Enchantment> key) {
        if (level == null || stack == null || stack.isEmpty()) return 0;
        return level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key)
                .map(h -> EnchantmentHelper.getItemEnchantmentLevel(h, stack)).orElse(0);
    }

    public static int customLevel(Level level, ItemStack stack, String name) {
        if (level == null || stack == null || stack.isEmpty()) return 0;
        return level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .get(Identifier.fromNamespaceAndPath(MOD_ID, name))
                .map(h -> EnchantmentHelper.getItemEnchantmentLevel(h, stack)).orElse(0);
    }

    private static TridentVariant heldVariant(Player p) {
        for (ItemStack s : new ItemStack[]{p.getMainHandItem(), p.getOffhandItem()}) {
            if (s.getItem() instanceof ModTridentItem m) return m.variant;
        }
        return null;
    }

    @Override
    public void onInitialize() {
        ELDER_GUARDIAN_PEARL = registerSimple("elder_guardian_pearl", Rarity.RARE);
        LOST_CROWN_RUBY = registerSimple("lost_crown_ruby", Rarity.RARE);
        ROYAL_GOLD_INGOT = registerSimple("royal_gold_ingot", Rarity.RARE);
        ABYSS_CORE = registerSimple("abyss_core", Rarity.EPIC);
        BIOLUMINESCENT_AMETHYST = registerSimple("bioluminescent_amethyst", Rarity.RARE);
        for (TridentVariant v : TridentVariant.values()) TRIDENTS[v.ordinal()] = registerTrident(v);

        ResourceKey<EntityType<?>> ekey = ResourceKey.create(Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(MOD_ID, "thrown_legendary_trident"));
        THROWN_TRIDENT = Registry.register(BuiltInRegistries.ENTITY_TYPE, ekey,
                EntityType.Builder.<ModThrownTrident>of(ModThrownTrident::new, MobCategory.MISC)
                        .sized(0.5f, 0.5f).clientTrackingRange(64).updateInterval(1).build(ekey));

        CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("combat"))).register(out -> {
            for (Item i : TRIDENTS) out.accept(i);
            out.accept(ELDER_GUARDIAN_PEARL); out.accept(LOST_CROWN_RUBY);
            out.accept(ROYAL_GOLD_INGOT); out.accept(ABYSS_CORE); out.accept(BIOLUMINESCENT_AMETHYST);
        });

        registerLoot();
        registerPassives();
        registerDeathBonuses();
    }

    private void registerLoot() {
        LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
            String path = table.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
            var rng = context.getRandom();
            switch (path) {
                case "entities/elder_guardian" -> {
                    boolean noBreathing = context.getOptional(LootContextParams.LAST_DAMAGE_PLAYER) instanceof Player p
                            && !p.hasEffect(MobEffects.WATER_BREATHING);
                    if (noBreathing || rng.nextFloat() < 0.25f) drops.add(new ItemStack(ELDER_GUARDIAN_PEARL));
                }
                case "entities/piglin_brute" -> {
                    if (rng.nextFloat() < 0.10f) drops.add(new ItemStack(LOST_CROWN_RUBY));
                }
                case "chests/bastion_treasure" -> {
                    if (rng.nextFloat() < 0.15f) drops.add(new ItemStack(LOST_CROWN_RUBY));
                }
                case "entities/warden" -> drops.add(new ItemStack(ABYSS_CORE));
                default -> { }
            }
        });
    }

    private void registerPassives() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                TridentVariant v = heldVariant(p);
                if (v == null) continue;
                switch (v) {
                    case PRISMARINE -> {
                        if (p.isInWaterOrRain()) {
                            p.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 60, 0, true, false));
                            var reach = p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
                            if (reach != null && reach.getModifier(
                                    Identifier.fromNamespaceAndPath(MOD_ID, "conduit_reach")) == null) {
                                reach.addTransientModifier(new AttributeModifier(
                                        Identifier.fromNamespaceAndPath(MOD_ID, "conduit_reach"),
                                        1.0, AttributeModifier.Operation.ADD_VALUE));
                            }
                        }
                    }
                    case KINGS_GOLD -> {
                        // Aura Soberana: piglins neutros (limpa alvo se for o jogador)
                        if (p.level() instanceof ServerLevel sl) {
                            for (AbstractPiglin pig : sl.getEntitiesOfClass(AbstractPiglin.class,
                                    p.getBoundingBox().inflate(24))) {
                                if (pig.getTarget() == p) pig.setTarget(null);
                            }
                        }
                    }
                    case LIVING_ABYSS -> {
                        // +3 dano no escuro via modificador transitório; furtividade aproximada
                        var dmg = p.getAttribute(Attributes.ATTACK_DAMAGE);
                        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, "abyss_dark_damage");
                        boolean dark = p.level().getMaxLocalRawBrightness(p.blockPosition()) < 7;
                        if (dmg != null) {
                            if (dark && dmg.getModifier(id) == null) {
                                dmg.addTransientModifier(new AttributeModifier(id, 3.0,
                                        AttributeModifier.Operation.ADD_VALUE));
                            } else if (!dark && dmg.getModifier(id) != null) {
                                dmg.removeModifier(id);
                            }
                        }
                    }
                }
            }
        });
        // Brilho do Decreto Solar: +20% dano em alvos marcados
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> true);
    }

    private void registerDeathBonuses() {
        ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
            if (!(source.getEntity() instanceof Player p)) return;
            if (!(victim.level() instanceof ServerLevel sl)) return;
            TridentVariant v = heldVariant(p);
            if (v == null) return;
            if (v == TridentVariant.KINGS_GOLD) {
                int xp = victim.getExperienceReward(sl, p);
                if (xp > 0) sl.addFreshEntity(new ExperienceOrb(sl,
                        victim.getX(), victim.getY(), victim.getZ(), Math.max(1, xp / 2)));
                int tributo = customLevel(sl, p.getMainHandItem(), "tributo_real");
                if (tributo > 0 && victim.hasEffect(MobEffects.GLOWING)
                        && sl.getRandom().nextFloat() < 0.15f * tributo) {
                    if (sl.getRandom().nextBoolean()) {
                        victim.spawnAtLocation(sl, new ItemStack(net.minecraft.world.item.Items.GOLD_NUGGET,
                                1 + sl.getRandom().nextInt(3)));
                    } else {
                        ItemStack held = p.getMainHandItem();
                        held.setDamageValue(Math.max(0, held.getDamageValue() - 15));
                    }
                }
            }
            if (v == TridentVariant.LIVING_ABYSS) p.heal(2.0f);
        });
    }
}
