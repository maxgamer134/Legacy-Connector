package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesRender;

/**
 * A coremod's hook on RenderGlobal.markBlocksForUpdate reads the range the caller asked for: 1.7.10's method (bytecode) only reads its arguments, and
 * reaches its renderers by the coordinates modulo their number, also far outside the view.
 */
public class SectionsDirtyHookTest {
    static final List<String> HEARD = new ArrayList<>();
    static final List<String> MARKED = new ArrayList<>();
    /** The camera's surroundings, three chunks of view. */
    private static final int[] VIEW = {-48, 0, -48, 48, 255, 48};

    public static void heard(int x1, int y1, int z1, int x2, int y2, int z2) {
        HEARD.add(x1 + " " + y1 + " " + z1 + " " + x2 + " " + y2 + " " + z2);
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    /** Marks a range as the shim does; the game's own marking below reports to the site too, as the hooks in it do. */
    private static void mark(int... asked) {
        DirtySections.legacy(asked, VIEW, (x1, y1, z1, x2, y2, z2) -> {
            MARKED.add(x1 + " " + y1 + " " + z1 + " " + x2 + " " + y2 + " " + z2);
            CoremodSitesRender.sectionsDirty(x1 - 1, y1 - 1, z1 - 1, x2 + 1, y2 + 1, z2 + 1);
        });
    }

    @Test
    void aWideRangeIsHeardAsAskedAndOnce() throws Exception {
        heardBy(() -> mark(-512, -10, -512, 512, 300, 512));
        assertEquals(List.of("-512 -10 -512 512 300 512"), HEARD);
        assertEquals(List.of("-48 0 -48 48 255 48"), MARKED);
    }

    @Test
    void aSmallRangeIsHeardAsAsked() throws Exception {
        heardBy(() -> mark(40, 60, 40, 56, 62, 42));
        assertEquals(List.of("40 60 40 56 62 42"), HEARD);
        assertEquals(List.of("40 60 40 48 62 42"), MARKED);
    }

    @Test
    void aRangeOutOfViewIsHeardToo() throws Exception {
        heardBy(() -> mark(1000, 60, 1000, 1002, 62, 1002));
        assertEquals(List.of("1000 60 1000 1002 62 1002"), HEARD);
        assertEquals(List.of(), MARKED);
    }

    @Test
    void theGamesOwnMarkingIsHeardAfterwards() throws Exception {
        heardBy(() -> {
            mark(0, 0, 0, 1, 1, 1);
            HEARD.clear();
            CoremodSitesRender.sectionsDirty(1, 2, 3, 4, 5, 6);
        });
        assertEquals(List.of("1 2 3 4 5 6"), HEARD);
    }

    /** Runs with the hook bound to the site, as a jar's coremod would be, and takes it away again. */
    @SuppressWarnings("unchecked")
    private static void heardBy(Runnable run) throws Exception {
        CoremodSites.Site site = CoremodSitesRender.SECTIONS_DIRTY;
        var modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        var mods = (List<LegacyModRecord>) modsField.get(null);
        var previous = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord("1.7.10", "test", SectionsDirtyHookTest.class.getName(), null, null, meta);
        rec.mainClass = SectionsDirtyHookTest.class;
        Class<?> listedType = Class.forName(CoremodSites.class.getName() + "$Listed");
        var make = listedType.getDeclaredConstructors()[0];
        make.setAccessible(true);
        Object listed = make.newInstance("x#head", SectionsDirtyHookTest.class.getName().replace('.', '/'), "heard", "(IIIIII)V", "");
        var bind = CoremodSites.class.getDeclaredMethod("bind", listedType, Class[].class, boolean.class, Class.class, String.class);
        bind.setAccessible(true);
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        var any = CoremodSites.Site.class.getDeclaredField("any");
        var hooks = CoremodSites.Site.class.getDeclaredField("hooks");
        for (var f : List.of(list, any, hooks)) f.setAccessible(true);
        var offered = new Class<?>[] {int.class, int.class, int.class, int.class, int.class, int.class,
                legacyconnector.v1_7_10.net.minecraft.client.renderer.WorldRenderer.class};
        try {
            mods.clear();
            mods.add(rec);
            Object bound = bind.invoke(null, listed, offered, false, null, null);
            Object array = java.lang.reflect.Array.newInstance(bound.getClass(), 1);
            java.lang.reflect.Array.set(array, 0, bound);
            ((List<Object>) list.get(site)).add(listed);
            any.set(site, true);
            hooks.set(site, array);
            HEARD.clear();
            MARKED.clear();
            run.run();
        } finally {
            ((List<Object>) list.get(site)).remove(listed);
            any.set(site, false);
            hooks.set(site, null);
            mods.clear();
            mods.addAll(previous);
        }
    }
}
