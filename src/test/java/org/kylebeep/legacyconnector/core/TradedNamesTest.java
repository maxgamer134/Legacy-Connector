package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A world in which a name stood for another thing than it does today. In the old one {@code minecraft:stick} is an axe head and the rod has a name of its own,
 * today the stick is the rod and the axe head is a bone; the same for a block (stone, then a crystal).
 */
class TradedNamesTest {
    @TempDir
    Path folder;

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static CompoundTag nbt(String s) throws Exception {
        return TagParser.parseTag(s);
    }

    private static final String HEAD = "N:\"Tools:axe head\",M:7", ROD = "N:\"Tools:rod\",M:7", CRYSTAL = "N:\"Tools:crystal\",M:2", LAMP = "N:\"Tools:lamp\"";

    private static CompoundTag names(String items, String blocks) throws Exception {
        return nbt("{\"1.7.10\":{item:[" + items + "],block:[" + blocks + "]}}");
    }

    private static CompoundTag saved(CompoundTag names) {
        CompoundTag out = new CompoundTag();
        out.put("names", names);
        return out;
    }

    private static CompoundTag then() throws Exception {
        return names("{K:\"minecraft:stick\"," + HEAD + "},{K:\"trtest:rod_invar\"," + ROD + "}", "{K:\"minecraft:stone\"," + CRYSTAL + "},{K:\"trtest:lamp\"," + LAMP + "}");
    }

    private static CompoundTag now() throws Exception {
        return names("{K:\"minecraft:stick\"," + ROD + "},{K:\"minecraft:bone\"," + HEAD + "}", "{K:\"minecraft:stone\"," + LAMP + "},{K:\"minecraft:dirt\"," + CRYSTAL + "}");
    }

    private UnitWorlds.State open(CompoundTag then, CompoundTag now, int known) throws Exception {
        return UnitWorlds.open(folder, new CompoundTag(), Map.of(), Map.of(), (w, n) -> true, n -> "", n -> "", new UnitWorlds.Traded(TradedNames.find(saved(then), now), now, known));
    }

    private static final String CHUNK = "{sections:[{block_states:{palette:[{Name:\"%s\"},{Name:\"%s\"}]}}],block_entities:[{id:\"minecraft:chest\",Items:["
            + "{Slot:0b,id:\"%s\",count:2},{Slot:1b,id:\"%s\",count:3}]},{id:\"legacyconnector:legacy_tile\",legacy:{Item:{id:\"minecraft:stick\",count:1}}}]%s}";

    private static CompoundTag chunk(String crystal, String lamp, String head, String rod, int era) throws Exception {
        return nbt(CHUNK.formatted(crystal, lamp, head, rod, era < 0 ? "" : ",legacyconnector_era:" + era));
    }

    /** Both things lie in the old world, each under its old name: the head gets its own, the rod's goes on to the alias that leads to the stick. */
    @Test
    void aNameIsReadAsWhatItStoodForInTheWorld() throws Exception {
        var state = open(then(), now(), 0);
        assertEquals(chunk("minecraft:dirt", "trtest:lamp", "minecraft:bone", "trtest:rod_invar", 1), UnitWorlds.chunk(chunk("minecraft:stone", "trtest:lamp", "minecraft:stick", "trtest:rod_invar", -1), state));
        // what was saved since is today's, and a chunk asked about twice changes once
        CompoundTag today = chunk("minecraft:dirt", "minecraft:stone", "minecraft:bone", "minecraft:stick", 1);
        assertEquals(today.copy(), UnitWorlds.chunk(today, state));
    }

