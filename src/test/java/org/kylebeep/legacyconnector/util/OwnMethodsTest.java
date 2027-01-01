package org.kylebeep.legacyconnector.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import org.junit.jupiter.api.Test;

/** A mod class with one method that names a class which is not there (an absent optional mod) or is refused (a client class on a server). */
class OwnMethodsTest {
    /** The class that cannot be loaded. */
    public static class Absent {}

    public interface Defaults {
        default int byDefault() {
            return 2;
        }

        default int overridden() {
            return 3;
        }
    }

    public static class Base implements Defaults {
        public int inherited() {
            return 1;
        }
    }

    public static class Mod extends Base {
        public void optional(Absent a) {}

        public void tick() {}

        @Override
        public int overridden() {
            return 4;
        }

        protected int damage(int amount, String kind) {
            return amount + kind.length();
        }

        public static int shared(int amount) {
            return amount;
        }
    }

    private static Class<?> mod(boolean serverRefuses) throws Exception {
        ClassLoader loader = new ClassLoader(OwnMethodsTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.equals(Absent.class.getName())) {
                    if (serverRefuses) throw new RuntimeException("Attempted to load class " + name + " for invalid dist DEDICATED_SERVER");
                    throw new ClassNotFoundException(name);
                }
                if (!name.equals(Mod.class.getName())) return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    Class<?> done = findLoadedClass(name);
                    if (done != null) return done;
                    try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        byte[] bytes = in.readAllBytes();
                        return defineClass(name, bytes, 0, bytes.length);
                    } catch (java.io.IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
            }
        };
        return loader.loadClass(Mod.class.getName());
    }

    @Test
    void theOtherMethodsAreFound() throws Throwable {
        for (boolean refuses : new boolean[] {false, true}) {
            Class<?> c = mod(refuses);
            if (refuses) assertThrows(RuntimeException.class, c::getDeclaredMethods);
            else assertThrows(LinkageError.class, c::getDeclaredMethods);
            assertTrue(OwnMethods.declares(c, "tick"));
            assertTrue(OwnMethods.declares(c, "damage", int.class, String.class));
            assertFalse(OwnMethods.declares(c, "damage", int.class));
            assertFalse(OwnMethods.declares(c, "inherited"), "not its own");
            assertTrue(OwnMethods.declaresAny(c, m -> m.name().equals("optional") && m.count() == 1));
            MethodHandle damage = OwnMethods.own(c, "damage", int.class, String.class);
            assertNotNull(damage);
            assertEquals(int.class, damage.type().returnType());
            assertEquals(5, OwnMethods.invoke(damage, c.getConstructor().newInstance(), 2, "abc"));
            assertNull(OwnMethods.own(c, "shared", int.class), "a static method has no receiver");
            assertNull(OwnMethods.own(c, m -> m.name().equals("optional")), "its own type does not load");
        }
    }

    @Test
    void theDeclaringClassIsNamed() throws Throwable {
        MethodType number = MethodType.methodType(int.class);
        for (Class<?> c : new Class<?>[] {mod(false), mod(true), Mod.class}) {
            assertEquals(c, OwnMethods.find(c, "overridden", number).declaredBy());
            assertEquals(Base.class, OwnMethods.find(c, "inherited", number).declaredBy());
            // an interface default is not the class's own
            assertEquals(Defaults.class, OwnMethods.find(c, "byDefault", number).declaredBy());
            assertNull(OwnMethods.resolved(c, "byDefault", number));
            assertNotNull(OwnMethods.resolved(c, "overridden", number));
            assertNull(OwnMethods.find(c, "nowhere", number));
        }
    }

    @SuppressWarnings("unused")
    private static final class Answers {
        private boolean changes;

        Thread.State constant() {
            return Thread.State.NEW;
        }

        boolean no() {
            return false;
        }

        Thread.State chosen() {
            return changes ? Thread.State.NEW : Thread.State.RUNNABLE;
        }
    }

    @Test
    void aConstantOfAnEnumIsOneAnswerForEver() {
        assertTrue(OwnMethods.onlyReturns(Answers.class, "constant", "()Ljava/lang/Thread$State;"));
        assertTrue(OwnMethods.onlyReturns(Answers.class, "no", "()Z"));
        assertFalse(OwnMethods.onlyReturns(Answers.class, "chosen", "()Ljava/lang/Thread$State;"));
    }

    @Test
    void reflectionAndTheClassFileAgree() {
        assertEquals(java.util.Set.copyOf(OwnMethods.of(Mod.class)), java.util.Set.copyOf(OwnMethods.ofFile(Mod.class)));
    }

    @Test
    void aMethodIsFoundByNameThoughAnotherOneDoesNotLoad() throws Throwable {
        for (boolean refuses : new boolean[] {false, true}) {
            Class<?> c = mod(refuses);
            var shared = OwnMethods.named(c, "shared");
            assertEquals(1, shared.size());
            assertTrue(shared.get(0).sig().isStatic());
            assertEquals(6, (int) shared.get(0).handle().invoke(6));
            assertEquals(4, OwnMethods.named(c, "overridden").get(0).handle().invoke(c.getConstructor().newInstance()));
            assertTrue(OwnMethods.named(c, "optional").isEmpty(), "its own type does not load");
            assertTrue(OwnMethods.named(c, "inherited").isEmpty(), "not its own");
        }
    }
}
