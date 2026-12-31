package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandles;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityToken;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 47's {@code CapabilityManager.get(String, boolean)}, which mods take by reflection to name a capability by its class. */
class CapabilityByName1201Test {
    interface Pollen {}

    interface Honey {}

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The exact call of such a mod: an instance method of the manager that gives a Capability. */
    private static Capability<?> get(Class<?> type, boolean registering) throws Throwable {
        return get(type.getName().replace('.', '/'), registering);
    }

    private static Capability<?> get(String type, boolean registering) throws Throwable {
        var method = CapabilityManager.class.getDeclaredMethod("get", String.class, boolean.class);
        method.setAccessible(true);
        var handle = MethodHandles.lookup().unreflect(method);
        return (Capability) handle.invokeExact(CapabilityManager.INSTANCE, type, registering);
    }

    @Test
    void theNameGivesTheOneCapability() throws Throwable {
        Capability<?> named = get(Pollen.class, false);
        assertEquals(Pollen.class.getName().replace('.', '/'), named.getName());
        assertSame(named, get(Pollen.class, false));
        assertSame(named, CapabilityManager.get(new CapabilityToken<Pollen>() {}));
    }

    @Test
    void registeringTellsWhoWaitsAndIsDoneOnce() throws Throwable {
        List<Capability<?>> told = new ArrayList<>();
        CapabilityManager.mcc$whenRegistered(Honey.class.getName(), told::add);
        get(Honey.class, false);
        assertEquals(List.of(), told);
        Capability<?> registered = get(Honey.class, true);
        assertEquals(List.of(registered), told);
        assertTrue(registered.isRegistered());
        assertThrows(IllegalArgumentException.class, () -> get(Honey.class, true));
    }

    /** Asked for before anything else by a mod that works with another one: Forge says "not registered" until that mod registers the type. */
    @Test
    void aTypeOfAMissingModIsNotRegisteredUntilItsModRegistersIt() throws Throwable {
        String type = "missingmod/api/INectar";
        Capability<?> asked = get(type, false);
        assertFalse(asked.isRegistered());
        List<Object> told = new ArrayList<>();
        asked.addListener(told::add);
        assertFalse(get(type, false).isRegistered());
        assertEquals(List.of(), told);

        assertSame(asked, get(type, true));
        assertTrue(asked.isRegistered());
        assertEquals(List.of(asked), told);

        assertSame(asked, get(type, false));
        assertTrue(get(type, false).isRegistered());
        assertEquals(List.of(asked), told);
    }
}
