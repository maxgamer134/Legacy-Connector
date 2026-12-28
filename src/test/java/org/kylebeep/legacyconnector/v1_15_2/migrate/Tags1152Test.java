package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.BiMap;
import com.google.gson.JsonArray;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagEntry;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.TagBuilder1182;

/** 1.15's tag entries (values, a mod's own kind) resolved by the 1.21.1 tag loader's question, and the registry's id map. */
class Tags1152Test {
    private static final Identifier LOGS = Identifier.parse("test:logs");

    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static TagEntry.Lookup<Holder<Block>> lookup(boolean known) {
        return new TagEntry.Lookup<>() {
            @Override
            public Holder<Block> element(Identifier id) {
                return BuiltInRegistries.BLOCK.getHolder(id).orElse(null);
            }

            @Override
            public Collection<Holder<Block>> tag(Identifier id) {
                return known && id.equals(LOGS) ? List.of(Blocks.OAK_LOG.builtInRegistryHolder()) : null;
            }
        };
    }

    /** "Every block of that tag, and stone", as a 1.15 mod wrote it. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final class Own extends LegacyTagEntry1152 {
        private Tag1171 tag;

        @Override
        public boolean canBuild(Function tags) {
            tag = (Tag1171) tags.apply(LOGS);
            return tag != null;
        }

        @Override
        public void build(Collection out) {
            out.addAll(tag.getValues());
            out.add(Blocks.STONE);
        }

        @Override
        public void serializeTo(JsonArray array, Function idOf) {
            array.add("own:" + idOf.apply(Blocks.STONE));
        }
    }

    @Test
    void aModsOwnEntryGetsPlainValuesAndGivesHolders() {
        Own own = new Own();
        List<Identifier> needed = new ArrayList<>();
        own.visitOptionalDependencies(needed::add);
        assertEquals(List.of(LOGS), needed);

        List<Holder<Block>> out = new ArrayList<>();
        assertTrue(own.build(lookup(true), out::add));
        assertEquals(List.of(Blocks.OAK_LOG.builtInRegistryHolder(), Blocks.STONE.builtInRegistryHolder()), out);
        assertFalse(own.build(lookup(false), out::add), "the tag it needs is missing");

        JsonArray json = new JsonArray();
        own.serializeTo(json);
        Tags1152.serializeTo(TagEntry.tag(LOGS), json, id -> null);
        assertEquals("[\"own:minecraft:stone\",\"#test:logs\"]", json.toString());
    }

    @Test
    void aBuilderTakesValuesAndShowsItsEntries() {
        TagBuilder1182 builder = new TagBuilder1182();
        Tags1152.addValues(Tags1152.addTag(builder, LOGS), new Object[] {Blocks.DIRT, Blocks.SAND});
        assertEquals(2, Tags1152.values(builder).size());
        Tags1152.values(builder).add(new Own());
        assertEquals(3, builder.size());
        List<Holder<Block>> out = new ArrayList<>();
        assertTrue(builder.get(1).entry().build(lookup(true), out::add));
        assertEquals(List.of(Blocks.DIRT.builtInRegistryHolder(), Blocks.SAND.builtInRegistryHolder()), out);
    }

    @Test
    void theRegistrysIdMapIsAView() {
        BiMap<Identifier, Block> map = RegistryViews1152.view(BuiltInRegistries.BLOCK);
        assertEquals(BuiltInRegistries.BLOCK.size(), map.size());
        assertEquals(Blocks.STONE, map.get(Identifier.parse("stone")));
        assertNull(map.get(Identifier.parse("test:nothing")), "not the registry's default");
        assertTrue(map.values().contains(Blocks.STONE));
        assertEquals(Identifier.parse("stone"), map.inverse().get(Blocks.STONE));
    }

    @Test
    void lootClassesCountAsRegistered() {
        assertTrue(Loot1152.conditionsByClass().containsKey(net.minecraft.world.level.storage.loot.predicates.MatchTool.class));
        assertTrue(Loot1152.functionsByClass().containsKey(net.minecraft.world.level.storage.loot.functions.SetItemCountFunction.class));
        assertTrue(Loot1152.entriesByClass().containsKey(net.minecraft.world.level.storage.loot.entries.LootItem.class));
        assertFalse(Loot1152.conditionsByClass().containsKey(String.class));
    }

    /** A mod's plain {@code Tag.Builder.create().add(...).build(id)} and a tag collection of a registry of its own. */
    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void aTagAModBuildsHasItsNameAndValues() {
        TagBuilder1182 builder = new TagBuilder1182();
        Own own = new Own();
        own.tag = Tags1152.build(new TagBuilder1182(), LOGS);
        builder.add(own, "test");
        Tag1171 tag = Tags1152.build(builder, Identifier.parse("test:stones"));
        assertEquals(List.of(Blocks.STONE), tag.getValues());
        assertTrue(tag.contains(Blocks.STONE));
        assertFalse(tag.contains(Blocks.DIRT));
        assertEquals("test:stones", ((LegacyTag1152) tag).getId().toString());
        assertTrue(Tags1152.newCollection(id -> java.util.Optional.empty(), "tags/gases", false, "Gas").getAllTags().isEmpty());
    }
}
