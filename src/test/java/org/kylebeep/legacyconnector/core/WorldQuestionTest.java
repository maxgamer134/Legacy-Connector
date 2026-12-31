package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.ZipFile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The question about a world whose blocks and items no mod has any more: when it is asked, and what each answer does. */
class WorldQuestionTest {
    private String result, noBackup;

    @BeforeAll
    static void boot() throws Exception {
        MissingContentTest.bootstrapMinecraft();
    }

    @BeforeEach
    void start() {
        result = System.clearProperty("fml.queryResult");
        noBackup = System.clearProperty("fml.doNotBackup");
        WorldQuestion.begin();
    }

    @AfterEach
    void end() {
        restore("fml.queryResult", result);
        restore("fml.doNotBackup", noBackup);
        MissingContent.onServerStopped();
        WorldQuestion.begin();
    }

    private static void restore(String key, String value) {
        if (value == null) System.clearProperty(key);
        else System.setProperty(key, value);
    }

    /** A version that has {@code wtest:thing} as a stick now; {@code answer}: what its mods say to a name that is gone. */
    private record Lane(java.util.function.Consumer<MissingContent.Missing> answer) implements MissingContent.Lane {
        @Override
        public void collect(MissingContent.Names out) {
            out.add(MissingContent.Kind.ITEM, ResourceLocation.parse("minecraft:stick"), "wtest:thing", 0);
        }

        @Override
        public void ask(List<MissingContent.Missing> missing) {
            missing.forEach(answer);
        }

        @Override
        public ResourceLocation idOf(MissingContent.Kind kind, Object target, int meta) {
            return ResourceLocation.parse((String) target);
        }
    }

    private static CompoundTag saved(String version, String... idsAndNames) {
        ListTag items = new ListTag();
        for (int i = 0; i < idsAndNames.length; i += 2) {
            CompoundTag e = new CompoundTag();
            e.putString("K", idsAndNames[i]);
            e.putString("N", idsAndNames[i + 1]);
            items.add(e);
        }
        CompoundTag kinds = new CompoundTag(), names = new CompoundTag(), out = new CompoundTag();
        kinds.put("item", items);
        names.put(version, kinds);
        out.put("names", names);
        return out;
    }

    private static List<String> left(WorldQuestion q) {
        List<String> out = new ArrayList<>();
        q.each(out::add, name -> out.add("refused " + name));
        return out;
    }

    @Test
    void aNameNobodyAnswersForIsAskedOnce() {
        MissingContent.read(saved("1.7.10", "wtest:lost", "wtest:lost"), Map.of("1.7.10", new Lane(m -> {})));
        WorldQuestion q = WorldQuestion.take();
        assertEquals(List.of("item wtest:lost"), left(q));
        assertFalse(q.isRefusal());
        assertTrue(q.message(true).getString().contains("wtest: lost"));
        assertNull(WorldQuestion.take(), "asked once");
    }

    /** An earlier version of the layer gave the item another id: nothing is lost, so nothing is asked and the old id still reads as the item. */
    @Test
    void whatTheLayerRenamedIsNoLoss() {
        MissingContent.read(saved("1.7.10", "wtest:item.thing", "wtest:thing"), Map.of("1.7.10", new Lane(m -> {})));
        assertNull(WorldQuestion.take());
        assertSame(Items.STICK, BuiltInRegistries.ITEM.get(ResourceLocation.parse("wtest:item.thing")));
    }

    @Test
    void whatAModAnswersForIsNotAsked() {
        MissingContent.read(saved("1.7.10", "wtest:moved", "wtest:moved"), Map.of("1.7.10", new Lane(m -> m.target = "minecraft:bone")));
        assertNull(WorldQuestion.take(), "remapped");
        MissingContent.onServerStopped();
        MissingContent.read(saved("1.7.10", "wtest:lost", "wtest:lost"), Map.of("1.7.10", new Lane(m -> m.handled = true)));
        assertNull(WorldQuestion.take(), "ignored");
        MissingContent.read(new CompoundTag(), Map.of("1.7.10", new Lane(m -> {})));
        assertNull(WorldQuestion.take(), "a world without names");
    }

