package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** A mod asks for another one that is here only as its release for another Minecraft version. */
class AskedModsTest {
    private record FakeJar(String module, Set<String> ids, String family, Set<String> required, Set<String> classes, Set<String> names) implements AskedMods.Jar {
        @Override
        public boolean has(String c) {
            return classes.contains(c);
        }

        @Override
        public Set<String> packages() {
            Set<String> out = new TreeSet<>();
            for (String c : classes) out.add(c.substring(0, c.lastIndexOf('/')).replace('/', '.'));
            return out;
        }

        @Override
        public Set<String> named(Set<String> mods) {
            Set<String> out = new TreeSet<>();
            for (String c : names) if (AskedMods.owner(c, mods) != null) out.add(c);
            return out;
        }
    }

    private static final FakeJar QUARK_1122 = new FakeJar("quark", Set.of("quark"), "1.12.2", Set.of(), Set.of("vazkii/quark/base/Quark"), Set.of());

    private static FakeJar asker(String family, Set<String> required, String... names) {
        return new FakeJar("aether", Set.of("aether"), family, required, Set.of("com/aetherteam/aether/Aether"), Set.of(names));
    }

    private static List<String> absent(AskedMods.Jar... jars) {
        List<String> out = new ArrayList<>();
        for (AskedMods.Absent a : AskedMods.absent(List.of(jars), c -> c.startsWith("on/the/quark/")))
            out.add(a.asker() + "<-" + a.id() + " " + a.family() + " " + a.missing());
        return out;
    }

    @Test
    void aReleaseWithoutTheNamedClassesIsAbsentForTheAskerOnly() {
        String menu = "org/violetmoon/quark/addons/oddities/inventory/BackpackMenu";
        FakeJar other = new FakeJar("other", Set.of("other"), "1.20.1", Set.of(), Set.of(), Set.of("com/other/Main"));
        List<String> line = List.of("aether<-quark 1.12.2 [" + menu + "]");
        assertEquals(line, absent(QUARK_1122, other, asker("1.20.1", Set.of(), menu, "com/aetherteam/aether/integration/quark/QuarkCompat")));
        assertEquals(line, absent(QUARK_1122, asker("", Set.of(), menu)), "a native mod");
    }

    @Test
    void whatWorksStaysInstalled() {
        String menu = "org/violetmoon/quark/addons/oddities/inventory/BackpackMenu";
        assertEquals(List.of(), absent(QUARK_1122, asker("1.20.1", Set.of(), "vazkii/quark/base/Quark")), "the named classes are there");
        assertEquals(List.of(), absent(QUARK_1122, asker("1.20.1", Set.of())), "no class named: it asks for data");
        assertEquals(List.of(), absent(QUARK_1122, asker("1.20.1", Set.of("quark"), menu)), "the asker requires it");
        assertEquals(List.of(), absent(QUARK_1122, asker("1.20.1", Set.of(), "on/the/quark/Path")), "on the game's class path");
        FakeJar library = new FakeJar("lib", Set.of(), "", Set.of(), Set.of(menu), Set.of());
        assertEquals(List.of(), absent(QUARK_1122, library, asker("1.20.1", Set.of(), menu)), "in a file of its own");
        FakeJar quark1201 = new FakeJar("quark", Set.of("quark"), "1.20.1", Set.of(), Set.of(), Set.of());
        assertEquals(List.of(), absent(quark1201, asker("1.20.1", Set.of(), menu)), "the same version family");
        assertEquals(1, absent(quark1201, asker("", Set.of(), menu)).size(), "a native asker and a 1.20.1 release");
        FakeJar nativeQuark = new FakeJar("quark", Set.of("quark"), "", Set.of(), Set.of(), Set.of());
        assertEquals(List.of(), absent(nativeQuark, asker("1.20.1", Set.of(), menu)), "a native release is not judged");
        assertEquals(List.of(), absent(QUARK_1122, new FakeJar("old", Set.of("old"), "1.7.10", Set.of(), Set.of(), Set.of(menu))), "1.7.10 mods ask the shim's loader");
    }

