package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A world whose names were one version's of a mod before a second version came. */
class UnitWorldsTest {
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Map<String, Map<String, String>> UNITS = Map.of("magic", Map.of("1.12.2", "magic_l1122"));
    /** The older copy has these; "scythe" is the newer one's alone. */
    private static final Set<String> HAS = Set.of("magic_l1122:altar", "magic_l1122:slate", "magic_l1122:golem", "magic_l1122:curse", "magic_l1122:sharp", "magic_l1122:moor");
    private static final UnitWorlds.Rule RULE = UnitWorlds.rule(Map.of("magic", "1.12.2"), UNITS, Map.of(), Map.of(), (what, name) -> HAS.contains(name));

    private static CompoundTag nbt(String s) throws Exception {
        return TagParser.parseTag(s);
    }

    private static CompoundTag saved(List<Map<String, String>> eras) {
        ListTag list = new ListTag();
        for (var era : eras) {
            CompoundTag e = new CompoundTag();
            era.forEach(e::putString);
            list.add(e);
        }
        CompoundTag out = new CompoundTag();
        out.put("Eras", list);
        return out;
    }

    private static List<Map<String, String>> open(List<Map<String, String>> eras, String before, String now) {
        return UnitWorlds.eras(eras.isEmpty() ? new CompoundTag() : saved(eras), Set.of("magic"), n -> before, n -> now, Map.of(), 0);
    }

    @Test
    void anEraBeginsWhenTheNamespaceChangesHands() {
        var both = open(List.of(), "1.12.2", "other");
        assertEquals(List.of(Map.of("magic", "1.12.2"), Map.of("magic", "other")), both);
        assertEquals(both, open(both, "other", "other"), "the same mods: no new era");
        var alone = open(both, "other", "1.12.2");
        assertEquals(3, alone.size());
        var again = open(alone, "1.12.2", "other");
        assertEquals(List.of("1.12.2", "other", "1.12.2", "other"), again.stream().map(e -> e.get("magic")).toList());
        // what the newer copy placed in its era stays its own, what the older one placed when it was alone is the older one's
        assertNull(UnitWorlds.rule(again.get(1), UNITS, Map.of(), Map.of(), (w, n) -> true));
        assertEquals("magic_l1122:altar", UnitWorlds.rule(again.get(2), UNITS, Map.of(), Map.of(), (w, n) -> true).of(UnitWorlds.What.BLOCK, "magic:altar"));
    }

    @Test
    void aWorldOfTheNewerCopyOrOfNeitherChangesNothing() {
        assertNull(UnitWorlds.rule(open(List.of(), "other", "other").get(0), UNITS, Map.of(), Map.of(), (w, n) -> true));
        assertNull(UnitWorlds.rule(open(List.of(), "", "other").get(0), UNITS, Map.of(), Map.of(), (w, n) -> true));
        assertNull(UnitWorlds.rule(Map.of("magic", "1.12.2"), Map.of(), Map.of(), Map.of(), (w, n) -> true), "the mod is alone");
    }

    @Test
    void theOwnerIsReadFromLevelDat() throws Exception {
        String names = "legacyconnector_names:{names:{\"1.12.2\":{block:[{K:\"magic:altar\"}]}}}";
        assertEquals("1.12.2", UnitWorlds.ownerIn(nbt("{" + names + "}"), "magic"));
        assertEquals("", UnitWorlds.ownerIn(nbt("{" + names + "}"), "magi"));
        String older = "\"1.7.10\":{block:[{K:\"magic:altar\"}]}", newer = "\"1.12.2\":{item:[{K:\"magic:slate\"}]}";
        assertEquals("1.12.2", UnitWorlds.ownerIn(nbt("{legacyconnector_names:{names:{" + older + "," + newer + "}}}"), "magic"), "the newer one, by number");
        assertEquals("other", UnitWorlds.ownerIn(nbt("{fml:{Registries:{\"minecraft:block\":{ids:[{K:\"magic:altar\",V:3}]}}}}"), "magic"));
        assertEquals("other+1.12.2", UnitWorlds.ownerIn(nbt("{" + names + ",fml:{Registries:{\"minecraft:block\":{ids:[{K:\"magic:altar\",V:3}]}}}}"), "magic"));
    }

