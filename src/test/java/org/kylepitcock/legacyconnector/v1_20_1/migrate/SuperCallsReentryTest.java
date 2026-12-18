package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.invoke.MethodType;
import org.junit.jupiter.api.Test;

/**
 * The runtime half of the loader's guard for a self super call: a helper that answers {@code super.m(..)} by calling {@code m} on the object again reaches
 * the override a second time, which then answers as the super class does, instead of recursing until the stack runs out.
 */
class SuperCallsReentryTest {
    private static final String KEY = "describe(Ljava/lang/String;)Ljava/lang/String;";
    private static final String SCALE_KEY = "scale(F)F";

    public static class Parent {
        public String describe(String s) {
            return "parent " + s;
        }

        public float scale(float f) {
            return f * 2;
        }
    }

    /** What a helper of a call row does: calls the method on the object, virtually. */
    static String helper(Parent p, String s) {
        return p.describe(s);
    }

    static float scaleHelper(Parent p, float f) {
        return p.scale(f);
    }

    /** What the loader makes of a mod override with a redirected super call: the guard first, the marked helper call in the body. */
    public static class Child extends Parent {
        int entries;

        @Override
        public String describe(String s) {
            entries++;
            if (SuperCalls.reentered(this, KEY, "Child")) {
                try {
                    return (String) SuperCalls.invokeSuper(this, Child.class, "describe", MethodType.methodType(String.class, String.class), new Object[] {s});
                } catch (Throwable t) {
                    throw new IllegalStateException(t);
                }
            }
            SuperCalls.enter(this, KEY, "Child");
            String r = helper(this, s);
            SuperCalls.exit();
            return "child of " + r;
        }

        @Override
        public float scale(float f) {
            if (SuperCalls.reentered(this, SCALE_KEY, "Child")) {
                try {
                    return (Float) SuperCalls.invokeSuper(this, Child.class, "scale", MethodType.methodType(float.class, float.class), new Object[] {f});
                } catch (Throwable t) {
                    throw new IllegalStateException(t);
                }
            }
            SuperCalls.enter(this, SCALE_KEY, "Child");
            float r = scaleHelper(this, f);
            SuperCalls.exit();
            return r + 1;
        }
    }

    @Test
    void theSecondEntryAnswersAsTheSuperClass() {
        Child c = new Child();
        assertEquals("child of parent x", c.describe("x"));
        assertEquals(2, c.entries, "entered once by the caller, once by the helper, no more");
        assertEquals("child of parent y", c.describe("y"), "the mark was consumed: the next call works the same");
    }

    @Test
    void primitivesPassThrough() {
        assertEquals(7.0f, new Child().scale(3.0f));
    }

    @Test
    void aPlainCallIsNotAReentry() {
        Child c = new Child();
        assertEquals(false, SuperCalls.reentered(c, KEY, "Child"));
        SuperCalls.enter(new Child(), KEY, "Child");
        assertEquals(false, SuperCalls.reentered(c, KEY, "Child"), "another object");
        SuperCalls.exit();
    }

    @Test
    void aSuperClassWithoutTheMethodIsAClearError() {
        AbstractMethodError e = assertThrows(AbstractMethodError.class,
                () -> SuperCalls.invokeSuper(new Child(), Child.class, "gone", MethodType.methodType(void.class), new Object[0]));
        assertEquals(true, e.getMessage().contains("super.gone"));
    }
}
