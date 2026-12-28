package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Dynamic;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A world of the original game is told apart, and its owner asked before it is rewritten. */
class OriginalWorldTest {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static ListTag names(String... keys) {
        ListTag list = new ListTag();
        for (String key : keys) {
            CompoundTag e = new CompoundTag();
            e.putString("K", key);
            e.putInt("V", 1000 + list.size());
            list.add(e);
        }
        return list;
    }

    private static CompoundTag world(CompoundTag fml, Integer dataVersion) {
        CompoundTag root = new CompoundTag();
        CompoundTag data = new CompoundTag();
        if (dataVersion != null) data.putInt("DataVersion", dataVersion);
        root.put("Data", data);
        if (fml != null) root.put("FML", fml);
        return root;
    }

    @Test
    void theOldTablesNameTheMods() {
        CompoundTag seven = new CompoundTag();
        seven.put("ItemData", names("\u0001minecraft:stone", "\u0001somemod:ore", "\u0002somemod:ingot", "\u0002forge:bucket"));
        assertEquals(Map.of("somemod", 2), OriginalWorld.contentByMod(world(seven, null)));

        CompoundTag ids = new CompoundTag();
        ids.put("ids", names("other:machine", "minecraft:dirt"));
        CompoundTag registries = new CompoundTag();
        registries.put("minecraft:blocks", ids);
        CompoundTag twelve = new CompoundTag();
        twelve.put("Registries", registries);
        assertEquals(Map.of("other", 1), OriginalWorld.contentByMod(world(twelve, 1343)));

        assertTrue(OriginalWorld.contentByMod(world(seven, 3955)).isEmpty(), "a world already rewritten");
        assertTrue(OriginalWorld.contentByMod(world(null, null)).isEmpty(), "a vanilla world");
    }

    private static WorldQuestion asked(CompoundTag root) {
        WorldQuestion.begin();
        OriginalWorld.onLevelRead(root, java.nio.file.Path.of("no-such-world"));
        org.kylebeep.legacyconnector.core.original.OriginalIds.onLevelRead(root, java.nio.file.Path.of("level.dat"));
        return WorldQuestion.take();
    }

    @Test
    void theQuestionSaysWhatIsConvertedAndWhatIsLost() {
        CompoundTag fml = new CompoundTag();
        fml.put("ItemData", names("\u0001somemod:ore"));
        WorldQuestion q = asked(world(fml, null));
        assertNotNull(q);
        String text = q.message(true).getString();
        assertTrue(text.contains("converts") && text.contains("- somemod"), text);
        assertTrue(text.contains("zip file"), text);
        assertTrue(text.contains("backup"), text);
        assertNull(q.next());

        CompoundTag old = new CompoundTag(), one = new CompoundTag();
        ListTag byMod = new ListTag();
        one.putString("ModId", "somemod");
        byMod.add(one);
        old.put("ModItemData", byMod);
        text = asked(world(old, null)).message(true).getString();
        assertTrue(text.contains("cannot be carried over") && text.contains("- somemod"), text);

        assertNull(asked(world(null, null)));
    }

    @Test
    void aWorldWhoseBlocksCannotBeReadStaysClosed(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        CompoundTag fml = new CompoundTag();
        fml.put("ItemData", names("\u0001somemod:ore"));
        region(dir, "Blocks");
        assertTrue(!OriginalWorld.unreadable(dir));
        region(dir, "Blocks64");
        WorldQuestion.begin();
        OriginalWorld.onLevelRead(world(fml, null), dir);
        WorldQuestion q = WorldQuestion.take();
        assertTrue(q.isRefusal());
        assertTrue(q.message(true).getString().contains("cannot be read"), q.message(true).getString());
    }

    /** A region file with one chunk whose section holds its blocks under this name. */
    private static void region(java.nio.file.Path world, String blocks) throws Exception {
        CompoundTag chunk = new CompoundTag(), level = new CompoundTag(), section = new CompoundTag();
        section.putByteArray(blocks, new byte[4096]);
        section.putByteArray("Data", new byte[2048]);
        ListTag sections = new ListTag();
        sections.add(section);
        level.put("Sections", sections);
        chunk.put("Level", level);
        var bytes = new java.io.ByteArrayOutputStream();
        try (var out = new java.io.DataOutputStream(new java.util.zip.DeflaterOutputStream(bytes))) {
            net.minecraft.nbt.NbtIo.write(chunk, out);
        }
        var file = java.nio.ByteBuffer.allocate(8192 + 4096);
        file.putInt(0, 2 << 8 | 1);
        file.position(8192);
        file.putInt(bytes.size() + 1).put((byte) 2).put(bytes.toByteArray());
        java.nio.file.Files.createDirectories(world.resolve("region"));
        java.nio.file.Files.write(world.resolve("region/r.0.0.mca"), file.array());
    }

