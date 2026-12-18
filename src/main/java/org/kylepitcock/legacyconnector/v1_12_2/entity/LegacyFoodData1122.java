package org.kylepitcock.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.util.FoodStats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;

/**
 * The modern food data of a 1.12 {@link FoodStats} a mod made (its own subclass, set as the player's {@code foodStats}): eating and the
 * tick reach the mod's {@code addStats} / {@code onUpdate} overrides, whose super calls land back here as the plain modern behaviour.
 */
public final class LegacyFoodData1122 extends FoodData {
    private final FoodStats owner;
    private final boolean ownAddStats;
    private final boolean ownUpdate;
    private boolean inLegacy;

    public LegacyFoodData1122(FoodStats owner) {
        this.owner = owner;
        this.ownAddStats = overrides(owner.getClass(), "addStats", int.class, float.class);
        this.ownUpdate = overrides(owner.getClass(), "onUpdate", legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class);
    }

    public FoodStats owner() {
        return owner;
    }

    private static boolean overrides(Class<?> type, String name, Class<?>... params) {
        for (Class<?> c = type; c != null && c != FoodStats.class; c = c.getSuperclass()) {
            try {
                c.getDeclaredMethod(name, params);
                return true;
            } catch (NoSuchMethodException e) {
                // keep looking up
            }
        }
        return false;
    }

    @Override
    public void eat(int food, float saturationModifier) {
        if (!ownAddStats || inLegacy) {
            super.eat(food, saturationModifier);
            return;
        }
        inLegacy = true;
        try {
            owner.addStats(food, saturationModifier);
        } finally {
            inLegacy = false;
        }
    }

    /** 1.12 ate an item through {@code addStats(food, modifier)}: the modern saturation is food * modifier * 2. */
    @Override
    public void eat(FoodProperties food) {
        if (!ownAddStats || inLegacy) {
            super.eat(food);
            return;
        }
        int n = food.nutrition();
        eat(n, n > 0 ? food.saturation() / (n * 2.0F) : 0.0F);
    }

    @Override
    public void tick(Player player) {
        if (!ownUpdate || inLegacy || !(org.kylepitcock.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(player)
                instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer legacy)) {
            super.tick(player);
            return;
        }
        inLegacy = true;
        try {
            owner.onUpdate(legacy);
        } finally {
            inLegacy = false;
        }
    }
}
