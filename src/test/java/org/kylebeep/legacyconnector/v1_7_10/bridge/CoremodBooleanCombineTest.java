package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import org.junit.jupiter.api.Test;

class CoremodBooleanCombineTest {
    @Test void bitwiseHookOperationsPreserveTheOriginalValue() {
        for (boolean old : new boolean[]{false, true}) for (boolean hook : new boolean[]{false, true}) {
            assertEquals(old & hook, CoremodSites.booleanOperation("iand", old, hook));
            assertEquals(old | hook, CoremodSites.booleanOperation("ior", old, hook));
            assertEquals(old ^ hook, CoremodSites.booleanOperation("ixor", old, hook));
            assertEquals(hook, CoremodSites.booleanOperation("", old, hook));
        }
    }

    @Test void integerBitOperationsAreNotArithmeticSubtraction() {
        assertEquals(2, CoremodSites.arithmetic("iand", 6, 3));
        assertEquals(7, CoremodSites.arithmetic("ior", 6, 3));
        assertEquals(5, CoremodSites.arithmetic("ixor", 6, 3));
    }

    public static int consumesCurrent(int value) { return 3; }
    public static boolean permits() { return true; }

    private static CoremodSites.Site boundSite(String method, String op, boolean takesCurrent) throws Exception {
        var type = Class.forName(CoremodSites.class.getName() + "$Bound");
        var ctor = type.getDeclaredConstructors()[0]; ctor.setAccessible(true);
        var raw = takesCurrent ? MethodHandles.lookup().findStatic(CoremodBooleanCombineTest.class, method, MethodType.methodType(int.class, int.class))
                : MethodHandles.lookup().findStatic(CoremodBooleanCombineTest.class, method, MethodType.methodType(boolean.class));
        int count = takesCurrent ? 1 : 0;
        var handle = raw.asType(raw.type().generic().changeReturnType(Object.class)).asSpreader(Object[].class, count)
                .asType(MethodType.methodType(Object.class, Object[].class));
        Object bound = ctor.newInstance(method, handle, takesCurrent ? new int[]{0} : new int[0], new Class<?>[count],
                new Object[count], false, getClassLoader(), null, op);
        Object hooks = Array.newInstance(type, 1); Array.set(hooks, 0, bound);
        var siteCtor = CoremodSites.Site.class.getDeclaredConstructor(String.class, Class[].class, String[].class);
        siteCtor.setAccessible(true);
        var site = siteCtor.newInstance("test", new Class<?>[]{takesCurrent ? int.class : boolean.class}, new String[0]);
        var field = CoremodSites.Site.class.getDeclaredField("hooks"); field.setAccessible(true); field.set(site, hooks);
        return site;
    }

    private static ClassLoader getClassLoader() { return CoremodBooleanCombineTest.class.getClassLoader(); }

    @Test void siteCombinesConsumedValueOnlyWhenTheScannerFoundDup() throws Exception {
        assertEquals(2, boundSite("consumesCurrent", "iand_dup", true).modify(0, 6));
        assertEquals(3, boundSite("consumesCurrent", "iand", true).modify(0, 6));
        assertEquals(false, boundSite("permits", "iand", false).modify(0, false));
    }

    @Test void syntheticHookDistinguishesNotBoundFromInvokedAndCombined() throws Exception {
        var ctor = CoremodSites.Site.class.getDeclaredConstructor(String.class, Class[].class, String[].class);
        ctor.setAccessible(true);
        var unbound = ctor.newInstance("test", new Class<?>[]{int.class}, new String[0]);
        assertEquals(6, unbound.modify(0, 6), "an unbound site must retain the host value");
        assertEquals(2, boundSite("consumesCurrent", "iand_dup", true).modify(0, 6),
                "the bound site's callback supplies 3 and the bridge combines it with 6");
    }

    /** A factor the transformer asks for with an argument of its own, multiplied onto a value that is 0 here (a view bob height of a standing player). */
    public static float factor(float partialTick) { return partialTick == 0.25F ? 2.0F : -1.0F; }

    @Test void aHookWithItsOwnArgumentsMultipliesTheValueInsteadOfReplacingIt() throws Exception {
        var type = Class.forName(CoremodSites.class.getName() + "$Bound");
        var ctor = type.getDeclaredConstructors()[0]; ctor.setAccessible(true);
        var raw = MethodHandles.lookup().findStatic(CoremodBooleanCombineTest.class, "factor", MethodType.methodType(float.class, float.class));
        var handle = raw.asType(raw.type().generic().changeReturnType(Object.class)).asSpreader(Object[].class, 1).asType(MethodType.methodType(Object.class, Object[].class));
        Object hooks = Array.newInstance(type, 1);
        // bound by type: the first float the place offers is the value itself
        Array.set(hooks, 0, ctor.newInstance("factor", handle, new int[] {0}, new Class<?>[1], new Object[1], false, getClassLoader(), null, "fmul_own"));
        var siteCtor = CoremodSites.Site.class.getDeclaredConstructor(String.class, Class[].class, String[].class);
        siteCtor.setAccessible(true);
        var site = siteCtor.newInstance("test", new Class<?>[] {float.class, float.class}, new String[0]);
        var field = CoremodSites.Site.class.getDeclaredField("hooks"); field.setAccessible(true); field.set(site, hooks);
        assertEquals(0.0F, site.modify(0, 0.0F, 0.25F));
        assertEquals(1.0F, site.modify(0, 0.5F, 0.25F));
    }