    @Test
    void theNamesOfAChunkAreTheOlderCopys() throws Exception {
        CompoundTag chunk = nbt("{sections:[{block_states:{palette:[{Name:\"minecraft:air\"},{Name:\"magic:altar\",Properties:{meta:\"3\"}},{Name:\"magic:scythe\"}]},"
                + "biomes:{palette:[\"magic:moor\",\"minecraft:plains\"]}}],block_ticks:[{i:\"magic:altar\",x:1}],"
                + "block_entities:[{id:\"legacyconnector:legacy_tile_1_12_2\",legacy:{id:\"magic:altar\",Items:[{id:\"magic:slate\",Count:1b}]}},"
                + "{id:\"minecraft:chest\",Items:[{Slot:0b,id:\"magic:slate\",count:2,components:{\"minecraft:custom_data\":{id:\"magic:slate\",count:1},"
                + "\"minecraft:enchantments\":{levels:{\"magic:sharp\":2}},\"minecraft:container\":[{slot:0,item:{id:\"magic:slate\",count:1}}]}}]}]}");
        UnitWorlds.chunk(chunk, RULE);
        assertEquals(nbt("{sections:[{block_states:{palette:[{Name:\"minecraft:air\"},{Name:\"magic_l1122:altar\",Properties:{meta:\"3\"}},{Name:\"magic:scythe\"}]},"
                + "biomes:{palette:[\"magic_l1122:moor\",\"minecraft:plains\"]}}],block_ticks:[{i:\"magic_l1122:altar\",x:1}],"
                + "block_entities:[{id:\"legacyconnector:legacy_tile_1_12_2\",legacy:{id:\"magic:altar\",Items:[{id:\"magic:slate\",Count:1b}]}},"
                + "{id:\"minecraft:chest\",Items:[{Slot:0b,id:\"magic_l1122:slate\",count:2,components:{\"minecraft:custom_data\":{id:\"magic:slate\",count:1},"
                + "\"minecraft:enchantments\":{levels:{\"magic_l1122:sharp\":2}},\"minecraft:container\":[{slot:0,item:{id:\"magic_l1122:slate\",count:1}}]}}]}]}"), chunk);
    }

    @Test
    void entitiesAndPlayers() throws Exception {
        CompoundTag entities = nbt("{Entities:[{id:\"magic:golem\",Passengers:[{id:\"magic:golem\"}],HandItems:[{id:\"magic:slate\",count:1},{}],"
                + "active_effects:[{id:\"magic:curse\",duration:20}]},{id:\"minecraft:enderman\",carriedBlockState:{Name:\"magic:altar\"}}]}");
        UnitWorlds.chunk(entities, RULE);
        assertEquals(nbt("{Entities:[{id:\"magic_l1122:golem\",Passengers:[{id:\"magic_l1122:golem\"}],HandItems:[{id:\"magic_l1122:slate\",count:1},{}],"
                + "active_effects:[{id:\"magic_l1122:curse\",duration:20}]},{id:\"minecraft:enderman\",carriedBlockState:{Name:\"magic_l1122:altar\"}}]}"), entities);
        CompoundTag player = nbt("{Dimension:\"magic:depths\",Inventory:[{Slot:1b,id:\"magic:slate\",count:3}],EnderItems:[{Slot:0b,id:\"minecraft:dirt\",count:1}]}");
        UnitWorlds.player(player, RULE);
        assertEquals(nbt("{Dimension:\"magic_l1122:depths\",Inventory:[{Slot:1b,id:\"magic_l1122:slate\",count:3}],EnderItems:[{Slot:0b,id:\"minecraft:dirt\",count:1}]}"), player);
    }

