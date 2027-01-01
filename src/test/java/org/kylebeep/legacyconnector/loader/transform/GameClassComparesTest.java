package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.v1_12_2.client.ModernScreens1122;
import org.kylebeep.legacyconnector.v1_7_10.client.ModernViews1710;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import testmod1122.OwnTitle1122;
import testmod1710.OwnTitle1710;

/**
 * What an old mod learns when it asks for exactly a class of the game ({@code gui.getClass() == GuiMainMenu.class}) and the object is the layer's stand-in:
 * {@link Mod} is translated by {@link GameClassCompares} and run.
 */
class GameClassComparesTest {
    /** The questions as mods write them, the 1.12.2 and the 1.7.10 class side by side. */
    public static class Mod {
        static final Map<Class<?>, String> NAMES = new HashMap<>();
        static final Set<Class<?>> SET = Set.of(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class, legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu.class);
        static final List<Class<?>> LIST = new ArrayList<>(SET);
        static final Multimap<Class<?>, String> MANY = ArrayListMultimap.create();

        static {
            for (Class<?> c : SET) {
                NAMES.put(c, "menu");
                MANY.put(c, "menu");
            }
        }

        public static boolean same(Object o) {
            return o.getClass() == legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class || o.getClass() == legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu.class;
        }

        public static boolean sameTurned(Object o) {
            return legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class == o.getClass() || legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu.class == o.getClass();
        }

        public static boolean notOther(Object o) {
            return !(o.getClass() != legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class && o.getClass() != legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu.class);
        }

        public static boolean equal(Object o) {
            return o.getClass().equals(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class) || legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu.class.equals(o.getClass());
        }

        public static boolean equalOrNull(Object o) {
            return Objects.equals(o.getClass(), legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class)
                    || com.google.common.base.Objects.equal(legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu.class, o.getClass());
        }

        public static boolean keptInAVariable(Object o) {
            Class<?> c = o == null ? null : o.getClass();
            if (c == null) return false;
            return c == legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class || c == legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu.class;
        }

        private static boolean isMenu(Class<?> type) {
            return type == legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class || type.equals(legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu.class);
        }

        public static boolean asAParameter(Object o) {
            return isMenu(o.getClass());
        }

        public static boolean fromAList(Object o) {
            for (Class<?> c : LIST) if (c == o.getClass()) return true;
            return false;
        }

        public static boolean fromAnArray(Object o) {
            for (Class<?> c : LIST.toArray(new Class<?>[0])) if (o.getClass() == c) return true;
            return false;
        }

        public static boolean mapKey(Object o) {
            return "menu".equals(NAMES.get(o.getClass()));
        }

        public static boolean mapContains(Object o) {
            return NAMES.containsKey(o.getClass());
        }

        public static boolean mapOrDefault(Object o) {
            return !NAMES.getOrDefault(o.getClass(), "none").equals("none");
        }

        public static boolean setContains(Object o) {
            return SET.contains(o.getClass());
        }

        public static boolean listIndex(Object o) {
            return LIST.indexOf(o.getClass()) >= 0;
        }

        public static boolean manyValues(Object o) {
            return MANY.get(o.getClass()).size() == 1;
        }

        /** Two objects asked whether they are of one class. */
        public static boolean oneKind(Object a, Object b) {
            return a.getClass() == b.getClass();
        }

        private static boolean one(Class<?> a, Class<?> b) {
            return a == b;
        }

        public static boolean oneKindAsParameters(Object a, Object b) {
            return one(a.getClass(), b.getClass());
        }

        /** The menu's class is taken out again; how many are left of two. */
        public static int takenOut(Object o) {
            List<Class<?>> list = new ArrayList<>(SET);
            Set<Class<?>> set = new java.util.HashSet<>(SET);
            Map<Class<?>, String> map = new HashMap<>(NAMES), pairs = new HashMap<>(NAMES);
            Multimap<Class<?>, String> many = ArrayListMultimap.create(MANY), entries = ArrayListMultimap.create(MANY);
            if (!entries.containsEntry(o.getClass(), "menu")) return -1;
            list.remove(o.getClass());
            set.remove(o.getClass());
            map.remove(o.getClass());
            pairs.remove(o.getClass(), "menu");
            many.removeAll(o.getClass());
            entries.remove(o.getClass(), "menu");
            int left = list.size();
            return set.size() == left && map.size() == left && pairs.size() == left && many.size() == left && entries.size() == left ? left : -2;
        }

        // what stays as it is

        public static Object classOf(Object o) {
            return o.getClass();
        }

        public static boolean own(Object o) {
            return o.getClass() == OwnTitle1122.class || o.getClass() == OwnTitle1710.class;
        }

        public static String specialFirst(Object o) {
            Map<Class<?>, String> map = new HashMap<>(NAMES);
            map.put(o.getClass(), "itself");
            return map.get(o.getClass());
        }

        public static boolean nullReceiver(Class<?> c) {
            return c.equals(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class);
        }
    }

    private static Class<?> mod1122, mod1710;
    private static int changed;

