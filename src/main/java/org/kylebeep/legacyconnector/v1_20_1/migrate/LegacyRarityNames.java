package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

/** The 1.14.4 to 1.20.1 names of the rarities declared to NeoForge's enum extender (their constant names there are {@code <MODID>_<NAME>}). */
public final class LegacyRarityNames {
    private LegacyRarityNames() {}

    private static final Map<Rarity, String> NAMES = new ConcurrentHashMap<>();

    static void put(Rarity rarity, String name) {
        NAMES.put(rarity, name);
    }

    /** The name the mod passed to {@code Rarity.create}, or null for a rarity no legacy mod created. */
    public static String get(Rarity rarity) {
        return NAMES.get(rarity);
    }

    /**
     * Up to 0.6.2 such a rarity printed as its constant, and mods name what they register after it: what was saved as {@code bag_modid_gold} is
     * {@code bag_gold} now.
     */
    public static void register(IEventBus modBus) {
        modBus.addListener(EventPriority.LOWEST, (RegisterEvent event) -> {
            if (NAMES.isEmpty() || !event.getRegistryKey().equals(Registries.BLOCK) && !event.getRegistryKey().equals(Registries.ITEM)) return;
            NAMES.forEach((rarity, name) -> aliasFormer(event.getRegistry(), rarity.name(), name));
        });
    }

    /** Everything whose path holds {@code name} as whole words is known with {@code constant} in its place too. */
    static void aliasFormer(Registry<?> registry, String constant, String name) {
        String then = constant.toLowerCase(Locale.ROOT), now = name.toLowerCase(Locale.ROOT);
        if (then.equals(now) || now.isEmpty() || !ResourceLocation.isValidPath(then)) return;
        for (ResourceLocation id : List.copyOf(registry.keySet())) {
            int at = ("_" + id.getPath() + "_").indexOf("_" + now + "_");
            if (at < 0) continue;
            ResourceLocation former = id.withPath(id.getPath().substring(0, at) + then + id.getPath().substring(at + now.length()));
            if (!registry.containsKey(former) && registry.resolve(former).equals(former)) registry.addAlias(former, id);
        }
    }
}
