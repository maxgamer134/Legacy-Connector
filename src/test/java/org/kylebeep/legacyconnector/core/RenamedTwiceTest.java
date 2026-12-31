package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A world's saved aliases when the mod goes on renaming, and lists that are damaged or from a later build. */
class RenamedTwiceTest {
    /** What the mod has now under the name asked for: legacy name to modern id. */
    private Map<String, String> answers = Map.of();

    private final MissingContent.Lane lane = new MissingContent.Lane() {
        @Override
        public void collect(MissingContent.Names out) {
            out.add(MissingContent.Kind.ITEM, id("minecraft:stick"), "twice:stick", 0);
        }

        @Override
        public void ask(List<MissingContent.Missing> missing) {
            for (var m : missing) m.target = answers.get(m.name);
        }

        @Override
        public ResourceLocation idOf(MissingContent.Kind kind, Object target, int meta) {
            return id((String) target);
        }
    };

    @BeforeAll
    static void boot() throws Exception {
        MissingContentTest.bootstrapMinecraft();
    }

    @BeforeEach
    @AfterEach
    void clean() {
        MissingContent.onServerStopped();
        MissingContent.resetNames();
        WorldQuestion.begin();
    }

    private static ResourceLocation id(String s) {
        return ResourceLocation.parse(s);
    }

    private static Item item(String s) {
        return BuiltInRegistries.ITEM.get(id(s));
    }

    private static CompoundTag entry(String... keyed) {
        CompoundTag t = new CompoundTag();
        for (int i = 0; i < keyed.length; i += 2) t.putString(keyed[i], keyed[i + 1]);
        return t;
    }

    private static ListTag list(CompoundTag... entries) {
        ListTag l = new ListTag();
        l.addAll(List.of(entries));
        return l;
    }

    /** {@code names}: item ids the world had; {@code aliases}: from, to, from, to... */
    private static CompoundTag world(List<String> names, String... aliases) {
        CompoundTag root = new CompoundTag(), all = new CompoundTag(), version = new CompoundTag(), of = new CompoundTag();
        version.put("item", list(names.stream().map(n -> entry("K", n)).toArray(CompoundTag[]::new)));
        all.put("1.7.10", version);
        ListTag l = new ListTag();
        for (int i = 0; i < aliases.length; i += 2) l.add(entry("K", aliases[i], "V", aliases[i + 1]));
        of.put("item", l);
        root.put("names", all);
        root.put("aliases", of);
        return root;
    }

    private void read(CompoundTag saved) {
        WorldQuestion.begin();
        MissingContent.read(saved, Map.of("1.7.10", lane));
    }

    private CompoundTag reopened() {
        CompoundTag saved = MissingContent.write(Map.of("1.7.10", lane)).copy();
        MissingContent.onServerStopped();
        return saved;
    }

    @Test
    void theFirstNameFollowsToTheThird() {
        answers = Map.of("twice:b", "minecraft:bone");
        read(world(List.of("twice:b"), "twice:a", "twice:b"));
        assertSame(Items.BONE, item("twice:b"));
        assertSame(Items.BONE, item("twice:a"), "renamed to b by an earlier version of the mod");
        CompoundTag saved = reopened();
        assertSame(Items.AIR, item("twice:a"));
        answers = Map.of();
        read(saved);
        assertSame(Items.BONE, item("twice:a"), "and at the next opening");
        assertSame(Items.BONE, item("twice:b"));
    }

    @Test
    void aChainInAnyOrderFollows() {
        answers = Map.of("twice:d", "minecraft:bone");
        read(world(List.of("twice:d"), "twice:a", "twice:b", "twice:b", "twice:c", "twice:c", "twice:d"));
        for (String name : new String[] {"twice:a", "twice:b", "twice:c", "twice:d"}) assertSame(Items.BONE, item(name), name);
    }

    @Test
    void anAliasToNothingWaitsForItsMod() {
        read(world(List.of(), "twice:a", "twice:gone"));
        assertSame(Items.AIR, item("twice:a"));
        CompoundTag saved = reopened();
        assertEquals(list(entry("K", "twice:a", "V", "twice:gone")), saved.getCompound("aliases").getList("item", 10));
        read(saved);
        assertEquals(saved, reopened(), "however often it is opened");
        // the mod is back and calls it something else by now
        answers = Map.of("twice:gone", "minecraft:bone");
        saved.getCompound("names").getCompound("1.7.10").put("item", list(entry("K", "twice:gone")));
        read(saved);
        assertSame(Items.BONE, item("twice:a"));
    }