    @Test
    void theLayerAndItsAddonsMeanTheHostedMods() {
        String event = "vazkii/quark/api/GoneEvent";
        assertEquals(1, absent(QUARK_1122, asker("", Set.of(), event)).size());
        assertEquals(List.of(), absent(QUARK_1122, asker("", Set.of("legacyconnector"), event)), "an addon");
        assertEquals(List.of(), absent(QUARK_1122, new FakeJar("legacyconnector", Set.of("legacyconnector"), "", Set.of(), Set.of(), Set.of(event))));
        assertEquals(1, absent(QUARK_1122, asker("1.20.1", Set.of("legacyconnector"), event)).size(), "every translated jar depends on the layer");
    }

    @Test
    void aClassBelongsToTheModItsPackageIsNamedAfter() {
        Set<String> names = Set.of("quark", "bloodmagic");
        assertEquals("quark", AskedMods.owner("vazkii/quark/api/IModule", names));
        assertEquals("quark", AskedMods.owner("org/violetmoon/quark/base/Quark", names));
        assertEquals("quark", AskedMods.owner("dev/author/mods/quark/Quark", names));
        assertEquals("bloodmagic", AskedMods.owner("wayoftime/blood_magic/Main", names));
        assertNull(AskedMods.owner("com/other/pack/quark/QuarkThing", names), "too deep: another mod's package");
        assertNull(AskedMods.owner("other/compat/quark/QuarkThing", names), "another mod's connection to it");
        assertNull(AskedMods.owner("com/other/Quark", names), "a class of that name");
    }

    @Test
    void anAuthorOfTheModsNameHasOtherMods() {
        Set<String> emi = Set.of("dev.emi.emi", "dev.emi.emi.api");
        assertTrue(AskedMods.authors("dev/emi/trinkets/api/SlotReference", "emi", emi));
        assertFalse(AskedMods.authors("dev/emi/emi/api/neoforge/NeoForgeEmiStack", "emi", emi));
        assertFalse(AskedMods.authors("org/violetmoon/quark/base/Quark", "quark", Set.of("vazkii.quark.base")), "the mod has no such package");
        assertFalse(AskedMods.authors("vazkii/quark/content/Thing", "quark", Set.of("vazkii.quark.base")), "a package of the mod that is gone");
        FakeJar hosted = new FakeJar("emi", Set.of("emi"), "1.7.10", Set.of(), Set.of("dev/emi/emi/EmiMain"), Set.of());
        assertEquals(List.of(), absent(hosted, asker("1.20.1", Set.of(), "dev/emi/trinkets/api/SlotReference", "dev/emi/emi/EmiMain")));
        assertEquals(1, absent(hosted, asker("1.20.1", Set.of(), "dev/emi/emi/api/EmiGone")).size());
    }