    /** A build that gave both copies the plain namespace: what both have is the newer copy's, what only the older one has is the older one's. */
    @Test
    void aWorldThatHadBothCopiesUnderOneNamespace() throws Exception {
        Set<String> newer = Set.of("magic:altar", "magic:scythe");
        Set<String> aliased = Set.of("magic:slate"); // MissingContent found it already, by the older mod's own name and subtype
        var entries = new UnitWorlds.Entries() {
            @Override
            public boolean has(UnitWorlds.What what, String name) {
                return HAS.contains(name) || name.equals("magic_l1122:golem_spawn_egg") || newer.contains(name);
            }

            @Override
            public boolean taken(UnitWorlds.What what, String name) {
                return has(what, name) || aliased.contains(name);
            }
        };
        var eras = open(List.of(), "other+1.12.2", "other");
        assertEquals(List.of("other+1.12.2", "other"), eras.stream().map(e -> e.get("magic")).toList());
        assertNull(UnitWorlds.rule(eras.get(1), UNITS, Map.of(), Map.of(), entries), "what is saved from now on");
        assertNull(UnitWorlds.rule(eras.get(0), Map.of(), Map.of(), Map.of(), entries), "the older copy is gone");
        var rule = UnitWorlds.rule(eras.get(0), UNITS, Map.of(), Map.of(), entries);
        CompoundTag chunk = nbt("{sections:[{block_states:{palette:[{Name:\"magic:altar\"},{Name:\"magic:scythe\"},{Name:\"magic:gone\"}]},biomes:{palette:[\"magic:moor\"]}}],"
                + "block_entities:[{id:\"minecraft:chest\",Items:[{Slot:0b,id:\"magic:golem_spawn_egg\",count:1,components:{\"minecraft:enchantments\":{levels:{\"magic:sharp\":2}}}},"
                + "{Slot:1b,id:\"magic:slate\",count:1},{Slot:2b,id:\"magic:altar\",count:1}]}]}");
        UnitWorlds.chunk(chunk, rule);
        assertEquals(nbt("{sections:[{block_states:{palette:[{Name:\"magic:altar\"},{Name:\"magic:scythe\"},{Name:\"magic:gone\"}]},biomes:{palette:[\"magic_l1122:moor\"]}}],"
                + "block_entities:[{id:\"minecraft:chest\",Items:[{Slot:0b,id:\"magic_l1122:golem_spawn_egg\",count:1,components:{\"minecraft:enchantments\":{levels:{\"magic_l1122:sharp\":2}}}},"
                + "{Slot:1b,id:\"magic:slate\",count:1},{Slot:2b,id:\"magic:altar\",count:1}]}]}"), chunk);
        assertEquals("magic_l1122:golem", rule.of(UnitWorlds.What.ENTITY, "magic:golem"));
        assertEquals("magic_l1122:curse", rule.advancement("magic:curse"));
        assertEquals("magic:altar", rule.advancement("magic:altar"));
        assertEquals("magic:depths", rule.anyway("magic:depths"), "a dimension may be either's: Dimensions1122 finds the older one's");
    }

    /** The 1.20.1 copy is not asked about names that were the 1.12.2 one's: Blood Magic 1.20.1 maps every missing name of its namespace, to air when it has none. */
    @Test
    void theNewerCopyIsNotAskedAboutTheOlderOnesNames() throws Exception {
        CompoundTag root = nbt("{legacyconnector_names:{names:{\"1.12.2\":{item:[{K:\"magic:slate\"}]}}},fml:{Registries:{\"minecraft:item\":{ids:["
                + "{K:\"magic:slate\",V:1},{K:\"magic:gone\",V:2},{K:\"magic:stick\",V:3},{K:\"minecraft:dirt\",V:4}]},\"minecraft:block\":{ids:[{K:\"magic:slate\",V:1}]}}}}");
        CompoundTag before = root.copy();
        // "minecraft" stands in for the older copy's unit id: it has a stick
        assertEquals(nbt("{Registries:{\"minecraft:item\":{ids:[{K:\"magic:gone\",V:2},{K:\"minecraft:dirt\",V:4}]},\"minecraft:block\":{ids:[{K:\"magic:slate\",V:1}]}}}"),
                UnitWorlds.newerNames(root, Map.of("magic", "minecraft")));
        assertEquals(before, root, "level.dat's own tag stays");
        CompoundTag plain = nbt("{fml:{Registries:{\"minecraft:item\":{ids:[{K:\"magic:slate\",V:1}]}}}}");
        assertEquals(plain.getCompound("fml"), UnitWorlds.newerNames(plain, Map.of()));
    }

