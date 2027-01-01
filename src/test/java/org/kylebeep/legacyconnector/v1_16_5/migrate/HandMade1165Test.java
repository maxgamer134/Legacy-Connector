package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.neoforge.common.world.MobSpawnSettingsBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.world.Biomes1165;
import org.kylebeep.legacyconnector.v1_17_1.migrate.StaticTagHelper1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagContainer1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagEntries1182;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182;
import org.kylebeep.legacyconnector.v1_18_2.world.GenerationSettingsBuilder1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PlayerInfoPacket1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMapDecorationType;

/** Things a mod of 1.16.5 may make itself, which the game or Forge usually makes: events, tag containers, tag entries. */
class HandMade1165Test {
    private static final ResourceLocation NAME = ResourceLocation.fromNamespaceAndPath("lctest", "things");

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static TagCollection1171<Item> sticks() {
        return TagCollection1171.of(Map.of(NAME, Tag1171.fromSet(java.util.Set.of(Items.STICK))));
    }

    private static TagContainer1171 container() {
        return TagContainer1171.of(TagCollection1171.empty(), sticks(), TagCollection1171.empty(), TagCollection1171.empty());
    }

    @Test
    void aContainerAnswersTheCollectionsItIsMadeOf() {
        assertTrue(container().getItems().getTag(NAME).contains(Items.STICK));
        assertTrue(container().getBlocks().getAllTags().isEmpty());
        var none = ForgeTagHandler1165.withNoCustom(container());
        assertTrue(none.getItems().getTag(NAME).contains(Items.STICK));
        assertTrue(none.getCustomTagTypes().values().stream().allMatch(c -> c.getAllTags().isEmpty()));
        assertEquals(3, none.getCustomTagTypes().size(), "Forge 36's own three: potions, enchantments, block entity types");
        assertSame(none, new TagsUpdated1165.VanillaTagTypes(none).getTagManager());
    }

    @Test
    void aHelperAsksTheContainerByItsFunction() {
        var helper = new StaticTagHelper1171<Item>(TagContainer1171::getItems);
        assertTrue(helper.getAllTags().getAllTags().isEmpty());
        helper.reset((Object) container());
        assertTrue(helper.bind("lctest:things").contains(Items.STICK));
    }

    @Test
    void anEntrySaysWhetherItsThingIsThere() {
        List<Object> out = new ArrayList<>();
        Function<Object, Object> nothing = id -> null, stick = id -> Items.STICK, tag = id -> Tag1171.fromSet(java.util.Set.of(Items.COAL));
        assertFalse(new TagEntries1182.ElementEntry(NAME).build(tag, nothing, out::add));
        assertTrue(new TagEntries1182.OptionalElementEntry(NAME).build(tag, nothing, out::add));
        assertFalse(new TagEntries1182.TagRefEntry(NAME).build(nothing, stick, out::add));
        assertTrue(new TagEntries1182.OptionalTagEntry(NAME).build(nothing, stick, out::add));
        assertEquals(List.of(), out);
        assertTrue(new TagEntries1182.ElementEntry(NAME).build(nothing, stick, out::add));
        assertTrue(new TagEntries1182.TagRefEntry(NAME).build(tag, nothing, out::add));
        assertEquals(List.of(Items.STICK, Items.COAL), out);
    }

    @Test
    void anEventHoldsThePartsItIsGiven() {
        var generation = new GenerationSettingsBuilder1182(BiomeGenerationSettings.EMPTY);
        var spawns = new MobSpawnSettingsBuilder(MobSpawnSettings.EMPTY);
        var climate = new net.minecraft.world.level.biome.Biome.ClimateSettings(true, 0.25F, net.minecraft.world.level.biome.Biome.TemperatureModifier.NONE, 0.5F);
        var effects = new BiomeSpecialEffects.Builder().fogColor(1).waterColor(2).waterFogColor(3).skyColor(4).build();
        var event = new BiomeLoading1182(NAME, climate, BiomeCategory1182.values()[1], 0.75F, 1.5F, effects, generation, spawns);
        assertSame(generation, event.getGeneration());
        assertSame(spawns, event.getSpawns());
        assertEquals(climate, event.getClimate());
        assertEquals(2, event.getEffects().getWaterColor());
        assertEquals(0.75F, Biomes1165.loadingDepth(event));
        Biomes1165.setLoadingScale(event, 2);
        assertEquals(2, Biomes1165.loadingScale(event));
        assertEquals(0.75F, Biomes1165.loadingDepth(event));
    }

    @Test
    void aNumberOutsideIsTheNearestIcon() {
        assertEquals(LegacyMapDecorationType.PLAYER, LegacyMapDecorationType.byIcon((byte) -5));
        assertEquals(LegacyMapDecorationType.RED_MARKER, LegacyMapDecorationType.byIcon((byte) 2));
        assertEquals(LegacyMapDecorationType.values()[LegacyMapDecorationType.values().length - 1], LegacyMapDecorationType.byIcon((byte) 100));
    }

    @Test
    void anEmptyPacketHasNoActionAndNoPlayers() {
        assertNull(new PlayerInfoPacket1192().getAction());
        assertEquals(List.of(), new PlayerInfoPacket1192().getEntries());
    }
}