    @Test
    void theNamedClassesComeFromTheConstantPool() {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "a/B", null, "org/violetmoon/quark/Parent", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_STATIC, "x", "()V", null, null);
        m.visitCode();
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "org/violetmoon/quark/Called", "y", "()V", false);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitTypeInsn(Opcodes.ANEWARRAY, "[Lorg/violetmoon/quark/Held;");
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.LCONST_0);
        m.visitInsn(Opcodes.POP2);
        m.visitLdcInsn("org/violetmoon/quark/OnlyText");
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(2, 0);
        m.visitEnd();
        w.visitEnd();
        Set<String> out = new TreeSet<>();
        AskedMods.named(w.toByteArray(), Set.of("quark"), out);
        assertEquals(Set.of("org/violetmoon/quark/Parent", "org/violetmoon/quark/Called", "org/violetmoon/quark/Held"), out);
    }

    // ---- who asks

    private static final class Asker {
        static boolean itself(Map<String, String> mods) {
            return mods.containsKey("quark");
        }

        static boolean throughALibrary(Map<String, String> mods) {
            return Library.isModLoaded(mods, "quark");
        }

        static boolean libraryForItself(Map<String, String> mods) {
            return Library.register(mods);
        }

        static boolean isModLoaded(Map<String, String> mods, String id) {
            return mods.containsKey(id);
        }

        static boolean onText(Map<String, String> mods, String text) {
            return text.isEmpty() || mods.containsKey("quark");
        }

        static boolean throughItsOwnHelper(Map<String, String> mods) {
            return isModLoaded(mods, "quark");
        }

        static boolean inALambda(Map<String, String> mods) {
            return java.util.Optional.of("quark").map(mods::containsKey).orElseThrow();
        }
    }

    private static final class Library {
        static boolean isModLoaded(Map<String, String> mods, String id) {
            return mods.get(id) != null;
        }

        static boolean throughTheAskers(Map<String, String> mods) {
            return Asker.isModLoaded(mods, "quark");
        }

        static boolean callsTheAsker(Map<String, String> mods) {
            return Asker.onText(mods, "text");
        }

        static boolean register(Map<String, String> mods) {
            return mods.containsKey("quark");
        }

        static boolean handler$zza000$aether$render(Map<String, String> mods) {
            return mods.containsKey("quark");
        }

        static boolean handler$zza000$other$render(Map<String, String> mods) {
            return mods.containsKey("quark");
        }
    }

    @Test
    void onlyTheAskerHearsNo() {
        Function<Class<?>, String> modules = c -> c == Asker.class ? "aether" : c == Library.class ? "library" : null;
        var absent = List.of(new AskedMods.Absent("aether", "aether", "quark", "1.12.2", Set.of("x/Y")));
        Map<String, String> mods = AskedMods.Answers.of(new HashMap<>(Map.of("quark", "Quark", "curios", "Curios")), absent, modules);
        assertFalse(Asker.itself(mods));
        assertFalse(Asker.throughALibrary(mods), "a library's isModLoaded(String)");
        assertFalse(Asker.inALambda(mods));
        assertFalse(Asker.throughItsOwnHelper(mods));
        assertTrue(Library.throughTheAskers(mods), "the asker is the library here, and another mod asks through it");
        assertFalse(Library.callsTheAsker(mods), "the asker's method takes text, and asks for a mod it names itself");
        Map<String, String> game = AskedMods.Answers.of(Map.of("quark", "Q"), absent, c -> c == Asker.class ? "aether" : "minecraft");
        assertTrue(game.containsKey("quark"));
        assertFalse(Asker.isModLoaded(game, "quark"), "the game calls the asker's helper");
        assertFalse(Library.handler$zza000$aether$render(mods), "its mixin in another mod's class");
        assertTrue(Library.handler$zza000$other$render(mods), "another mod's mixin");
        assertTrue(Asker.libraryForItself(mods), "the library asks for itself");
        assertTrue(mods.containsKey("quark"), "anybody else");
        assertEquals("Quark", mods.get("quark"));
        assertEquals("Curios", mods.get("curios"));
        assertFalse(mods.containsKey("nothere"));
        assertFalse(mods.containsKey(null));
        assertEquals(Set.of("quark", "curios"), mods.keySet(), "the list itself stays whole");
        Map<String, String> second = ((AskedMods.Answers<String>) mods).apply(Map.of("quark", "Q"));
        assertFalse(Asker.itself(second), "the same answers in front of the mod list's map");
        assertTrue(Library.register(second));
    }

    @Test
    void theCacheKnowsAFileForTheSameModsOnly(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("cache/asked-mods.txt");
        AskedMods.Cache c = new AskedMods.Cache(file);
        assertEquals(Set.of("q/A", "q/B"), c.get("jar1", Set.of("q"), () -> new TreeSet<>(Set.of("q/A", "q/B"))));
        assertEquals(Set.of(), c.get("jar2", Set.of("q"), Set::of));
        assertEquals(Set.of(), c.get("unread", Set.of("q"), () -> null));
        c.write();
        assertTrue(Files.isRegularFile(file));
        AskedMods.Cache again = new AskedMods.Cache(file);
        assertEquals(Set.of("q/A", "q/B"), again.get("jar1", Set.of("q"), () -> { throw new AssertionError("read again"); }));
        assertEquals(Set.of(), again.get("jar2", Set.of("q"), () -> { throw new AssertionError("read again"); }));
        assertEquals(Set.of("r/A"), again.get("jar1", Set.of("r"), () -> Set.of("r/A")), "asked for other mods");
        assertEquals(Set.of("q/C"), again.get("unread", Set.of("q"), () -> Set.of("q/C")), "what could not be read is not kept");
    }
}
