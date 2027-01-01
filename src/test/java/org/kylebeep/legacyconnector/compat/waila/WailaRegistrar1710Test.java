package org.kylebeep.legacyconnector.compat.waila;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaBlockDecorator;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaCommonAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaDataProvider;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaEntityProvider;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaTooltipRenderer;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.SpecialChars;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.impl.ModuleRegistrar;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.impl.TipList;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** What mods find in Waila's own registrar, and the messages Waila took. */
class WailaRegistrar1710Test {
    @BeforeAll
    static void boot(@TempDir Path gameDir) {
        GameForTests.boot();
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
    }

    @AfterEach
    void nothingStays() {
        WailaBridge.INSTANCE.body.byClass.remove(CharSequence.class);
        WailaBridge.INSTANCE.body.byClass.remove(String.class);
        WailaBridge.INSTANCE.entityNbt.byClass.remove(String.class);
        WailaBridge.INSTANCE.decorators.clear();
    }

    private static <T> T nothing(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(WailaRegistrar1710Test.class.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> switch (method.getName()) {
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> "provider";
            default -> null;
        }));
    }

    @Test
    void theRegistrarSaysWhatIsRegistered() {
        var reg = ModuleRegistrar.instance();
        IWailaDataProvider any = nothing(IWailaDataProvider.class), text = nothing(IWailaDataProvider.class);
        assertFalse(reg.hasBodyProviders("block"));
        reg.registerBodyProvider(any, CharSequence.class);
        reg.registerBodyProvider(text, String.class);
        reg.registerBodyProvider(text, String.class);
        assertTrue(reg.hasBodyProviders("block"));
        assertFalse(reg.hasBodyProviders(1));
        assertFalse(reg.hasTailProviders("block"));
        assertEquals(List.of(List.of(any), List.of(text)), new ArrayList<>(reg.getBodyProviders("block").values()));
        assertEquals(List.of(List.of(any)), new ArrayList<>(reg.getBodyProviders(new StringBuilder()).values()));

        IWailaEntityProvider entity = nothing(IWailaEntityProvider.class);
        reg.registerNBTProvider(entity, String.class);
        assertTrue(reg.hasNBTEntityProviders("entity"));
        assertFalse(reg.hasBodyEntityProviders("entity"));
        assertEquals(List.of(List.of(entity)), new ArrayList<>(reg.getNBTEntityProviders("entity").values()));
    }

    @Test
    void whatAModTakesOutOfTheTableIsNotAskedAnyMore() {
        var reg = ModuleRegistrar.instance();
        IWailaDataProvider provider = nothing(IWailaDataProvider.class);
        reg.registerBodyProvider(provider, String.class);
        assertTrue(WailaBridge.INSTANCE.body.stream().anyMatch(r -> r.provider() == provider));
        reg.bodyBlockProviders.get(String.class).remove(provider);
        assertFalse(WailaBridge.INSTANCE.body.stream().anyMatch(r -> r.provider() == provider));
    }

    @Test
    void theFirstRendererOfANameStays() {
        record Box(int width) implements IWailaTooltipRenderer {
            @Override
            public Dimension getSize(String[] params, IWailaCommonAccessor accessor) {
                return new Dimension(width, 1);
            }

            @Override
            public void draw(String[] params, IWailaCommonAccessor accessor) {
            }
        }
        var reg = ModuleRegistrar.instance();
        Box first = new Box(1);
        reg.registerTooltipRenderer("test.box", first);
        reg.registerTooltipRenderer("test.box", new Box(2));
        assertSame(first, reg.getTooltipRenderer("test.box"));
        assertNull(reg.getTooltipRenderer("test.unknown"));
        assertTrue(reg.getTooltipRenderer("waila.health") != null);
    }

    @Test
    void drawingStartsWithTheFirstDecorator() {
        int[] started = {0};
        WailaBridge.INSTANCE.whenDecorated(() -> started[0]++);
        assertEquals(0, started[0]);
        IWailaBlockDecorator decorator = nothing(IWailaBlockDecorator.class);
        ModuleRegistrar.instance().registerDecorator(decorator, String.class);
        ModuleRegistrar.instance().registerDecorator(decorator, CharSequence.class);
        assertEquals(1, started[0]);
        assertTrue(ModuleRegistrar.instance().hasBlockDecorator("block"));
    }

    @Test
    void theValuesOfARendererMarkAreReadInBothSpellings() {
        assertArrayEquals(new String[] {"1", "a, b"}, values(SpecialChars.getRenderString("test.box", "1", "a, b")));
        assertArrayEquals(new String[] {"1", "2"}, values(SpecialChars.RENDER + "{test.box,1,2}"));
        assertArrayEquals(new String[] {""}, values(SpecialChars.RENDER + "{test.box}"));
    }

    private static String[] values(String line) {
        var render = SpecialChars.patternRender.matcher("before " + line + " after");
        assertTrue(render.find());
        assertEquals("test.box", render.group("name"));
        return SpecialChars.mcc$values(render);
    }

    @Test
    void anOptionCanBeSentAsAMessage() {
        FMLInterModComms.mcc$receive("Waila", "addconfig", "A 1.7.10 Mod$$a_1710_mod.option$$An option", "test");
        FMLInterModComms.mcc$receive("Waila", "addconfig", "A 1.7.10 Mod$$no text", "test");
        WailaBridge.processRegistrations();
        assertEquals(java.util.Map.of("a_1710_mod.option", "An option"), WailaBridge.INSTANCE.getConfigKeys("A 1.7.10 Mod"));
    }

    @Test
    void theTagsOfALineAreJoinedWithCommas() {
        var tips = new TipList<String, String>();
        tips.add("line", "one");
        assertEquals("one", tips.getTagsAsString("line"));
        tips.addTag("line", "two");
        assertEquals(java.util.Set.of("one", "two"), java.util.Set.of(tips.getTagsAsString("line").split(",")));
        var newer = new legacyconnector.v1_12_2.mcp.mobius.waila.api.impl.TipList<String, String>();
        newer.add("line", "one");
        assertEquals("one", newer.getTagsAsString("line"));
    }
}