    /** The other half of it: what the old world calls by a name nobody has leads to the thing that has taken the other's name, before and after the chunk. */
    @Test
    void theThingThatHasTheNameTodayIsFoundUnderItsOldOne() throws Exception {
        CompoundTag now = now();
        var lane = new MissingContent.Lane() {
            @Override
            public void collect(MissingContent.Names out) {
                out.add(MissingContent.Kind.ITEM, ResourceLocation.parse("minecraft:stick"), "Tools:rod", 7);
                out.add(MissingContent.Kind.ITEM, ResourceLocation.parse("minecraft:bone"), "Tools:axe head", 7);
            }

            @Override
            public void ask(List<MissingContent.Missing> missing) {}

            @Override
            public ResourceLocation idOf(MissingContent.Kind kind, Object target, int meta) {
                return null;
            }
        };
        var state = open(then(), now, 0);
        MissingContent.read(saved(names("{K:\"minecraft:stick\"," + HEAD + "},{K:\"trtest:rod_invar\"," + ROD + "}", "")), Map.of("1.7.10", lane));
        assertEquals("minecraft:stick", BuiltInRegistries.ITEM.resolve(ResourceLocation.parse("trtest:rod_invar")).toString());
        assertEquals("minecraft:bone", state.rules().get(0).of(UnitWorlds.What.ITEM, "minecraft:stick"));
        assertEquals("trtest:rod_invar", state.rules().get(0).of(UnitWorlds.What.ITEM, "trtest:rod_invar"));
        // the alias is this world's, so it is no owner of a name
        assertEquals(Map.of("item minecraft:stick", "1.7.10 7 0 Tools:axe head", "block minecraft:stone", "1.7.10 2 0 Tools:crystal"), TradedNames.find(saved(then()), now));
    }

    /** Two things that changed names: one pass, not back again. */
    @Test
    void twoThingsThatChangedPlaces() throws Exception {
        CompoundTag then = names("{K:\"minecraft:stick\"," + HEAD + "},{K:\"minecraft:bone\"," + ROD + "}", ""), now = names("{K:\"minecraft:stick\"," + ROD + "},{K:\"minecraft:bone\"," + HEAD + "}", "");
        var state = open(then, now, 0);
        CompoundTag changed = UnitWorlds.chunk(chunk("minecraft:air", "minecraft:air", "minecraft:stick", "minecraft:bone", -1), state);
        assertEquals(chunk("minecraft:air", "minecraft:air", "minecraft:bone", "minecraft:stick", 1), changed);
        assertEquals(changed.copy(), UnitWorlds.chunk(changed, state));
    }

    /** A world one of today's builds has saved says so itself: its rod stays a rod. */
    @Test
    void aWorldSavedWithTodaysNamesStaysAsItIs() throws Exception {
        assertEquals(Map.of(), TradedNames.find(saved(now()), now()));
        var state = open(now(), now(), 0);
        CompoundTag chunk = chunk("minecraft:dirt", "minecraft:stone", "minecraft:bone", "minecraft:stick", -1);
        assertEquals(chunk.getList("block_entities", 10), UnitWorlds.chunk(chunk.copy(), state).getList("block_entities", 10));
        assertEquals(chunk.getList("sections", 10), UnitWorlds.chunk(chunk.copy(), state).getList("sections", 10));
    }

    /** Two subtypes of one item that 0.6.3 gave one name: the first listed is the one it registered, whichever number that has. */
    @Test
    void ofTwoSubtypesWithOneNameTheFirstListedCounts() throws Exception {
        String loamy = "N:\"Tools:dirt\"", coarse = "N:\"Tools:dirt\",M:8";
        CompoundTag now = names("{K:\"minecraft:stick\"," + loamy + "},{K:\"minecraft:bone\"," + coarse + "}", "");
        CompoundTag coarseFirst = names("{K:\"minecraft:stick\"," + coarse + "},{K:\"minecraft:stick\"," + loamy + "}", "");
        CompoundTag loamyFirst = names("{K:\"minecraft:stick\"," + loamy + "},{K:\"minecraft:stick\"," + coarse + "}", "");
        assertEquals(Map.of("item minecraft:stick", "1.7.10 8 0 Tools:dirt"), TradedNames.find(saved(coarseFirst), now));
        assertEquals(Map.of(), TradedNames.find(saved(loamyFirst), now));
        assertEquals(Map.of(), TradedNames.find(saved(now), now), "a world made with today's names");
        // and when today's first name is the coarse one's
        CompoundTag other = names("{K:\"minecraft:stick\"," + coarse + "},{K:\"minecraft:bone\"," + loamy + "}", "");
        assertEquals(Map.of(), TradedNames.find(saved(coarseFirst), other));
        assertEquals(Map.of("item minecraft:stick", "1.7.10 0 0 Tools:dirt"), TradedNames.find(saved(loamyFirst), other));
        assertEquals(chunk("minecraft:air", "minecraft:air", "minecraft:bone", "minecraft:bone", 1),
                UnitWorlds.chunk(chunk("minecraft:air", "minecraft:air", "minecraft:stick", "minecraft:bone", -1), open(coarseFirst, now, 0)));
    }