    private static Class<?> translated(LegacyVersion version) throws Exception {
        String name = Mod.class.getName();
        ClassNode node = new ClassNode();
        try (var in = Mod.class.getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
            new ClassReader(in.readAllBytes()).accept(node, 0);
        }
        changed = GameClassCompares.apply(node, version);
        ClassWriter w = MethodMaximums.writer(node); // as the loader writes it: the mod's own frames, no computing
        node.accept(w);
        byte[] bytes = w.toByteArray();
        ClassLoader loader = new ClassLoader(GameClassComparesTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String n, boolean resolve) throws ClassNotFoundException {
                if (!n.equals(name)) return super.loadClass(n, resolve);
                Class<?> c = findLoadedClass(n);
                return c != null ? c : defineClass(n, bytes, 0, bytes.length);
            }
        };
        return Class.forName(name, true, loader);
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        mod1122 = translated(LegacyVersion.V1_12_2);
        mod1710 = translated(LegacyVersion.V1_7_10);
    }

    /** Only its class is asked for, so no screen is made. */
    private static Object bare(Class<?> type) throws Exception {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
    }

    private static Object ask(Class<?> mod, String question, Object... about) throws Exception {
        for (var m : mod.getMethods()) if (m.getName().equals(question)) return m.invoke(null, about);
        throw new NoSuchMethodException(question);
    }

    @ParameterizedTest
    @ValueSource(strings = {"same", "sameTurned", "notOther", "equal", "equalOrNull", "keptInAVariable", "asAParameter", "fromAList", "fromAnArray", "mapKey", "mapContains", "mapOrDefault",
            "setContains", "listIndex", "manyValues"})
    void aStandInIsTheClassItStandsFor(String question) throws Exception {
        assertNotSame(Mod.class, mod1122);
        assertEquals(true, ask(mod1122, question, bare(ModernScreens1122.MainMenuView.class)), "1.12.2");
        assertEquals(true, ask(mod1710, question, bare(ModernViews1710.MainMenu.class)), "1.7.10");
    }

    /** Both directions of the old answer, in both versions: what was true stays true, and a mod's own subclass, another stand-in or any other object stays false. */
    @ParameterizedTest
    @ValueSource(strings = {"same", "sameTurned", "notOther", "equal", "equalOrNull", "keptInAVariable", "asAParameter", "fromAList", "fromAnArray", "mapKey", "mapContains", "mapOrDefault",
            "setContains", "listIndex", "manyValues"})
    void theOldAnswersStay(String question) throws Exception {
        for (Class<?> mod : List.of(mod1122, mod1710)) {
            for (Class<?> itself : List.of(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class, legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu.class)) {
                assertEquals(true, ask(mod, question, bare(itself)), "the class itself: " + itself.getName());
            }
            for (Class<?> other : List.of(OwnTitle1122.class, OwnTitle1710.class, ModernScreens1122.ChatView.class, ModernViews1710.Options.class, String.class)) {
                assertEquals(false, ask(mod, question, bare(other)), other.getName());
            }
        }
    }

    @Test
    void everyOtherQuestionIsAnsweredAsBefore() throws Exception {
        Object menu = bare(ModernScreens1122.MainMenuView.class), plain = bare(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class);
        assertSame(ModernScreens1122.MainMenuView.class, ask(mod1122, "classOf", menu));
        assertEquals(true, ask(mod1122, "own", new Object[] {bare(OwnTitle1122.class)}));
        assertEquals(false, ask(mod1122, "own", menu));
        assertEquals("itself", ask(mod1122, "specialFirst", menu));
        assertTrue(assertThrows(InvocationTargetException.class, () -> ask(mod1122, "nullReceiver", new Object[] {null})).getCause() instanceof NullPointerException);
    }

    /** The old game's menu and a mod's plain one were both a {@code GuiMainMenu}; a mod's subclass, or another screen, was not. */
    @Test
    void twoObjectsOfOneClass() throws Exception {
        Object menu = bare(ModernScreens1122.MainMenuView.class), plain = bare(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class);
        for (String question : List.of("oneKind", "oneKindAsParameters")) {
            assertEquals(true, ask(mod1122, question, menu, plain), question);
            assertEquals(true, ask(mod1122, question, plain, menu), question);
            assertEquals(true, ask(mod1122, question, menu, bare(ModernScreens1122.MainMenuView.class)), question);
            assertEquals(true, ask(mod1122, question, bare(OwnTitle1122.class), bare(OwnTitle1122.class)), question);
            assertEquals(false, ask(mod1122, question, menu, bare(OwnTitle1122.class)), question);
            assertEquals(false, ask(mod1122, question, menu, bare(ModernScreens1122.ChatView.class)), question);
            assertEquals(false, ask(mod1122, question, menu, "menu"), question);
        }
    }

    @Test
    void aStandInTakesItsClassOut() throws Exception {
        assertEquals(1, ask(mod1122, "takenOut", bare(ModernScreens1122.MainMenuView.class)));
        assertEquals(1, ask(mod1710, "takenOut", bare(ModernViews1710.MainMenu.class)));
        assertEquals(1, ask(mod1122, "takenOut", bare(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu.class)));
        assertEquals(-1, ask(mod1122, "takenOut", bare(OwnTitle1122.class)));
    }

    @Test
    void theVersionsWhoseShimsHaveStandIns() throws Exception {
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_12_2, LegacyVersion.V1_8_9, LegacyVersion.V1_7_10, LegacyVersion.V1_6_4, LegacyVersion.V1_2_5}) {
            translated(v);
            assertTrue(changed > 15, v + ": " + changed);
        }
        translated(LegacyVersion.V1_20_1);
        assertEquals(0, changed);
        assertFalse((Boolean) Mod.class.getMethod("same", Object.class).invoke(null, bare(ModernScreens1122.MainMenuView.class)), "untranslated");
    }
}