    @Test
    void statistics() {
        var json = JsonParser.parseString("{\"stats\":{\"minecraft:mined\":{\"magic:altar\":2,\"minecraft:dirt\":1},\"minecraft:used\":{\"magic:slate\":4,\"magic:scythe\":1}}}").getAsJsonObject();
        UnitWorlds.stats(json, RULE);
        assertEquals(JsonParser.parseString("{\"stats\":{\"minecraft:mined\":{\"magic_l1122:altar\":2,\"minecraft:dirt\":1},\"minecraft:used\":{\"magic_l1122:slate\":4,\"magic:scythe\":1}}}"), json);
    }

    @Test
    void whenTheNewerCopyLeavesTheOlderOneGetsThePlainNamesBack() throws Exception {
        assertEquals("magic_l1122", UnitWorlds.unit("magic", "1.12.2"));
        var eras = open(open(List.of(), "1.12.2", "other"), "other", "1.12.2");
        var rule = UnitWorlds.rule(eras.get(1), Map.of(), Map.of("magic_l1122", "magic"), Map.of(), (w, n) -> n.equals("magic:golem_spawn_egg"));
        CompoundTag chunk = nbt("{block_entities:[{id:\"minecraft:chest\",Items:[{Slot:0b,id:\"magic_l1122:golem_spawn_egg\",count:1},{Slot:1b,id:\"magic_l1122:gone\",count:1}]}]}");
        UnitWorlds.chunk(chunk, rule);
        assertEquals(nbt("{block_entities:[{id:\"minecraft:chest\",Items:[{Slot:0b,id:\"magic:golem_spawn_egg\",count:1},{Slot:1b,id:\"magic_l1122:gone\",count:1}]}]}"), chunk);
    }

    // ------------------------------------------------------------------ the world's files

    @org.junit.jupiter.api.io.TempDir
    Path folder;

    @org.junit.jupiter.api.AfterEach
    void wholeDisk() {
        UnitWorlds.disk = new UnitWorlds.Disk();
    }

    /** The power went out: nothing catches it. */
    private static final class Crash extends Error {}

    /** Goes well {@code left} times, then the crash, or no space for anything but a new name. */
    private static final class Failing extends UnitWorlds.Disk {
        int left;
        final boolean full;

        Failing(int left, boolean full) {
            this.left = left;
            this.full = full;
        }

        private void next() throws IOException {
            if (left-- > 0) return;
            if (full) throw new IOException("No space left on device");
            throw new Crash();
        }

        @Override
        void write(Path file, byte[] content) throws IOException {
            next();
            super.write(file, content);
        }

        @Override
        void copy(Path from, Path to) throws IOException {
            next();
            super.copy(from, to);
        }

        @Override
        void move(Path from, Path to) throws IOException {
            if (!full) next();
            super.move(from, to);
        }
    }

    private static final String SLATE = "{Dimension:\"magic:moor\",Inventory:[{Slot:0b,id:\"magic:slate\",count:2},{Slot:1b,id:\"magic:scythe\",count:1}]}";

    private void world() throws Exception {
        for (String player : List.of("a", "b")) {
            Files.createDirectories(folder.resolve("playerdata"));
            NbtIo.writeCompressed(nbt(SLATE), folder.resolve("playerdata/" + player + ".dat"));
        }
        NbtIo.writeCompressed(nbt("{Inventory:[{Slot:0b,id:\"minecraft:stick\",count:1}]}"), folder.resolve("playerdata/c.dat"));
        text("stats/a.json", "{\"stats\":{\"minecraft:mined\":{\"magic:altar\":4}},\"DataVersion\":3955}");
        text("advancements/a.json", "{\"magic:first\":{\"done\":true},\"DataVersion\":3955}");
        text("dimensions/magic/moor/region/r.0.0.mca", "old land");
        text("level.dat", "level");
    }

