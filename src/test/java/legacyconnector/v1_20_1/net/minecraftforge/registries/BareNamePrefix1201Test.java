package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforgespi.language.IModInfo;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.20.1's {@code IForgeRegistry.register("name", value)} completed a bare name with the active mod's namespace (GameData.checkPrefix). A
 * library that posts registry events to each mod with that mod's container active registers its users' content this way; under {@code minecraft:} the
 * mods' own holders were never bound.
 */
class BareNamePrefix1201Test {
    private static ModContainer container(String id) {
        IModInfo info = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[] {IModInfo.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getModId", "getNamespace" -> id;
                    case "toString" -> id;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> method.getReturnType() == boolean.class ? false : method.getReturnType() == int.class ? 0 : null;
                });
        return new ModContainer(info) {
            @Override
            public IEventBus getEventBus() {
                return null;
            }
        };
    }

    @Test
    void aBareNameTakesTheActiveModsNamespace() {
        ModLoadingContext context = ModLoadingContext.get();
        ModContainer before;
        try {
            before = context.getActiveContainer();
        } catch (RuntimeException e) {
            before = null; // no minecraft container in a unit test
        }
        try {
            context.setActiveContainer(container("somemod"));
            assertEquals("somemod:potion_charm", ForgeRegistry.checkPrefix("potion_charm").toString());
            assertEquals("other:thing", ForgeRegistry.checkPrefix("other:thing").toString(), "a full id stays as it is");
        } finally {
            context.setActiveContainer(before);
        }
    }
}