    /** Two items with one name, or two subtypes of a block: the list does not say which was first, so the name stays. */
    @Test
    void twoOwnersWhoseOrderIsNotKnownAreLeftAlone() throws Exception {
        CompoundTag now = now();
        assertEquals(Map.of(), TradedNames.find(saved(names("{K:\"minecraft:stick\"," + HEAD + "},{K:\"minecraft:stick\"," + ROD + "}", "")), now));
        assertEquals(Map.of(), TradedNames.find(saved(names("{K:\"minecraft:stick\"," + HEAD + "},{K:\"minecraft:stick\",N:\"Tools:axe head\",M:8},{K:\"minecraft:stick\"," + ROD + "}", "")), now));
        assertEquals(Map.of(), TradedNames.find(saved(names("", "{K:\"minecraft:stone\"," + CRYSTAL + "},{K:\"minecraft:stone\",N:\"Tools:crystal\",M:3}")), now));
    }

    /** Later starts: level.dat has today's names then, chunks nobody visited are still of the first era, and what they held is asked of today's list each time. */
    @Test
    void chunksNobodyVisitedAreChangedOnALaterStart() throws Exception {
        UnitWorlds.change(open(then(), now(), 0), Map.of(), false);
        CompoundTag later = names("{K:\"minecraft:stick\"," + ROD + "},{K:\"minecraft:feather\"," + HEAD + "}", "{K:\"minecraft:stone\"," + LAMP + "},{K:\"minecraft:dirt\"," + CRYSTAL + "}");
        var state = open(later, later, 2);
        assertEquals(2, state.eras().size(), "the same names: no new era");
        assertEquals("minecraft:feather", state.rules().get(0).of(UnitWorlds.What.ITEM, "minecraft:stick"));
        assertNull(state.rules().get(1));
    }

    /** The game stopped after the file was written and before level.dat was: what has a number was saved with today's names. */
    @Test
    void levelDatOlderThanTheFile() throws Exception {
        UnitWorlds.change(open(then(), now(), 0), Map.of(), false);
        var state = open(then(), now(), 0);
        assertEquals(2, state.eras().size());
        CompoundTag today = chunk("minecraft:dirt", "minecraft:stone", "minecraft:bone", "minecraft:stick", 1);
        assertEquals(today.copy(), UnitWorlds.chunk(today, state));
    }

    /** A third set of names after ours: what the first two eras called so is found for both. */
    @Test
    void anotherChangeBeginsAnotherEra() throws Exception {
        UnitWorlds.change(open(then(), now(), 0), Map.of(), false);
        CompoundTag third = names("{K:\"minecraft:stick\"," + HEAD + "},{K:\"minecraft:bone\"," + ROD + "}", "{K:\"minecraft:stone\"," + LAMP + "},{K:\"minecraft:dirt\"," + CRYSTAL + "}");
        var state = open(now(), third, 2);
        assertEquals(3, state.eras().size());
        var first = state.rules().get(0);
        assertEquals("minecraft:stick", first.of(UnitWorlds.What.ITEM, "minecraft:stick"), "the head again");
        assertEquals("minecraft:dirt", first.of(UnitWorlds.What.BLOCK, "minecraft:stone"));
        var second = state.rules().get(1);
        assertEquals("minecraft:bone", second.of(UnitWorlds.What.ITEM, "minecraft:stick"), "the rod");
        assertEquals("minecraft:stick", second.of(UnitWorlds.What.ITEM, "minecraft:bone"), "the head");
        assertEquals("minecraft:stone", second.of(UnitWorlds.What.BLOCK, "minecraft:stone"));
    }