    private void text(String file, String content) throws IOException {
        Files.createDirectories(folder.resolve(file).getParent());
        Files.writeString(folder.resolve(file), content);
    }

    private String text(String file) throws IOException {
        return Files.readString(folder.resolve(file));
    }

    private static final String ALONE = "1.12.2", BOTH = "other";

    /** A start with both copies or the older one alone; {@code before}: whose the names in level.dat are. */
    private UnitWorlds.State start(String before, String now) throws IOException {
        var units = now.equals(BOTH) ? UNITS : Map.<String, Map<String, String>>of();
        Map<String, String> back = now.equals(BOTH) ? Map.of() : Map.of("magic_l1122", "magic");
        UnitWorlds.Entries has = (what, name) -> now.equals(BOTH) ? HAS.contains(name) : name.startsWith("magic:");
        return UnitWorlds.change(UnitWorlds.open(folder, new CompoundTag(), units, back, has, n -> before, n -> now, UnitWorlds.Traded.NONE), units, true);
    }

    private String slate(String player) throws IOException {
        return NbtIo.readCompressed(folder.resolve("playerdata/" + player + ".dat"), NbtAccounter.unlimitedHeap()).getList("Inventory", 10).getCompound(0).getString("id");
    }

    private void isTheOlderCopys() throws IOException {
        for (String player : List.of("a", "b")) assertEquals("magic_l1122:slate", slate(player));
        assertEquals("{\"stats\":{\"minecraft:mined\":{\"magic_l1122:altar\":4}},\"DataVersion\":3955}", text("stats/a.json"));
        assertTrue(text("advancements/a.json").contains("\"magic_l1122:first\""));
        assertEquals("old land", text("dimensions/magic_l1122/moor/region/r.0.0.mca"));
        assertFalse(Files.exists(folder.resolve("dimensions/magic")));
    }

    private void isAsBefore() throws IOException {
        for (String player : List.of("a", "b")) assertEquals("magic:slate", slate(player));
        assertEquals("{\"stats\":{\"minecraft:mined\":{\"magic:altar\":4}},\"DataVersion\":3955}", text("stats/a.json"));
        assertTrue(text("advancements/a.json").contains("\"magic:first\""));
        assertEquals("old land", text("dimensions/magic/moor/region/r.0.0.mca"));
        assertFalse(Files.exists(folder.resolve("dimensions/magic_l1122")));
    }

    private Map<String, String> tree(Path root) throws IOException {
        Map<String, String> out = new java.util.TreeMap<>();
        if (!Files.isDirectory(root)) return out;
        try (var files = Files.walk(root)) {
            for (Path f : files.filter(Files::isRegularFile).toList()) out.put(root.relativize(f).toString().replace('\\', '/'), Base64.getEncoder().encodeToString(Files.readAllBytes(f)));
        }
        return out;
    }

    private List<Path> backups() throws IOException {
        Path all = folder.resolve(UnitWorlds.BACKUPS);
        if (!Files.isDirectory(all)) return List.of();
        try (var list = Files.list(all)) {
            return list.filter(p -> !p.toString().endsWith(".part")).sorted().toList();
        }
    }

    @Test
    void theFilesThatChangeAreCopiedFirst() throws Exception {
        world();
        Map<String, String> before = tree(folder);
        var state = start(ALONE, BOTH);
        isTheOlderCopys();
        assertEquals(state.era(), state.done());
        assertEquals(1, backups().size());
        Map<String, String> kept = tree(backups().get(0));
        assertEquals(Set.of("playerdata/a.dat", "playerdata/b.dat", "stats/a.json", "advancements/a.json", "level.dat"), kept.keySet(), "not c, which has nothing of the mod");
        kept.forEach((file, content) -> assertEquals(before.get(file), content, file));
        Map<String, String> after = tree(folder);
        start(ALONE, BOTH); // level.dat was not saved since: nothing left to do
        assertEquals(after, tree(folder));
    }

