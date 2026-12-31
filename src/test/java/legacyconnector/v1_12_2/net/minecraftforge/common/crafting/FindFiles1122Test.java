package legacyconnector.v1_12_2.net.minecraftforge.common.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.DummyModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.IModFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** Forge's CraftingHelper.findFiles: only the file of the mod it is given, folders too, and an unanswered callback is a no. */
class FindFiles1122Test {
    private static final String ID = "findfilesmod";
    @TempDir
    Path dir;
    private ClassLoader before;
    private List<LegacyModRecord> mods, modsBefore;

    /** The modern container of the hosted mod. */
    private static final class Host extends ModContainer {
        Host(IModInfo info) {
            super(info);
        }

        @Override
        public net.neoforged.bus.api.IEventBus getEventBus() {
            return null;
        }
    }

    private static <T> T answering(Class<T> type, String method, java.util.function.Function<Object[], Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, m, args) -> {
            if (m.getName().equals(method)) return answer.apply(args);
            if (m.getName().equals("getModId") || m.getName().equals("getNamespace")) return ID;
            return m.getReturnType() == boolean.class ? (Object) false : m.getReturnType() == int.class ? (Object) 0 : null;
        }));
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void twoJars() throws Exception {
        for (String file : List.of("own/assets/" + ID + "/recipes/a.json", "own/assets/" + ID + "/recipes/sub/b.json", "other/assets/" + ID + "/recipes/c.json",
                "other/assets/" + ID + "/extra/d.json")) {
            Path p = dir.resolve(file);
            Files.createDirectories(p.getParent());
            Files.writeString(p, "{}");
        }
        IModFile file = answering(IModFile.class, "findResource", args -> dir.resolve("own").resolve(String.join("/", (String[]) args[0])));
        IModFileInfo owning = answering(IModFileInfo.class, "getFile", args -> file);
        var field = LegacyMods.class.getDeclaredField("MODS");
        field.setAccessible(true);
        mods = (List<LegacyModRecord>) field.get(null);
        modsBefore = new ArrayList<>(mods);
        mods.clear();
        mods.add(new LegacyModRecord("1.12.2", ID, "example.Main", new Host(answering(IModInfo.class, "getOwningFile", args -> owning)), null, null));
        before = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(
                new URLClassLoader(new URL[] {dir.resolve("own").toUri().toURL(), dir.resolve("other").toUri().toURL()}, before));
    }

    @AfterEach
    void restore() throws Exception {
        ((URLClassLoader) Thread.currentThread().getContextClassLoader()).close();
        Thread.currentThread().setContextClassLoader(before);
        mods.clear();
        mods.addAll(modsBefore);
    }

    private static DummyModContainer container(String id) {
        var meta = new ModMetadata();
        meta.modId = id;
        return new DummyModContainer(meta);
    }

    @Test
    void onlyTheModsOwnFileIsVisited() {
        var seen = new ArrayList<String>();
        assertTrue(CraftingHelper.findFiles(container(ID), "assets/" + ID + "/recipes", null, (root, file) -> seen.add(root.relativize(file).toString().replace('\\', '/'))));
        seen.sort(null);
        assertEquals(List.of("", "a.json", "sub", "sub/b.json"), seen);
        // the folder is only in the other jar
        assertFalse(CraftingHelper.findFiles(container(ID), "assets/" + ID + "/extra", null, (root, file) -> true));
        assertTrue(CraftingHelper.findFiles(container(ID), "assets/" + ID + "/extra", null, (root, file) -> true, true));
    }

    /** Patchouli finds a book's folder by the text "/assets" in the path; a mod's file answers with paths that do not begin with a slash. */
    @Test
    void pathsInAJarBeginAtItsRoot() throws Exception {
        try (var jar = java.nio.file.FileSystems.newFileSystem(dir.resolve("own.jar"), java.util.Map.of("create", "true"))) {
            Path book = jar.getPath("/assets/" + ID + "/books/guide/book.json");
            Files.createDirectories(book.getParent());
            Files.writeString(book, "{}");
            IModFile file = answering(IModFile.class, "findResource", args -> jar.getPath(String.join("/", (String[]) args[0])));
            IModFileInfo owning = answering(IModFileInfo.class, "getFile", args -> file);
            mods.clear();
            mods.add(new LegacyModRecord("1.12.2", ID, "example.Main", new Host(answering(IModInfo.class, "getOwningFile", args -> owning)), null, null));
            var seen = new ArrayList<String>();
            assertTrue(CraftingHelper.findFiles(container(ID), "assets/" + ID + "/books", root -> seen.add(root.toString()),
                    (root, path) -> seen.add(root.relativize(path) + " in " + path)));
            String folder = "/assets/" + ID + "/books";
            assertEquals(List.of(folder, " in " + folder, "guide in " + folder + "/guide", "guide/book.json in " + folder + "/guide/book.json"), seen);
        }
    }

    @Test
    void whatTheCallbacksSayCounts() {
        int[] asked = {0};
        assertFalse(CraftingHelper.findFiles(container(ID), "assets/" + ID + "/recipes", root -> null, (root, file) -> asked[0]++ >= 0));
        assertEquals(0, asked[0], "no answer about the root is a no");
        assertFalse(CraftingHelper.findFiles(container(ID), "assets/" + ID + "/recipes", root -> true, (root, file) -> asked[0]++ < 0));
        assertEquals(1, asked[0], "the first no ends it");
        assertFalse(CraftingHelper.findFiles(container(ID), "assets/" + ID + "/recipes", null, (root, file) -> asked[0]++ > 1, false, true));
        assertEquals(5, asked[0], "all of them, and a no at the end");
        assertTrue(CraftingHelper.findFiles(container("minecraft"), "assets/minecraft/recipes", null, (root, file) -> false));
    }

    /** The short forms, without a mod: a folder that is not there is a failure unless said otherwise, and the first failure ends the walk. */
    @Test
    void theShortForms(@TempDir Path jar) throws Exception {
        Path folder = Files.createDirectories(jar.resolve("assets/coils/patterns"));
        for (String name : new String[] {"a.json", "b.json", "c.json"}) Files.writeString(folder.resolve(name), "{}");
        var outer = Thread.currentThread().getContextClassLoader();
        try (var loader = new URLClassLoader(new URL[] {jar.toUri().toURL()}, null)) {
            Thread.currentThread().setContextClassLoader(loader);
            var seen = new java.util.TreeSet<String>();
            assertTrue(CraftingHelper.findFiles(null, "assets/coils/patterns", null, (root, file) -> seen.add(root.relativize(file).toString())));
            assertEquals("[, a.json, b.json, c.json]", seen.toString());
            assertFalse(CraftingHelper.findFiles(null, "assets/coils/none", null, (root, file) -> true));
            assertFalse(CraftingHelper.findFiles(null, "assets/coils/none", null, (root, file) -> true, false));
            assertTrue(CraftingHelper.findFiles(null, "assets/coils/none", null, (root, file) -> true, true));
            int[] walked = {0};
            assertFalse(CraftingHelper.findFiles(null, "assets/coils/patterns", null, (root, file) -> ++walked[0] > 9, true));
            assertEquals(1, walked[0]);
        } finally {
            Thread.currentThread().setContextClassLoader(outer);
        }
    }
}
