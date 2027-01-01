package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.OwnTweaker1710;

/** The run time's side of 1.7.10 mods' mixins and tweakers. */
class Mixins1710RunTimeTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The loader decides by the index whether a mixin's handler runs at a place: a key it does not see would have the handler applied elsewhere or reported lost. */
    @Test
    void theIndexNamesEveryPlace() throws Exception {
        Set<String> index;
        try (var in = CoremodSites.class.getClassLoader().getResourceAsStream("legacyconnector/shim-index.txt")) {
            index = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().filter(l -> l.startsWith("H ")).map(l -> l.substring(2)).collect(Collectors.toSet());
        }
        assertTrue(index.size() > 200, "places in the index: " + index.size());
        Path folder = Path.of(CoremodSites.class.getProtectionDomain().getCodeSource().getLocation().toURI()).resolve(CoremodSites.class.getPackageName().replace('.', '/'));
        Set<Object> sites = Collections.newSetFromMap(new IdentityHashMap<>()), seen = Collections.newSetFromMap(new IdentityHashMap<>());
        int loaded = 0;
        try (var files = Files.list(folder)) {
            for (Path f : files.toList()) {
                String name = f.getFileName().toString();
                if (!name.matches("CoremodSites[\\w$]*\\.class")) continue;
                Class<?> type = Class.forName(CoremodSites.class.getPackageName() + "." + name.substring(0, name.length() - 6), false, CoremodSites.class.getClassLoader());
                for (Field field : type.getDeclaredFields()) {
                    // the list of all places holds those of the other versions as well, once a test has loaded them
                    if (!Modifier.isStatic(field.getModifiers()) || !keepsSites(field.getType()) || type == CoremodSites.class && field.getName().equals("SITES")) continue;
                    field.setAccessible(true);
                    sites(field.get(null), sites, seen);
                }
                loaded++;
            }
        }
        assertTrue(loaded > 5, "classes with places: " + loaded);
        assertTrue(sites.size() > 340, "places of 1.7.10: " + sites.size());
        var keys = CoremodSites.Site.class.getDeclaredField("keys");
        keys.setAccessible(true);
        Set<String> missing = new TreeSet<>();
        for (Object site : sites) {
            for (String key : (String[]) keys.get(site)) {
                String plain = key.startsWith("=") ? key.substring(1) : key;
                // (a key marked ^ is another name of the start, for coremods whose hook stands after the load of its own argument)
                if (plain.contains("#swapped:") || plain.startsWith(CoremodHookIndex.REAL_KEY_ONLY) || !plain.startsWith("net/minecraft") && !plain.startsWith("cpw/mods/fml")) continue;
                if (!index.contains(plain.replaceFirst("@\\d+$", ""))) missing.add(plain); // a later one of the same places goes by the first one's name
            }
        }
        assertEquals(Set.of(), missing);
    }

    private static boolean keepsSites(Class<?> type) {
        return type.getName().startsWith(CoremodSites.class.getName()) || Object[].class.isAssignableFrom(type) || Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type);
    }

    /** The places a class keeps in its fields: alone, in lists, or in objects of its own. */
    private static void sites(Object value, Set<Object> sites, Set<Object> seen) throws IllegalAccessException {
        if (value == null || !seen.add(value)) return;
        if (value instanceof CoremodSites.Site) sites.add(value);
        else if (value instanceof Object[] all) for (Object o : all) sites(o, sites, seen);
        else if (value instanceof Collection<?> all) for (Object o : all) sites(o, sites, seen);
        else if (value instanceof Map<?, ?> all) for (Object o : all.values()) sites(o, sites, seen);
        else if (value.getClass().getName().startsWith(CoremodSites.class.getName())) {
            for (Field field : value.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) continue;
                field.setAccessible(true);
                sites(field.get(value), sites, seen);
            }
        }
    }

    @Test
    void theManifestsTweakersRunInTheirOrderAndAFailingOneIsLeft(@TempDir Path dir) throws Exception {
        URL[] jars = new URL[2];
        String[] lists = {OwnTweaker1710.Second.class.getName() + "\n5", OwnTweaker1710.class.getName() + "\n-1"};
        for (int i = 0; i < 2; i++) {
            Path list = dir.resolve("mod" + i + "/META-INF/legacyconnector-tweaker.txt");
            Files.createDirectories(list.getParent());
            Files.writeString(list, lists[i]);
            jars[i] = dir.resolve("mod" + i).toUri().toURL();
        }
        OwnTweaker1710.CALLS.clear();
        try (var loader = new URLClassLoader(jars, getClass().getClassLoader())) {
            CoreModPlugins.runTweakers(loader, new File("game"));
        }
        assertEquals(List.of("options game", "loader", "second"), OwnTweaker1710.CALLS);
    }

    @Test
    void aFailedHandlerIsRemembered() {
        assertFalse(MixinFaults.failed("Some.handler"));
        MixinFaults.told(new NullPointerException("nothing there"), "Some.handler");
        MixinFaults.told(new NullPointerException("nothing there"), "Some.handler");
        assertTrue(MixinFaults.failed("Some.handler"));
    }
}