    @Test
    void aStartThatWasInterruptedIsContinued() throws Exception {
        int steps = 0;
        for (boolean ended = false; !ended; steps++) {
            clear();
            world();
            Map<String, String> before = tree(folder);
            UnitWorlds.disk = new Failing(steps, false);
            try {
                start(ALONE, BOTH);
                ended = true;
            } catch (Crash e) {
                // every file is the old one or the new one, never a part of it
                for (String player : List.of("a", "b")) assertTrue(Set.of("magic:slate", "magic_l1122:slate").contains(slate(player)));
                for (Path backup : backups()) tree(backup).forEach((file, content) -> assertEquals(before.get(file), content, file));
            }
            UnitWorlds.disk = new UnitWorlds.Disk();
            var state = start(ALONE, BOTH);
            isTheOlderCopys();
            assertEquals(state.era(), state.done(), "after " + steps + " step(s)");
        }
        assertTrue(steps > 8, "it was interrupted at every step: " + steps);
    }

    @Test
    void aStartThatWasInterruptedIsUndoneWhenTheNewerCopyIsGoneAgain() throws Exception {
        boolean ended = false;
        for (int steps = 0; !ended; steps++) {
            clear();
            world();
            UnitWorlds.disk = new Failing(steps, false);
            try {
                start(ALONE, BOTH);
                ended = true;
            } catch (Crash e) {
                // the next start is without the newer copy
            }
            UnitWorlds.disk = new UnitWorlds.Disk();
            start(ALONE, ALONE);
            isAsBefore();
        }
    }

    @Test
    void withoutSpaceForTheCopiesNoFileIsTouched() throws Exception {
        for (int room = 0; room < 6; room++) { // the world's file, then the copies one after another
            clear();
            world();
            Map<String, String> before = tree(folder.resolve("playerdata"));
            UnitWorlds.disk = new Failing(room, true);
            var state = start(ALONE, BOTH);
            assertEquals(before, tree(folder.resolve("playerdata")));
            assertEquals("{\"stats\":{\"minecraft:mined\":{\"magic:altar\":4}},\"DataVersion\":3955}", text("stats/a.json"));
            assertEquals(Map.of(), tree(folder.resolve(UnitWorlds.BACKUPS)), "half a backup is none");
            assertEquals("old land", text("dimensions/magic_l1122/moor/region/r.0.0.mca"), "a new name needs no space");
            assertTrue(state.done() < state.era());
            // the player who joins now gets the names in memory, and the file saved then is not changed again
            CompoundTag player = nbt(SLATE);
            assertTrue(UnitWorlds.player(player, state));
            assertEquals("magic_l1122:slate", player.getList("Inventory", 10).getCompound(0).getString("id"));
            player.getList("Inventory", 10).getCompound(0).putString("id", "magic:slate"); // now the newer copy's
            UnitWorlds.disk = new UnitWorlds.Disk();
            NbtIo.writeCompressed(player, folder.resolve("playerdata/a.dat"));
            // the newer copy's own dimension, made meanwhile, stays its own
            text("dimensions/magic/moor/region/r.0.0.mca", "new land");
            state = room == 0 ? start(ALONE, BOTH) : start(BOTH, BOTH);
            assertEquals(state.era(), state.done());
            assertEquals("magic:slate", slate("a"));
            assertEquals("magic_l1122:slate", slate("b"));
            assertEquals("old land", text("dimensions/magic_l1122/moor/region/r.0.0.mca"));
            assertEquals("new land", text("dimensions/magic/moor/region/r.0.0.mca"));
        }
    }

    private void clear() throws IOException {
        try (var files = Files.walk(folder)) {
            for (Path f : files.sorted(java.util.Comparator.reverseOrder()).toList()) if (!f.equals(folder)) Files.delete(f);
        }
    }

