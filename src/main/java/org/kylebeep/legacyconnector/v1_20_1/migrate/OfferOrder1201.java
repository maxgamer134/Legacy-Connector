package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;
import java.util.stream.IntStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * Which trades of a level a merchant offers, and in which order. Up to 1.20.1 the numbers of the chosen trades went into a {@code HashSet} that was then
 * walked, so the offers stood in the order of the mod's list (the first tier's first trade on top, whatever was drawn first); 1.21.1 adds them in the
 * order they are drawn. A hosted mod's profession or merchant keeps the old order; the game's professions and other mods' keep 1.21.1's. What 1.21.1
 * mended stays for both: a trade that gives no offer (a map without a structure) is drawn again instead of leaving a gap.
 */
public final class OfferOrder1201 {
    private OfferOrder1201() {}

    /** Whether the villager's profession, or for another merchant its entity type, is one of a hosted 1.13 to 1.20.1 mod. */
    public static boolean ofHostedMod(AbstractVillager merchant) {
        ResourceLocation id = merchant instanceof Villager villager ? BuiltInRegistries.VILLAGER_PROFESSION.getKey(villager.getVillagerData().getProfession())
                : BuiltInRegistries.ENTITY_TYPE.getKey(merchant.getType());
        return id != null && Forge1201Runtime.contentModIds().contains(id.getNamespace());
    }

    /** Up to {@code most} offers of {@code count} listings, drawn as 1.21.1 draws them, in the order a {@code HashSet} of their numbers walks. */
    public static <O> Collection<O> draw(int count, int most, IntUnaryOperator nextInt, IntFunction<O> offer) {
        List<Integer> left = new ArrayList<>(IntStream.range(0, count).boxed().toList());
        Map<Integer, O> made = new HashMap<>();
        while (made.size() < most && !left.isEmpty()) {
            Integer listing = left.remove(nextInt.applyAsInt(left.size()));
            O drawn = offer.apply(listing);
            if (drawn != null) made.put(listing, drawn);
        }
        return made.values();
    }
}