    private Path player(String name, String item) throws Exception {
        Path file = folder.resolve("playerdata/" + name + ".dat");
        Files.createDirectories(file.getParent());
        NbtIo.writeCompressed(nbt("{Inventory:[{Slot:0b,id:\"" + item + "\",count:1}]}"), file);
        return file;
    }

    private static String held(Path player) throws Exception {
        return NbtIo.readCompressed(player, NbtAccounter.unlimitedHeap()).getList("Inventory", 10).getCompound(0).getString("id");
    }

    /** Also after the world went back to a build that knows no eras: its files have no number, ours that were changed have one. */
    @Test
    void playersAndTheirStatistics() throws Exception {
        Path head = player("a", "minecraft:stick"), rod = player("b", "trtest:rod_invar"), stats = folder.resolve("stats/a.json");
        Files.createDirectories(stats.getParent());
        Files.writeString(stats, "{\"stats\":{\"minecraft:used\":{\"minecraft:stick\":4,\"trtest:rod_invar\":1}},\"DataVersion\":3955}");
        UnitWorlds.change(open(then(), now(), 0), Map.of(), false);
        assertEquals("minecraft:bone", held(head));
        assertEquals("trtest:rod_invar", held(rod));
        String counted = Files.readString(stats);
        assertTrue(counted.contains("\"minecraft:bone\":4") && !counted.contains("minecraft:stick"), counted);
        Path later = player("c", "minecraft:stick");
        UnitWorlds.change(open(then(), now(), 0), Map.of(), false);
        assertEquals("minecraft:bone", held(later));
        assertEquals("minecraft:bone", held(head));
    }

    /** Gone, on no list, several names for one thing, or right as it is: the name stays. */
    @Test
    void whatCannotBeToldIsLeftAlone() throws Exception {
        String stick = "{K:\"minecraft:stick\"," + HEAD + "}";
        assertEquals(Map.of(), TradedNames.find(saved(names(stick, "")), names("{K:\"minecraft:stick\"," + ROD + "}", "")), "the head is gone");
        assertEquals(Map.of(), TradedNames.find(saved(names(stick, "")), names("{K:\"minecraft:bone\"," + HEAD + "}", "")), "the stick is on no list");
        assertEquals(Map.of(), TradedNames.find(saved(names(stick, "")), names("{K:\"minecraft:bone\"," + HEAD + "},{K:\"minecraft:stick\"," + HEAD + "}", "")), "both are it");
        assertEquals(Map.of(), TradedNames.find(saved(names(stick + ",{K:\"minecraft:stick\"," + ROD + "}", "")), now()), "it was two things");
        assertEquals(Map.of(), TradedNames.find(saved(names("{K:\"trtest:nobody\"," + HEAD + "}", "")), now()), "nobody has the name: an alias does it");
        assertEquals(Map.of(), TradedNames.find(saved(then()), new CompoundTag()), "the old mods are gone");
    }

    /** A name that only led to the head in the old world and is the rod's today. */
    @Test
    void aFormerNameThatIsTakenToday() throws Exception {
        CompoundTag world = saved(names("{K:\"trtest:head\"," + HEAD + "}", ""));
        world.put("aliases", nbt("{item:[{K:\"minecraft:stick\",V:\"trtest:head\"}]}"));
        assertEquals(Map.of("item minecraft:stick", "1.7.10 7 0 Tools:axe head"), TradedNames.find(world, now()));
    }

