package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.registries.datamaps.builtin.Compostable;
import net.neoforged.neoforge.registries.datamaps.builtin.RaidHeroGift;

/**
 * Vanilla maps that legacy mods fill in code and that NeoForge 1.21.1 reads from data maps instead: a raid hero's gifts per profession
 * ({@code GiveGiftToHero.gifts}), compost chances ({@code ComposterBlock.COMPOSTABLES}), stripped logs ({@code AxeItem.STRIPPABLES}). What hosted legacy
 * mods put there becomes NeoForge's data maps in the generated pack ({@code data/neoforge/data_maps/...}), as a 1.21.1 mod ships them; vanilla's own
 * entries stay with vanilla's data. Every in-place Forge version (1.16.5 to 1.20.1) shares the contributor ({@code Forge1201Runtime}).
 */
public final class DataMaps1165 {
    private static volatile Map<VillagerProfession, Identifier> gifts;

    private DataMaps1165() {}

    /**
     * {@code GiveGiftToHero.gifts} (1.16: profession to loot table location; 1.21.1's is private and holds resource keys, and NeoForge gives the gifts
     * from its {@code raid_hero_gifts} data map): a map seeded with vanilla's gifts whose other entries become that data map.
     */
    public static Map<VillagerProfession, Identifier> gifts() {
        Map<VillagerProfession, Identifier> g = gifts;
        if (g != null) return g;
        synchronized (DataMaps1165.class) {
            if (gifts == null) {
                Map<VillagerProfession, Identifier> seeded = new java.util.concurrent.ConcurrentHashMap<>();
                vanillaGifts().forEach((p, k) -> seeded.put(p, k.identifier()));
                gifts = seeded;
            }
            return gifts;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<VillagerProfession, ResourceKey<LootTable>> vanillaGifts() {
        try {
            java.lang.reflect.Field f = net.minecraft.world.entity.ai.behavior.GiveGiftToHero.class.getDeclaredField("GIFTS");
            f.setAccessible(true);
            return (Map<VillagerProfession, ResourceKey<LootTable>>) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return Map.of();
        }
    }

    /** Whether a registry entry of this id comes from a hosted legacy mod (its namespace is a legacy mod's). */
    private static boolean legacy(Identifier id) {
        return id != null && !"minecraft".equals(id.getNamespace()) && org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.sourceVersion(id.getNamespace()) != null;
    }

    @SuppressWarnings("unchecked")
    private static Map<Block, Block> strippables() {
        try {
            java.lang.reflect.Field f = net.minecraft.world.item.AxeItem.class.getDeclaredField("STRIPPABLES");
            f.setAccessible(true);
            return (Map<Block, Block>) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return Map.of();
        }
    }

    /** The generated pack's data maps. */
    public static void data(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        // raid hero gifts a legacy mod set or changed
        Map<String, JsonElement> heroes = new LinkedHashMap<>();
        Map<VillagerProfession, ResourceKey<LootTable>> vanilla = vanillaGifts();
        Map<VillagerProfession, Identifier> g = gifts;
        if (g != null) {
            for (var e : g.entrySet()) {
                ResourceKey<LootTable> table = ResourceKey.create(Registries.LOOT_TABLE, e.getValue());
                if (table.equals(vanilla.get(e.getKey()))) continue;
                Identifier profession = BuiltInRegistries.VILLAGER_PROFESSION.getKey(e.getKey());
                if (profession != null) encode(heroes, profession, RaidHeroGift.CODEC, new RaidHeroGift(table));
            }
        }
        write(out, "villager_profession/raid_hero_gifts", heroes);
        // compost chances of legacy mods' items
        Map<String, JsonElement> compost = new LinkedHashMap<>();
        try {
            for (var e : ComposterBlock.COMPOSTABLES.object2FloatEntrySet()) {
                Item item = e.getKey() == null ? null : e.getKey().asItem();
                Identifier id = item == null ? null : BuiltInRegistries.ITEM.getKey(item);
                if (legacy(id)) encode(compost, id, Compostable.CODEC, new Compostable(e.getFloatValue()));
            }
        } catch (RuntimeException e) {
            // a map changed while being read: the chances of the next reload
        }
        write(out, "item/compostables", compost);
        // stripped forms of legacy mods' logs; before NeoForge had this data map the axe read AxeItem.STRIPPABLES itself, where the mods put them
        if (!STRIPPED_FROM_DATA) return;
        Map<String, JsonElement> strip = new LinkedHashMap<>();
        try {
            for (var e : strippables().entrySet()) {
                Identifier id = BuiltInRegistries.BLOCK.getKey(e.getKey());
                if (legacy(id) && e.getValue() != null) Stripped.encode(strip, id, e.getValue());
            }
        } catch (RuntimeException e) {
            // as above
        }
        write(out, "block/strippables", strip);
    }

    private static final boolean STRIPPED_FROM_DATA =
            org.kylebeep.legacyconnector.core.HostHas.type("net.neoforged.neoforge.registries.datamaps.builtin.Strippable");

    /** Apart, so that a NeoForge without {@code Strippable} never loads it. */
    private static final class Stripped {
        static void encode(Map<String, JsonElement> values, Identifier id, Block stripped) {
            DataMaps1165.encode(values, id, net.neoforged.neoforge.registries.datamaps.builtin.Strippable.CODEC,
                    new net.neoforged.neoforge.registries.datamaps.builtin.Strippable(stripped));
        }
    }

    private static <T> void encode(Map<String, JsonElement> values, Identifier id, Codec<T> codec, T value) {
        codec.encodeStart(JsonOps.INSTANCE, value).result().ifPresent(json -> values.put(id.toString(), json));
    }

    private static void write(Map<String, Supplier<byte[]>> out, String map, Map<String, JsonElement> values) {
        org.kylebeep.legacyconnector.core.pack.DataMapFiles.add(out, map, values);
    }

}
