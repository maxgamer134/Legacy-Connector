package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_7_10.net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** The ids of 1.7.10 mods' enchantments, and stacks saved with the ids they had before. */
class EnchantmentIds1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1710Test.bootstrap();
    }

    /** The numbers from 200 on are this test's: other tests make enchantments too. */
    private final org.kylebeep.legacyconnector.EmptiedForTest free = new org.kylebeep.legacyconnector.EmptiedForTest().from(Enchantment.enchantmentsList, 200);

    @AfterEach
    void leave() {
        free.close();
        EnchantmentWorld.leave();
    }

    private static Enchantment ench(int id, String name) {
        Enchantment e = new Enchantment(id, 1, EnumEnchantmentType.weapon) {};
        if (name != null) e.setName(name);
        return e;
    }

    @Test
    void theKeysWordsMakeTheId() {
        assertEquals("legacy:molecule_aspartic_acid_coated", Enchantments1710.modernId(ench(210, "molecule.asparticAcid.coated")).toString());
        assertEquals("legacy:special_sapless", Enchantments1710.modernId(ench(211, "special.sapless")).toString());
        assertEquals("legacy:magic_touch", Enchantments1710.modernId(ench(212, "magicTouch")).toString());
        assertNull(Enchantments1710.modernId(Enchantment.enchantmentsList[16]), "the game's own");
    }

    @Test
    void theGeneratedFilesHaveThatIdAndTheOldName() {
        ench(213, "damage.shadowTest");
        Map<String, java.util.function.Supplier<byte[]>> pack = new HashMap<>();
        Enchantments1710.contribute(pack);
        var file = pack.get("data/legacy/enchantment/damage_shadow_test.json");
        assertNotNull(file, () -> "files: " + pack.keySet());
        var json = com.google.gson.JsonParser.parseString(new String(file.get(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("enchantment.damage.shadowTest", json.getAsJsonObject("description").get("translate").getAsString());
        assertEquals("#legacy:enchantable/damage_shadow_test", json.get("supported_items").getAsString());
        assertTrue(new String(pack.get("data/minecraft/tags/enchantment/in_enchanting_table.json").get(), java.nio.charset.StandardCharsets.UTF_8)
                .contains("\"legacy:damage_shadow_test\""));
        for (String path : pack.keySet()) if (path.contains("/enchantment/")) assertFalse(path.replace(".json", "").contains("."), path);
    }

    /** What a world saved by an earlier build holds, read as the game reads it: the registries of a world with the aliases the loader adds. */
    @Test
    void aStackSavedWithTheFormerIdKeepsItsEnchantment() throws Exception {
        Enchantment e = ench(214, "molecule.savedAcid.coated");
        ResourceLocation id = Enchantments1710.modernId(e), former = ResourceLocation.parse("legacy:molecule.savedacid.coated");
        var world = new EnchantmentWorld(id.toString(), "minecraft:sharpness").join();
        RegistryAccess access = (RegistryAccess) MigrateContext.registries();
        var registry = access.registryOrThrow(Registries.ENCHANTMENT);
        assertTrue(((MappedRegistry<?>) registry).frozen, "as when the game has loaded it");
        org.kylebeep.legacyconnector.core.EnchantmentIds.addAliases(registry, Enchantments1710.ids());

        var saved = TagParser.parseTag("{id:\"minecraft:diamond_sword\",count:1,components:{\"minecraft:enchantments\":{levels:{\"" + former + "\":3}}}}");
        ItemStack stack = ItemStack.CODEC.parse(access.createSerializationContext(NbtOps.INSTANCE), saved).getOrThrow();
        assertEquals(3, world.level(stack, DataComponents.ENCHANTMENTS, id.toString()));
        // written again it has the new id
        assertTrue(ItemStack.CODEC.encodeStart(access.createSerializationContext(NbtOps.INSTANCE), stack).getOrThrow().toString().contains("\"" + id + "\""));
        // the mod reads its own number
        var tag = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack).getTagCompound().getTagList("ench", 10);
        assertEquals(1, tag.tagCount());
        assertEquals(214, tag.getCompoundTagAt(0).getShort("id"));

        var key = net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, former);
        assertSame(registry.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, id)), registry.asLookup().getOrThrow(key), "commands");
        var set = net.minecraft.core.RegistryCodecs.homogeneousList(Registries.ENCHANTMENT)
                .parse(access.createSerializationContext(JsonOps.INSTANCE), com.google.gson.JsonParser.parseString("[\"" + former + "\"]")).getOrThrow();
        assertEquals(id, set.get(0).unwrapKey().orElseThrow().location(), "lists in data packs");
        var argument = net.minecraft.commands.arguments.ResourceArgument.resource(net.minecraft.commands.Commands.createValidationContext(access), Registries.ENCHANTMENT);
        assertEquals(id, argument.parse(new com.mojang.brigadier.StringReader(former.toString())).key().location(), "/enchant");
        var tags = new net.minecraft.tags.TagLoader<>(registry::getHolder, "tags/enchantment").build(Map.of(ResourceLocation.parse("test:some"),
                List.of(new net.minecraft.tags.TagLoader.EntryWithSource(net.minecraft.tags.TagEntry.element(former), "test"))));
        assertEquals(id, tags.get(ResourceLocation.parse("test:some")).iterator().next().unwrapKey().orElseThrow().location(), "a data pack's tag");
        assertTrue(registry.keySet().stream().noneMatch(k -> k.equals(former)), "autocomplete lists the new id alone");
    }

    @Test
    void bothIdsLeadToTheNumber() {
        Enchantment e = ench(215, "numbers.bothWays");
        assertEquals(215, Enchantments1710.legacyId(ResourceLocation.parse("legacy:numbers.bothways")));
        assertEquals(215, Enchantments1710.legacyId(Enchantments1710.modernId(e)));
        assertEquals(-1, Enchantments1710.legacyId(ResourceLocation.parse("legacy:nothing")));
    }

    /** Asked for before the others are made, an enchantment has the id it has afterwards. */
    @Test
    void askedEarlyOrLate() {
        Enchantment first = ench(216, "early.sameWord");
        ResourceLocation early = Enchantments1710.modernId(first);
        ench(217, "late.sameWord");
        assertEquals(early, Enchantments1710.modernId(first));
        assertEquals("legacy:late_same_word", Enchantments1710.modernId(Enchantment.enchantmentsList[217]).toString());
    }
}
