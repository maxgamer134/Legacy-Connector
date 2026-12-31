package legacyconnector.v1_12_2.net.minecraftforge.event;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import org.junit.jupiter.api.Test;

/** A {@code RegistryEvent.Register} keeps the name and registry it is made with, typed by the registry's element class. */
class RegisterEventName1122Test {
    @Test
    @SuppressWarnings("unchecked")
    void theNameAndRegistryAreKept() {
        var registry = (IForgeRegistry<Item>) Proxy.newProxyInstance(IForgeRegistry.class.getClassLoader(), new Class<?>[] {IForgeRegistry.class},
                (proxy, method, args) -> method.getName().equals("getRegistrySuperType") ? Item.class : null);
        var name = new ResourceLocation("minecraft", "items");
        var event = new RegistryEvent.Register<Item>(name, registry);
        assertSame(name, event.getName());
        assertSame(registry, event.getRegistry());
        assertSame(Item.class, event.getGenericType(), "which @SubscribeEvent handlers run depends on it");
    }
}