    /** The deepslate form of an ore is called after it: it goes where the ore goes. */
    @Test
    void theDeepslateFormFollowsItsOre() throws Exception {
        var blocks = BuiltInRegistries.BLOCK;
        TwinNames.note("trtest", blocks, ResourceLocation.parse("minecraft:stone_bricks"), ResourceLocation.parse("minecraft:stone"));
        TwinNames.note("trtest", blocks, ResourceLocation.parse("minecraft:dirt_path"), ResourceLocation.parse("minecraft:dirt"));
        try {
            CompoundTag then = then(), now = now();
            then.getCompound("1.7.10").put(MissingContent.TWINS, nbt("{block:[{K:\"minecraft:stone_bricks\",B:\"minecraft:stone\"}]}"));
            var found = TradedNames.find(saved(then), now);
            assertEquals("1.7.10 2 1 Tools:crystal", found.get("block minecraft:stone_bricks"));
            assertEquals("minecraft:dirt_path", TradedNames.today(found, now).get("block minecraft:stone_bricks"));
        } finally {
            TwinNames.forget("trtest");
        }
    }

    /** The same where neither the old ore nor the block that has its name now gets a form any more: the name alone would lead to that other block. */
    @Test
    void aFormThatIsNotMadeAnyMoreFollowsItsOreToo() throws Exception {
        var blocks = BuiltInRegistries.BLOCK;
        ResourceLocation stone = ResourceLocation.parse("minecraft:stone"), form = ResourceLocation.parse("minecraft:stone_deepslate"), second = ResourceLocation.parse("minecraft:stone_deepslate_2");
        assertTrue(TwinNames.dropped("trtest", blocks, form, stone, stone));
        assertTrue(TwinNames.dropped("trtest", blocks, second, stone, stone));
        try {
            CompoundTag then = then(), now = now();
            then.getCompound("1.7.10").put(MissingContent.TWINS, nbt("{block:[{K:\"minecraft:stone_deepslate\",B:\"minecraft:stone\"},{K:\"minecraft:stone_deepslate_2\",B:\"minecraft:stone\"}]}"));
            var found = TradedNames.find(saved(then), now);
            var today = TradedNames.today(found, now);
            for (ResourceLocation name : List.of(form, second)) {
                assertEquals("1.7.10 2 1 Tools:crystal", found.get("block " + name));
                assertEquals("minecraft:dirt", today.get("block " + name));
            }
            // a build that kept no list of the forms
            assertEquals("1.7.10 2 1 Tools:crystal", TradedNames.find(saved(then()), now).get("block " + form));
            // where nothing changed hands, the name goes to the block as before
            assertEquals(Map.of(), TradedNames.find(saved(then), then()));
        } finally {
            TwinNames.forget("trtest");
        }
    }

    /** Builds without the eras of names read the file as before: such a key is a namespace nobody owns. */
    @Test
    void namesAndNamespacesAreToldApart() {
        assertTrue(TradedNames.isName("item mod:invar"));
        assertFalse(TradedNames.isName("magic"));
    }

    @Test
    void aWorldWithoutAListIsSaid() throws Exception {
        CompoundTag world = nbt("{fml:{LoadingModList:[{ModId:\"minecraft\",ModVersion:\"1.21.1\"},{ModId:\"legacyconnector\",ModVersion:\"0.6.2\"}]}}");
        assertEquals("0.6.2", TradedNames.unlisted(world, now(), false));
        assertNull(TradedNames.unlisted(world, now(), true), "the folder came along");
        assertNull(TradedNames.unlisted(world, new CompoundTag(), false), "no old mods");
        world.put(MissingContent.KEY, saved(then()));
        assertNull(TradedNames.unlisted(world, now(), false));
        assertNull(TradedNames.unlisted(nbt("{fml:{LoadingModList:[{ModId:\"minecraft\"}]}}"), now(), false), "never played with the layer");
    }
}