    @Test
    void levelDatKnowsWhatTheFileCouldNotSay() throws Exception {
        CompoundTag root = nbt("{legacyconnector_units:{World:\"w\",Level:{magic:\"1.12.2\"}},fml:{Registries:{\"minecraft:block\":{ids:[{K:\"magic:altar\",V:3}]}}}}");
        assertEquals("1.12.2", UnitWorlds.owner(root, "magic"), "written before the server started, which did not come to the player");
        assertEquals("", UnitWorlds.owner(root, "other"));
        CompoundTag note = saved(List.of(Map.of("magic", ALONE), Map.of("magic", BOTH)));
        note.putInt("Done", 0);
        note.putInt("Folders", 1);
        var state = UnitWorlds.open(folder, note, UNITS, Map.of(), (what, name) -> HAS.contains(name), n -> BOTH, n -> BOTH, UnitWorlds.Traded.NONE);
        assertEquals(1, state.era());
        assertEquals(0, state.done());
        assertEquals(1, state.folders());
    }

    private UnitWorlds.State open(CompoundTag note) throws IOException {
        return UnitWorlds.open(folder, note, UNITS, Map.of(), (what, name) -> HAS.contains(name), n -> BOTH, n -> BOTH, UnitWorlds.Traded.NONE);
    }

    private static void set(String field, Object value) throws ReflectiveOperationException {
        var f = UnitWorlds.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(null, value);
    }

    /** Whose the names were is told by level.dat when the file cannot be read, is cut short or gone; what the file held is kept. */
    @Test
    void aDamagedFileIsReadFromLevelDat() throws Exception {
        world();
        var state = start(ALONE, BOTH);
        assertEquals(1, state.done());
        Path file = folder.resolve("data/" + UnitWorlds.FILE), copy = folder.resolve("data/" + UnitWorlds.FILE + ".damaged-1");
        CompoundTag root = new CompoundTag();
        try {
            set("state", state);
            UnitWorlds.onLevelWrite(root);
        } finally {
            UnitWorlds.onServerStopped();
        }
        CompoundTag note = root.getCompound(UnitWorlds.NOTE);
        assertEquals(folder.getFileName().toString(), note.getString("World"));
        assertEquals(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getList("Eras", 10), note.getList("Eras", 10));

        byte[] whole = Files.readAllBytes(file), cut = java.util.Arrays.copyOf(whole, whole.length / 2);
        Files.write(file, cut);
        var again = open(note);
        assertEquals(state.eras(), again.eras());
        assertEquals(1, again.done());
        assertEquals(1, again.folders());
        assertArrayEquals(cut, Files.readAllBytes(copy));
        CompoundTag chunk = nbt("{sections:[{block_states:{palette:[{Name:\"magic:altar\"}]}}]}");
        assertEquals("[{Name:\"magic_l1122:altar\"}]", UnitWorlds.chunk(chunk, again).getList("sections", 10).getCompound(0).getCompound("block_states").getList("palette", 10).toString());
        UnitWorlds.change(again, UNITS, false);
        assertEquals(state.eras(), open(new CompoundTag()).eras(), "the file is whole again");
        assertArrayEquals(cut, Files.readAllBytes(copy));

        Files.delete(file);
        assertEquals(state.eras(), open(note).eras());
    }

    /** There is no room for a copy: the damaged file stays, and level.dat goes on telling. */
    @Test
    void aDamagedFileWithoutACopyIsNotWritten() throws Exception {
        CompoundTag note = saved(List.of(Map.of("magic", ALONE), Map.of("magic", BOTH)));
        note.putInt("Done", 1);
        note.putInt("Folders", 1);
        text("data/" + UnitWorlds.FILE, "cut short");
        Files.createDirectories(folder.resolve("data/" + UnitWorlds.FILE + ".damaged-1.part/full"));
        var state = UnitWorlds.change(open(note), UNITS, false);
        assertEquals(1, state.era());
        assertEquals("cut short", text("data/" + UnitWorlds.FILE));
        CompoundTag root = new CompoundTag();
        try {
            set("state", state);
            set("unwritten", true);
            UnitWorlds.onLevelWrite(root);
        } finally {
            UnitWorlds.onServerStopped();
        }
        assertEquals("cut short", text("data/" + UnitWorlds.FILE));
        assertEquals(2, root.getCompound(UnitWorlds.NOTE).getList("Eras", 10).size());
    }

