package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rarity and slots a mod writes to a vanilla enchantment while it loads (1.20.1's {@code Enchantments.X.rarity = ...}, an access-transformed
 * {@code slots}). In 1.21.1 these are fields of the enchantment's data, so the generated data pack carries them: such an entry gets a definition of its
 * own, vanilla's with the written weight, anvil cost and slots. Writes after a world's data loaded reach no data (a counted loss).
 */
final class VanillaEnchantmentSetup {
    private VanillaEnchantmentSetup() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Enchantments");
    private static volatile HolderLookup.Provider builtIn;

    static HolderLookup.Provider builtIn() {
        HolderLookup.Provider p = builtIn;
        if (p == null) builtIn = p = net.minecraft.data.registries.VanillaRegistries.createLookup();
        return p;
    }

    /** Vanilla's own entry of the id, without a world; null for another id. */
    static Holder.Reference<Enchantment> vanilla(ResourceLocation id) {
        if (id == null || !"minecraft".equals(id.getNamespace())) return null;
        try {
            return builtIn().lookupOrThrow(Registries.ENCHANTMENT).get(ResourceKey.create(Registries.ENCHANTMENT, id)).orElse(null);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    static Set<EquipmentSlot> slotsOf(Enchantment.EnchantmentDefinition d) {
        Set<EquipmentSlot> out = EnumSet.noneOf(EquipmentSlot.class);
        for (EquipmentSlot slot : EquipmentSlot.values()) for (EquipmentSlotGroup g : d.slots()) if (g.test(slot)) out.add(slot);
        return out;
    }

    /** 1.20.1's anvil cost of a rarity (an item; a book halves it, as 1.21.1 does). */
    static int anvilCost(LegacyEnchantment.Rarity r) {
        return switch (r) {
            case COMMON -> 1;
            case UNCOMMON -> 2;
            case RARE -> 4;
            case VERY_RARE -> 8;
        };
    }

    /**
     * Definitions of vanilla entries whose rarity or slots a mod changed while it loaded: path in the pack to the JSON. The written value is compared with
     * vanilla's, so a write of the value vanilla already has changes nothing.
     */
    static void contribute(Map<String, java.util.function.Supplier<byte[]>> out, Iterable<LegacyEnchantment> written) {
        for (LegacyEnchantment e : written) {
            ResourceLocation id = e.wrappedId();
            Holder.Reference<Enchantment> h = vanilla(id);
            if (h == null) continue;
            Enchantment v = h.value();
            Enchantment.EnchantmentDefinition d = v.definition();
            LegacyEnchantment.Rarity rarity = e.rarity;
            boolean weightChanged = rarity != null && rarity.getWeight() != d.weight() && LegacyEnchantmentViews.rarityOf(d.weight()) != rarity;
            Set<EquipmentSlot> slots = e.slots == null ? null : EnumSet.noneOf(EquipmentSlot.class);
            if (slots != null) slots.addAll(Arrays.asList(e.slots));
            boolean slotsChanged = slots != null && !slots.equals(slotsOf(d));
            if (!weightChanged && !slotsChanged) continue;
            java.util.List<com.google.gson.JsonObject> files = VanillaEnchantmentTags.readAll("data/minecraft/enchantment/" + id.getPath() + ".json");
            if (files.isEmpty()) {
                LOG.warn("the rarity and slots written to {} could not be carried: vanilla's definition was not found", id);
                continue;
            }
            com.google.gson.JsonObject json = files.get(0).deepCopy();
            if (weightChanged) {
                json.addProperty("weight", rarity.getWeight());
                json.addProperty("anvil_cost", anvilCost(rarity));
            }
            if (slotsChanged) {
                com.google.gson.JsonArray groups = new com.google.gson.JsonArray();
                List<String> names = new ArrayList<>();
                for (EquipmentSlot s : slots) {
                    String n = EquipmentSlotGroup.bySlot(s).getSerializedName();
                    if (!names.contains(n)) { names.add(n); groups.add(n); }
                }
                json.add("slots", groups);
            }
            byte[] bytes = json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            out.put("data/minecraft/enchantment/" + id.getPath() + ".json", () -> bytes);
        }
    }
}