    /** The last mod of a version is gone: its platform is not there to be asked. */
    @Test
    void aVersionWithoutModsIsAskedAboutToo() {
        MissingContent.read(saved("1.12.2", "wtest:lost", "wtest:lost"), Map.of());
        assertEquals(List.of("item wtest:lost"), left(WorldQuestion.take()));
    }

    @Test
    void aRefusedWorldStaysClosedWhateverWasPreset() {
        System.setProperty("fml.queryResult", "confirm");
        MissingContent.read(saved("1.12.2", "wtest:lost", "wtest:lost"), Map.of("1.12.2", new Lane(m -> m.refused = true)));
        WorldQuestion q = WorldQuestion.take();
        assertTrue(q.isRefusal());
        assertFalse(q.askServer(console("/fml confirm\n"), () -> {
            throw new AssertionError("no backup for a world that stays closed");
        }));
    }

    private static ByteArrayInputStream console(String text) {
        return new ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static WorldQuestion question() {
        MissingContent.read(saved("1.7.10", "wtest:lost", "wtest:lost"), Map.of());
        WorldQuestion q = WorldQuestion.take();
        assertNotNull(q);
        return q;
    }

    @Test
    void theServerWaitsForItsConsole() throws Exception {
        var made = new ArrayList<String>();
        WorldQuestion.Backup backup = () -> {
            made.add("zip");
            return Path.of("x.zip");
        };
        var in = console("say hello\n\n/fml confirm\nlist\n");
        assertTrue(question().askServer(in, backup));
        assertEquals(1, made.size());
        assertEquals("list\n", new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), "the rest is the running server's");
        assertTrue(question().askServer(console("fml confirm\r\n"), backup));
        made.clear();
        for (String no : List.of("/fml cancel\n", "fml cancel\n", "/stop\n", "stop\n")) assertFalse(question().askServer(console(no), backup), no);
        assertTrue(made.isEmpty(), "nothing is written before a yes");
        assertFalse(question().askServer(console("/fml confirm\n"), () -> {
            throw new IOException("disk full");
        }), "no backup, no world");
    }

    @Test
    void theAnswerCanBePreset() {
        var made = new ArrayList<String>();
        WorldQuestion.Backup backup = () -> {
            made.add("zip");
            return Path.of("x.zip");
        };
        System.setProperty("fml.queryResult", "confirm");
        assertTrue(question().askServer(console(""), backup));
        assertEquals(1, made.size());
        System.setProperty("fml.queryResult", "cancel");
        assertFalse(question().askServer(console("/fml confirm\n"), backup));
        System.setProperty("fml.queryResult", "confirm");
        System.setProperty("fml.doNotBackup", "true");
        assertTrue(question().askServer(console(""), backup));
        assertEquals(1, made.size());
    }

    @Test
    void theBackupHoldsTheWorld(@TempDir Path dir) throws IOException {
        Path world = Files.createDirectories(dir.resolve("world"));
        Files.writeString(world.resolve("level.dat"), "level");
        Files.writeString(world.resolve("session.lock"), "lock");
        Files.writeString(Files.createDirectories(world.resolve("region")).resolve("r.0.0.mca"), "chunks");
        WorldQuestion.zip(world, Files.createDirectories(dir.resolve("other")));
        WorldQuestion.closed();
        org.junit.jupiter.api.Assertions.assertNull(WorldQuestion.takeBackup(), "the world it was made of stays closed");
        Path zip = WorldQuestion.zip(world, dir);
        assertTrue(zip.getFileName().toString().matches("world-\\d{8}-\\d{6}\\.zip"), zip.toString());
        var names = new TreeSet<String>();
        try (ZipFile f = new ZipFile(zip.toFile())) {
            f.stream().forEach(e -> names.add(e.getName()));
            assertEquals("chunks", new String(f.getInputStream(f.getEntry("world/region/r.0.0.mca")).readAllBytes()));
        }
        assertEquals(new TreeSet<>(List.of("world/level.dat", "world/region/r.0.0.mca")), names);
    }
}
