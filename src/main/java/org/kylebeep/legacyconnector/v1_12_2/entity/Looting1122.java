package org.kylebeep.legacyconnector.v1_12_2.entity;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import org.kylebeep.legacyconnector.v1_20_1.LootingLevels1201;

/**
 * Forge's {@code LootingLevelEvent} for the loot of every mob: its loot table asked for the looting level through Forge, so a mod's handler decided how much
 * a mob of the game drops. NeoForge asks since build 21.1.263 ({@code EnchantedEntityLootEvent}, which only {@link Listener} may name); on an older build the
 * layer's own hooks ask ({@link LootingLevels1201}).
 */
final class Looting1122 {
    static final String EVENT = "net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent";

    private Looting1122() {}

    static void register(IEventBus game) {
        try {
            Class.forName(EVENT, false, Looting1122.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            LootingLevels1201.activate(ForgeEvents1122::lootingLevel);
            return;
        }
        Listener.register(game);
    }

    /** Loaded only when the event exists. */
    static final class Listener {
        private Listener() {}

        static void register(IEventBus game) {
            game.addListener(EventPriority.HIGH, Listener::onLooting);
        }

        private static void onLooting(net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent e) {
            if (!e.getEnchantment().is(net.minecraft.world.item.enchantment.Enchantments.LOOTING)) return;
            e.setEnchantmentLevel(ForgeEvents1122.lootingLevel(e.getEntity(), e.getDamageSource(), e.getEnchantmentLevel()));
        }
    }
}