    /** Worlds of earlier builds have no copy in level.dat: nothing is guessed, and what is saved meanwhile is right when the file is back. */
    @Test
    void aWorldWhoseErasAreLostMarksWhatItSaves() throws Exception {
        world();
        var state = start(ALONE, BOTH);
        Path file = folder.resolve("data/" + UnitWorlds.FILE);
        byte[] whole = Files.readAllBytes(file);
        Files.writeString(file, "cut short");
        org.junit.jupiter.api.Assertions.assertThrows(IOException.class, () -> open(new CompoundTag()));
        assertEquals("cut short", text("data/" + UnitWorlds.FILE + ".damaged-1"));
        CompoundTag root = nbt("{legacyconnector_units:{World:\"w\",Level:{magic:\"1.12.2\"}}}"), before = new CompoundTag(), after = new CompoundTag();
        CompoundTag chunk = nbt("{sections:[{block_states:{palette:[{Name:\"magic:altar\"}]}}]}"), player = nbt(SLATE);
        try {
            UnitWorlds.lose(root, folder);
            UnitWorlds.onLevelWrite(before);
            assertEquals(root, before, "not started yet: as it was read");
            UnitWorlds.lostStarts(folder);
            UnitWorlds.onLevelWrite(after);
            assertEquals(nbt("{legacyconnector_units:{World:\"w\"}}"), after, "the player is saved with the names of today");
            UnitWorlds.stamp(chunk);
            UnitWorlds.playerSaved(player);
            UnitWorlds.lostStarts(folder.resolve("another"));
            CompoundTag other = new CompoundTag();
            UnitWorlds.onLevelWrite(other);
            UnitWorlds.stamp(other);
            assertEquals(new CompoundTag(), other, "nothing of it goes into another world");
        } finally {
            UnitWorlds.onServerStopped();
        }
        assertEquals("cut short", text("data/" + UnitWorlds.FILE), "nobody wrote over it");
        Files.write(file, whole);
        var back = open(new CompoundTag());
        assertEquals(state.eras(), back.eras());
        CompoundTag same = chunk.copy();
        assertEquals(same, UnitWorlds.chunk(chunk, back), "saved with the names of today");
        assertFalse(UnitWorlds.player(player, back));
    }

    /** The game upgrades every chunk it reads, C2ME only those of another version: whichever way it comes, a chunk is changed once. */
    @Test
    void aChunkIsChangedOnce() throws Exception {
        var state = UnitWorlds.open(folder, new CompoundTag(), UNITS, Map.of(), (what, name) -> HAS.contains(name), n -> ALONE, n -> BOTH, UnitWorlds.Traded.NONE);
        CompoundTag chunk = nbt("{sections:[{block_states:{palette:[{Name:\"magic:altar\"}]}}]}");
        String older = "[{Name:\"magic_l1122:altar\"}]";
        for (int i = 0; i < 2; i++) assertEquals(older, UnitWorlds.chunk(chunk, state).getList("sections", 10).getCompound(0).getCompound("block_states").getList("palette", 10).toString());
        assertEquals(state.era(), chunk.getInt(UnitWorlds.STAMP));
        CompoundTag newer = nbt("{legacyconnector_era:1,sections:[{block_states:{palette:[{Name:\"magic:altar\"}]}}]}");
        assertEquals(newer.copy(), UnitWorlds.chunk(newer, state));
    }

    /** What C2ME 0.3.0's NbtWriter offers. */
    public static final class RawWriter {
        final List<String> put = new java.util.ArrayList<>();

        public static byte[] getAsciiStringBytes(String name) {
            return name.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        }

        public void putInt(byte[] name, int value) {
            put.add(new String(name, java.nio.charset.StandardCharsets.US_ASCII) + "=" + value);
        }
    }

    @Test
    void aChunkWrittenWithoutATagHasItsEra() {
        RawWriter writer = new RawWriter();
        UnitWorlds.stampRaw(writer, 3);
        assertEquals(List.of(UnitWorlds.STAMP + "=3"), writer.put);
    }
}
