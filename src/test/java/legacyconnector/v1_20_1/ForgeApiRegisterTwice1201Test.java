package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.serialization.Lifecycle;
import java.lang.reflect.Constructor;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.junit.jupiter.api.Test;

/** Forge's tolerance of the same object registered twice under one name ({@link ForgeApi1201#alreadyRegistered}). */
class ForgeApiRegisterTwice1201Test {
    private static final ResourceKey<Registry<Object>> KEY = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("lctest", "things"));

    private static RegisterEvent event(Registry<?> registry) throws ReflectiveOperationException {
        Constructor<RegisterEvent> c = RegisterEvent.class.getDeclaredConstructor(ResourceKey.class, Registry.class);
        c.setAccessible(true);
        return c.newInstance(KEY, registry);
    }

    @Test
    void theSameObjectTwiceIsRegisteredOnce() throws ReflectiveOperationException {
        MappedRegistry<Object> registry = new MappedRegistry<>(KEY, Lifecycle.stable());
        RegisterEvent event = event(registry);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lctest", "thing");
        Object thing = new Object();
        // a DeferredRegister entry and a RegisterEvent handler of one mod, both registering the same object
        ForgeApi1201.registerEventValue(event, KEY, id, () -> thing);
        ForgeApi1201.registerEventHelper(event, KEY, helper -> ((RegisterEvent.RegisterHelper<Object>) helper).register(id, thing));
        assertSame(thing, registry.get(id));
        assertEquals(1, registry.size());
    }

    @Test
    void anotherObjectUnderATakenNameStillFails() throws ReflectiveOperationException {
        MappedRegistry<Object> registry = new MappedRegistry<>(KEY, Lifecycle.stable());
        RegisterEvent event = event(registry);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lctest", "thing");
        ForgeApi1201.registerEventValue(event, KEY, id, Object::new);
        assertThrows(IllegalStateException.class, () -> ForgeApi1201.registerEventValue(event, KEY, id, Object::new));
    }

    @Test
    void anOverrideOfAVanillaNameTakesItsSlotAndLetsTheRegistryFreeze() throws ReflectiveOperationException {
        // Forge 36-47 let a mod replace a vanilla entry (overrides on by default): the replacement takes the name and the id, the last registration wins,
        // and the replacement's intrusive holder is used, so the registry still freezes (RegistryOverrides1201)
        MappedRegistry<Object> registry = new MappedRegistry<>(KEY, Lifecycle.stable(), true);
        RegisterEvent event = event(registry);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("minecraft", "thing");
        Object vanilla = new Object();
        Object override = new Object();
        Object later = new Object();
        var vanillaHolder = registry.createIntrusiveHolder(vanilla);
        registry.createIntrusiveHolder(override);
        registry.createIntrusiveHolder(later);
        ForgeApi1201.registerEventValue(event, KEY, id, () -> vanilla);
        int vanillaId = registry.getId(vanilla);
        ForgeApi1201.registerEventValue(event, KEY, id, () -> override);
        assertSame(override, registry.get(id));
        assertEquals(vanillaId, registry.getId(override));
        ForgeApi1201.registerEventValue(event, KEY, id, () -> later);
        assertSame(later, registry.get(id));
        assertEquals(vanillaId, registry.getId(later));
        assertSame(later, registry.getHolderOrThrow(ResourceKey.create(KEY, id)).value());
        assertEquals(id, vanillaHolder.key().location());
        assertEquals(1, registry.size());
        registry.freeze();
    }

    @Test
    void anOverrideInARegistryWithoutIntrusiveHoldersRebindsTheHolder() throws ReflectiveOperationException {
        // mob effects, POI types: the vanilla holder (a MobEffects constant) answers the replacement
        MappedRegistry<Object> registry = new MappedRegistry<>(KEY, Lifecycle.stable());
        RegisterEvent event = event(registry);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("minecraft", "thing");
        Object vanilla = new Object();
        Object override = new Object();
        ForgeApi1201.registerEventValue(event, KEY, id, () -> vanilla);
        var holder = registry.getHolderOrThrow(ResourceKey.create(KEY, id));
        ForgeApi1201.registerEventValue(event, KEY, id, () -> override);
        assertSame(override, holder.value());
        assertSame(holder, registry.getHolderOrThrow(ResourceKey.create(KEY, id)));
        assertEquals(0, registry.getId(override));
        assertEquals(1, registry.size());
        registry.freeze();
    }
}
