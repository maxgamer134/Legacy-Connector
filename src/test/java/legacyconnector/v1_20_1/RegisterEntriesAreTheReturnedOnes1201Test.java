package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code getEntries()} holds the objects {@code register} returned, in their order: a mod leaves an entry out of its creative tab with {@code entry != ITEM}. */
class RegisterEntriesAreTheReturnedOnes1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theSameObjectsInTheSameOrder() throws Exception {
        ResourceKey<Registry<Object>> key = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("lctest", "listed"));
        MappedRegistry<Object> registry = new MappedRegistry<>(key, Lifecycle.stable());
        DeferredRegister<Object> register = DeferredRegister.create(key, "m");
        List<Object> returned = new ArrayList<>(), values = new ArrayList<>();
        for (String id : new String[] {"c", "a", "b"}) {
            Object value = new Object();
            values.add(value);
            returned.add(ForgeApi1201.drRegister(register, id, () -> value));
        }
        var it = register.getEntries().iterator();
        for (Object r : returned) assertSame(r, it.next());

        var ctor = RegisterEvent.class.getDeclaredConstructor(ResourceKey.class, Registry.class);
        ctor.setAccessible(true);
        var addEntries = DeferredRegister.class.getDeclaredMethod("addEntries", RegisterEvent.class);
        addEntries.setAccessible(true);
        addEntries.invoke(register, ctor.newInstance(key, registry));
        assertEquals(3, registry.size());
        int i = 0;
        for (var e : register.getEntries()) assertSame(values.get(i++), e.get());
    }
}
