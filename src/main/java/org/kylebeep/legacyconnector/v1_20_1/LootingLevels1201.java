package org.kylebeep.legacyconnector.v1_20_1;

import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * Forge's {@code LootingLevelEvent} on NeoForge 21.1 builds before 21.1.263, which have no {@code EnchantedEntityLootEvent}: two mixins ask here for the
 * looting level at the places where newer builds post that event (the looting count function and the looting chance condition). Off unless
 * {@link Forge1201Events} (with 1.20.1 mods installed) or {@code Looting1122} (with 1.12.2 mods) turned it on, which they do only on such a build.
 */
public final class LootingLevels1201 {
    /** Asks one legacy version's listeners. */
    public interface Asker {
        int level(LivingEntity victim, DamageSource source, int level);
    }

    private static final java.util.List<Asker> ASKERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    private LootingLevels1201() {}

    public static void activate(Asker asker) {
        ASKERS.add(asker);
    }

    public static boolean active() {
        return !ASKERS.isEmpty();
    }

    /** The level after the 1.20.1 listeners; as in newer builds, only with a damage source and a living victim in the context. */
    public static int level(Holder<Enchantment> enchantment, int level, LootContext context) {
        if (ASKERS.isEmpty() || !enchantment.is(Enchantments.LOOTING)) return level;
        DamageSource source = context.getParamOrNull(LootContextParams.DAMAGE_SOURCE);
        if (source == null || !(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof LivingEntity victim)) return level;
        for (Asker asker : ASKERS) level = asker.level(victim, source, level);
        return level;
    }
}
