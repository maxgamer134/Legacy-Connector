package org.kylebeep.legacyconnector.api;

import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.api.internal.OreViews;

/**
 * A read-only view of the legacy ore dictionaries as modern stacks (added in API 0.4). Valid from phase {@link LegacyPhase#REGISTERED} on
 * (the legacy mods have registered their names by then; calls before it answer what is registered so far). Nothing here registers anything:
 * to add a name, register the item with the legacy API ({@link LegacyAccess}) or tag it.
 *
 * <pre>
 * for (ItemStack ingot : LegacyOreDictionary.stacks("ingotCopper", LegacyVersion.V1_7_10)) { ... }
 * </pre>
 *
 * Versions: 1.7.10, 1.6.4, 1.5.2, 1.4.7 and 1.2.5 mods share ONE dictionary (the 1.7.10 shim's; the same answer for each of them), 1.12.2 has its
 * own. Forge 1.20.1 mods use item tags (no ore dictionary; the calls answer empty, read tags instead; see {@link LegacyItems#oreName}) and
 * Beta 1.7.3 has none. The dictionary of a version holds what its mods registered plus the entries the layer adds for vanilla and for
 * modern ore blocks, as the mods themselves see it.
 */
public final class LegacyOreDictionary {
    private LegacyOreDictionary() {}

    /** All ore names of the version's dictionary that have at least one stack, sorted. Empty for versions without an ore dictionary. */
    public static List<String> names(LegacyVersion version) {
        return OreViews.names(version);
    }

    /**
     * The modern stacks registered under an ore name, one per distinct item and metadata variant (each metadata variant is its own modern
     * item); an entry registered for any metadata (wildcard) resolves to damage 0. Counts are 1; no duplicates. Empty for an unknown name.
     */
    public static List<ItemStack> stacks(String oreName, LegacyVersion version) {
        return OreViews.stacks(oreName, version);
    }

    /**
     * The ore names a modern stack answers to in its own legacy version's dictionary (as {@code OreDictionary.getOreIDs} gives them, sorted).
     * Empty for vanilla and modern items (it only answers for items of a hosted 1.4.7 to 1.7.10 or 1.12.2 mod).
     */
    public static List<String> namesOf(ItemStack stack) {
        return OreViews.namesOf(stack);
    }

    /**
     * The texture a legacy item names for its stack, for tinting: {@code domain:name} as the mod passed it to {@code setTextureName}
     * ({@code ic2:itemIngotCopper} is {@code assets/ic2/textures/items/itemIngotCopper.png}; a name without a domain is in {@code minecraft}).
     * Answered for 1.4.7 to 1.7.10 items that set one; empty for 1.12.2 items (their textures are named in model files), blocks' items without
     * one, and everything else.
     */
    public static Optional<Identifier> iconOf(ItemStack stack) {
        return OreViews.iconOf(stack);
    }
}