    public static float one(float partialTick) { return partialTick == 0.5F ? 1.0F : -100.0F; }
    public static float multiply(float a, float b) { return a * b; }

    private static Object bound(String method, int[] from, boolean combiner, String op) throws Exception {
        var ctor = Class.forName(CoremodSites.class.getName() + "$Bound").getDeclaredConstructors()[0]; ctor.setAccessible(true);
        Class<?>[] params = new Class<?>[from.length];
        java.util.Arrays.fill(params, float.class);
        var raw = MethodHandles.lookup().findStatic(CoremodBooleanCombineTest.class, method, MethodType.methodType(float.class, params));
        var handle = raw.asType(raw.type().generic().changeReturnType(Object.class)).asSpreader(Object[].class, from.length)
                .asType(MethodType.methodType(Object.class, Object[].class));
        return ctor.newInstance(method, handle, from, new Class<?>[from.length], new Object[from.length], combiner, getClassLoader(), null, op);
    }

    /** The shape of a view bob hook in a real coremod: {@code multiply(value, multiplier(partialTicks))}, with the mod's own helper. */
    @Test void aFactorJoinedByTheModsHelperLeavesAValueOfZeroAtZero() throws Exception {
        var type = Class.forName(CoremodSites.class.getName() + "$Bound");
        Object hooks = Array.newInstance(type, 2);
        Array.set(hooks, 0, bound("one", new int[] {0}, false, "_own"));
        Array.set(hooks, 1, bound("multiply", new int[] {0, 1}, true, ""));
        var siteCtor = CoremodSites.Site.class.getDeclaredConstructor(String.class, Class[].class, String[].class);
        siteCtor.setAccessible(true);
        var site = siteCtor.newInstance("test", new Class<?>[] {float.class, float.class}, new String[0]);
        var field = CoremodSites.Site.class.getDeclaredField("hooks"); field.setAccessible(true); field.set(site, hooks);
        assertEquals(0.0F, site.modify(0, 0.0F, 0.5F));
        assertEquals(0.5F, site.modify(0, 0.5F, 0.5F));
    }

    public static Object[] ends(int value) { return value > 0 ? new Object[] {value > 5} : null; }
    public static int doubled(int value) { return value * 2; }

    /** A site of int places with these hooks (all take the first int), bound as the start does it. */
    private static CoremodSites.Site site(String op, String... methods) throws Exception {
        var type = Class.forName(CoremodSites.class.getName() + "$Bound");
        var ctor = type.getDeclaredConstructors()[0]; ctor.setAccessible(true);
        Object hooks = Array.newInstance(type, methods.length);
        for (int i = 0; i < methods.length; i++) {
            var raw = MethodHandles.lookup().unreflect(CoremodBooleanCombineTest.class.getMethod(methods[i], int.class));
            var handle = raw.asType(raw.type().generic().changeReturnType(Object.class)).asSpreader(Object[].class, 1).asType(MethodType.methodType(Object.class, Object[].class));
            Array.set(hooks, i, ctor.newInstance(methods[i], handle, new int[] {0}, new Class<?>[1], new Object[1], false, getClassLoader(), null, op));
        }
        var siteCtor = CoremodSites.Site.class.getDeclaredConstructor(String.class, Class[].class, String[].class); siteCtor.setAccessible(true);
        var site = siteCtor.newInstance("test", new Class<?>[] {int.class}, new String[0]);
        var field = CoremodSites.Site.class.getDeclaredField("hooks"); field.setAccessible(true); field.set(site, hooks);
        return site;
    }

    @Test void aHandlerThatReturnsAResultEndsTheMethodAndTheNextIsNotAsked() throws Exception {
        var site = site("", "ends", "ends");
        assertNull(site.result(0), "nobody set a result: the method goes on");
        assertArrayEquals(new Object[] {false}, site.result(3), "false is a result too");
        assertArrayEquals(new Object[] {true}, site.result(9));
        assertEquals(0, site.failureCount());
    }

    /** A place that keeps the value takes the handler's; one that would throw it away does not call the handler. */
    @Test void aResultIsPassedOnOrTheHandlerIsNotAsked() throws Exception {
        assertEquals(28, site("result", "doubled", "doubled").modify(0, 7));
        assertNull(site("result", "doubled").answer(7));
        assertFalse(site("result", "doubled").stands(7));
    }
}