    /** A translated question shows the language file, so it has to say what the code says. */
    @Test
    void theLanguageFileSaysWhatTheCodeSays() throws Exception {
        CompoundTag fml = new CompoundTag();
        fml.put("ItemData", names("\u0001somemod:ore"));
        var lang = new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/assets/legacyconnector/lang/en_us.json")), Map.class);
        WorldQuestion q = asked(world(fml, null));
        var parts = new java.util.ArrayList<>(q.message(true).getSiblings());
        parts.add(q.title());
        for (var part : parts) {
            if (part.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
                assertEquals(lang.get(t.getKey()), t.getFallback(), t.getKey());
            }
        }
        for (OriginalWorld.Lost lost : OriginalWorld.Lost.values()) assertEquals(lang.get("legacyconnector.missing.original.not." + lost.key), lost.text);
    }

    @Test
    void theLossesAreNamedOnlyWhereTheWorldHasThem(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        CompoundTag fml = new CompoundTag();
        fml.put("ItemData", names("\u0001somemod:ore"));
        CompoundTag root = world(fml, null);
        assertEquals(java.util.List.of(OriginalWorld.Lost.BIOMES, OriginalWorld.Lost.TICKS), kinds(root, dir), "an old table names no biomes");

        for (String folder : new String[] {"DIM-1/region", "DIM7/region", "DIM9", "data", "playerdata"}) java.nio.file.Files.createDirectories(dir.resolve(folder));
        for (String file : new String[] {"DIM-1/region/r.0.0.mca", "DIM7/region/r.0.0.mca", "data/map_3.dat", "data/villages_end.dat", "playerdata/a.dat"}) {
            java.nio.file.Files.createFile(dir.resolve(file));
        }
        var lost = OriginalWorld.losses(root, dir);
        assertEquals(java.util.List.of(OriginalWorld.Lost.values()), lost.stream().map(OriginalWorld.Loss::kind).toList());
        assertEquals("DIM7", lost.get(0).detail());
        assertEquals(OriginalWorld.Lost.PLAYERS, lost.get(lost.size() - 1).kind(), "what mods saved for the whole world is read");

        CompoundTag registries = new CompoundTag(), biomes = new CompoundTag();
        biomes.put("ids", names("minecraft:plains"));
        registries.put("minecraft:biomes", biomes);
        fml.put("Registries", registries);
        assertTrue(!kinds(world(fml, null), dir).contains(OriginalWorld.Lost.BIOMES));

        WorldQuestion.begin();
        OriginalWorld.onLevelRead(root, dir);
        org.kylebeep.legacyconnector.core.original.OriginalIds.onLevelRead(root, java.nio.file.Path.of("level.dat"));
        String text = WorldQuestion.take().message(true).getString();
        assertTrue(text.contains("Not converted") && text.contains("DIM7"), text);
    }

    private static java.util.List<OriginalWorld.Lost> kinds(CompoundTag root, java.nio.file.Path dir) {
        return OriginalWorld.losses(root, dir).stream().map(OriginalWorld.Loss::kind).toList();
    }

    /** Why the question is needed: what the game's own upgrade does with a mod's item that 1.7.10 saved by number. */
    @Test
    void theUpgradeDropsAModsNumberedItem() {
        CompoundTag stack = new CompoundTag();
        stack.putShort("id", (short) 4500);
        stack.putByte("Count", (byte) 3);
        stack.putShort("Damage", (short) 0);
        var fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, (Tag) stack), 99,
                net.minecraft.SharedConstants.getCurrentVersion().dataVersion().version()).getValue();
        assertEquals("minecraft:air", ((CompoundTag) fixed).getStringOr("id", ""), fixed.toString());

        stack.putString("id", "somemod:ingot"); // 1.12.2 saved names
        var named = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, (Tag) stack), 1343,
                net.minecraft.SharedConstants.getCurrentVersion().dataVersion().version()).getValue();
        assertEquals("somemod:ingot", ((CompoundTag) named).getStringOr("id", ""), named.toString());
    }

    @org.junit.jupiter.api.Test
    void aModdedWorldFromBeforeComponentsIsAskedAbout() throws Exception {
        String mods = "fml:{LoadingModList:[{ModId:\"minecraft\"},{ModId:\"forge\"},{ModId:\"some\"}]}";
        org.junit.jupiter.api.Assertions.assertEquals("1.16.5", OriginalWorld.olderModded(net.minecraft.nbt.TagParser.parseCompoundFully(
                "{Data:{DataVersion:2586,Version:{Name:\"1.16.5\"}}," + mods + "}")));
        org.junit.jupiter.api.Assertions.assertNull(OriginalWorld.olderModded(net.minecraft.nbt.TagParser.parseCompoundFully("{Data:{DataVersion:3955}," + mods + "}")));
        org.junit.jupiter.api.Assertions.assertNull(OriginalWorld.olderModded(net.minecraft.nbt.TagParser.parseCompoundFully(
                "{Data:{DataVersion:3465},fml:{LoadingModList:[{ModId:\"minecraft\"},{ModId:\"forge\"}]}}")));
    }
}
