package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.common.collect.BiMap;
import java.lang.reflect.Proxy;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.client.IModGuiFactory;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Private fields of Forge that mods fill or walk through its reflection helper. */
class GuiFactories1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Carbon Config registers its screens so. */
    @Test
    void aFactoryPutIntoFmlsMapIsTheMods() {
        BiMap<ModContainer, IModGuiFactory> map = new ConfigScreens1122.Factories();
        IModGuiFactory factory = proxy(IModGuiFactory.class);
        map.put(proxy(ModContainer.class), factory);
        assertSame(factory, ConfigScreens1122.factoryFor("somemod"));
        assertEquals(1, map.values().size());
    }

    /** Fluid Cows reads the names of the fluids with a bucket while its class loads. */
    @Test
    void theFluidsWithABucketByName() {
        Fluid fluid = new Fluid("bucketfluidstest", null, null);
        FluidRegistry.addBucketForFluid(fluid);
        java.util.Set<String> names = ReflectionHelper.getPrivateValue(FluidRegistry.class, null, "bucketFluids");
        org.junit.jupiter.api.Assertions.assertTrue(names.contains("bucketfluidstest"), names.toString()); // other tests of this JVM have buckets too
    }

    private static <T> T proxy(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> switch (method.getName()) {
            case "getModId" -> "somemod";
            case "hashCode" -> System.identityHashCode(self);
            case "equals" -> self == args[0];
            case "toString" -> "proxy";
            default -> null;
        }));
    }
}
