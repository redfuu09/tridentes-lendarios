package com.redfu.tridentes;

public enum TridentVariant {
    PRISMARINE("royal_prismarine_trident", 11.0, 1.3, 1200, false),
    KINGS_GOLD("kings_gold_trident", 13.0, 1.1, 1800, true),
    LIVING_ABYSS("living_abyss_trident", 12.0, 1.2, 2031, false);

    public final String id;
    public final double damage;
    public final double attackSpeed;
    public final int durability;
    public final boolean fireResistant;

    TridentVariant(String id, double damage, double attackSpeed, int durability, boolean fireResistant) {
        this.id = id;
        this.damage = damage;
        this.attackSpeed = attackSpeed;
        this.durability = durability;
        this.fireResistant = fireResistant;
    }

    public static TridentVariant byOrdinal(int i) {
        TridentVariant[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, i))];
    }
}
