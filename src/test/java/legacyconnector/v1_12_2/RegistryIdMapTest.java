package legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.util.IntIdentityHashBiMap;
import legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespaced;
import org.junit.jupiter.api.Test;

/** The id map of a legacy registry: an {@code IntIdentityHashBiMap} mods reach into, and what it answers. */
class RegistryIdMapTest {
    static class Registry extends RegistryNamespaced<String, Object> {
        IntIdentityHashBiMap<Object> ids() {
            return underlyingIntegerMap;
        }
    }

    @Test
    void theIdMapIsTheOneModsReachInto() throws Exception {
        assertEquals(IntIdentityHashBiMap.class, RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap").getType());
        Registry r = new Registry();
        Object a = new Object(), b = new Object(), c = new Object(), d = new Object();
        r.register(5, "a", a);
        r.register(-1, "b", b);
        assertEquals(0, r.getIDForObject(b));
        assertNull(r.getObjectById(3));
        assertEquals(-1, r.getIDForObject(c));
        r.ids().put(c, 7); // what a mod did to swap an item
        assertSame(c, r.getObjectById(7));
        r.register(-1, "d", d);
        assertEquals(1, r.getIDForObject(d));
    }

    /** RegistrySimple.putObject: a name and nothing else. */
    @Test
    void aPutGivesANameAndNoNumber() {
        Registry r = new Registry();
        Object a = new Object(), b = new Object();
        r.putObject("a", a);
        assertSame(a, r.getObject("a"));
        assertEquals("a", r.getNameForObject(a));
        assertEquals(-1, r.getIDForObject(a));
        assertNull(r.getObjectById(0));
        r.register(3, "b", b);
        r.putObject("b", a);
        assertSame(a, r.getObject("b"));
        assertSame(b, r.getObjectById(3));
    }

    /** As GregTech CEu's: register puts the name itself, looks whether the number is free, and a put without a number is refused. */
    static final class Controlled extends Registry {
        @Override
        public synchronized void register(int id, String key, Object value) {
            super.putObject(key, value);
            if (getObjectById(id) != null) throw new IllegalArgumentException("already assigned");
            underlyingIntegerMap.put(value, id);
        }

        @Override
        public synchronized void putObject(String key, Object value) {
            throw new UnsupportedOperationException("use register");
        }
    }

    @Test
    void aRegistryWithARegisterOfItsOwn() {
        Registry r = new Controlled();
        Object a = new Object(), b = new Object();
        r.register(0, "a", a);
        r.register(1, "b", b);
        assertEquals(0, r.getIDForObject(a));
        assertSame(b, r.getObjectById(1));
        assertSame(b, r.getObject("b"));
    }

    /** register goes through putObject, where a registry of a mod sees every entry. */
    @Test
    void registerPutsThroughPutObject() {
        java.util.List<String> put = new java.util.ArrayList<>();
        Registry r = new Registry() {
            @Override
            public synchronized void putObject(String key, Object value) {
                put.add(key);
                super.putObject(key, value);
            }
        };
        r.register(2, "a", new Object());
        assertEquals(java.util.List.of("a"), put);
    }

    /** A mod of 1.9.4 registers its sounds with the id -1: Forge's registries gave such an entry the lowest free id. */
    @Test
    void aNegativeIdAsksForTheLowestFreeOne() {
        Registry r = new Registry();
        Object a = new Object(), b = new Object(), c = new Object();
        r.register(4, "a", a);
        r.register(-1, "b", b);
        r.register(-1, "c", c);
        assertEquals(0, r.getIDForObject(b));
        assertEquals(1, r.getIDForObject(c));
        assertSame(b, r.getObject("b"));
    }

    @Test
    void oneObjectUnderTwoIds() {
        Registry r = new Registry();
        Object a = new Object();
        r.register(1, "a", a);
        r.register(2, "b", a);
        assertSame(a, r.getObjectById(1));
        assertSame(a, r.getObjectById(2));
    }

    @Test
    void anObjectWhoseIdWasTakenKeepsItThroughAGrowth() {
        Registry r = new Registry();
        Object a = new Object(), b = new Object();
        r.register(1, "a", a);
        r.register(1, "b", b);
        assertSame(b, r.getObjectById(1));
        for (int i = 2; i < 302; i++) r.register(i, "k" + i, new Object());
        assertEquals(1, r.getIDForObject(a));
        assertEquals(1, r.getIDForObject(b));
    }
}