    @Test
    void aRingLeadsNowhereAndEnds() {
        read(world(List.of(), "twice:a", "twice:b", "twice:b", "twice:a", "twice:c", "twice:c"));
        assertSame(Items.AIR, item("twice:a"));
        assertSame(Items.AIR, item("twice:c"));
        read(reopened());
        assertSame(Items.AIR, item("twice:b"));
    }

    @Test
    void renamedBackIsTheOldName() {
        read(world(List.of(), "minecraft:bone", "twice:b", "twice:b", "minecraft:bone"));
        assertSame(Items.BONE, item("minecraft:bone"));
        assertSame(Items.BONE, item("twice:b"));
        assertEquals(1, reopened().getCompound("aliases").getList("item", 10).size(), "what is called bone now is no other thing's old name");
    }

    @Test
    void anItemsAliasIsNoBlocksAlias() {
        CompoundTag saved = world(List.of(), "twice:a", "twice:b");
        saved.getCompound("aliases").put("block", list(entry("K", "twice:b", "V", "minecraft:dirt")));
        read(saved);
        assertSame(Items.AIR, item("twice:a"), "the item b is gone, only the block has a new name");
        assertSame(Blocks.DIRT, BuiltInRegistries.BLOCK.get(id("twice:b")));
        assertFalse(BuiltInRegistries.BLOCK.containsKey(BuiltInRegistries.BLOCK.resolve(id("twice:a"))));
    }

    @Test
    void aDamagedListIsUsedAsFarAsItGoesAndKept() {
        CompoundTag saved = world(List.of("twice:b"), "twice:a", "minecraft:bone", "NOT AN ID", "minecraft:stick");
        saved.getCompound("names").getCompound("1.7.10").put("block", IntTag.valueOf(3));
        CompoundTag root = new CompoundTag();
        root.put(MissingContent.KEY, saved);
        MissingContent.readFile(root, Map.of("1.7.10", lane));
        assertSame(Items.BONE, item("twice:a"));
        CompoundTag out = new CompoundTag();
        MissingContent.onLevelWrite(out);
        assertEquals(saved, out.get(MissingContent.UNREADABLE));
        assertNull(SavedNames.problem(out.getCompound(MissingContent.KEY)), "the new list is whole");
        MissingContent.onServerStopped();
        MissingContent.readFile(out, Map.of("1.7.10", lane));
        CompoundTag again = new CompoundTag();
        MissingContent.onLevelWrite(again);
        assertEquals(saved, again.get(MissingContent.UNREADABLE), "from then on too");
        assertFalse(again.contains(MissingContent.UNREADABLE + 2));
        MissingContent.onServerStopped();
        CompoundTag next = new CompoundTag();
        MissingContent.onLevelWrite(next);
        assertFalse(next.contains(MissingContent.UNREADABLE), "not in another world");
    }

    @Test
    void somethingElseUnderTheKeyIsKept() {
        CompoundTag root = new CompoundTag();
        root.put(MissingContent.KEY, StringTag.valueOf("broken"));
        MissingContent.readFile(root, Map.of("1.7.10", lane));
        CompoundTag out = new CompoundTag();
        MissingContent.onLevelWrite(out);
        assertEquals(StringTag.valueOf("broken"), out.get(MissingContent.UNREADABLE));
    }

    @Test
    void partsOfALaterBuildStay() {
        CompoundTag saved = world(List.of("minecraft:stick"), "twice:a", "minecraft:bone");
        saved.put("later", entry("x", "y"));
        saved.getCompound("aliases").put("fluid", list(entry("K", "twice:f", "V", "twice:g")));
        saved.getCompound("names").getCompound("1.7.10").put("fluid", list(entry("K", "twice:g")));
        saved.getCompound("names").put("0.9", new CompoundTag());
        saved.getCompound("names").getCompound("0.9").put("fluid", list(entry("K", "older:g")));
        assertNull(SavedNames.problem(saved));
        read(saved);
        CompoundTag out = reopened();
        assertEquals(saved.get("later"), out.get("later"));
        assertEquals(saved.getCompound("aliases").get("fluid"), out.getCompound("aliases").get("fluid"));
        for (String version : new String[] {"1.7.10", "0.9"}) {
            assertEquals(saved.getCompound("names").getCompound(version).get("fluid"), out.getCompound("names").getCompound(version).get("fluid"));
        }
        read(world(List.of()));
        assertFalse(reopened().contains("later"), "not in the next world");
        assertTrue(BuiltInRegistries.ITEM.containsKey(id("minecraft:bone")));
    }
}
