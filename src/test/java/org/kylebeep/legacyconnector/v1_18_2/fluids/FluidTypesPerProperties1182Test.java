package org.kylebeep.legacyconnector.v1_18_2.fluids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Supplier;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * Forge 28 to 40 built a {@code ForgeFlowingFluid}'s attributes per fluid ({@code createAttributes()} is {@code builder.build(this)}), so it was the same to them
 * whether a mod made the properties once or once for each of its two fluids. Every type a fluid answers must be registered: only those get their textures.
 */
class FluidTypesPerProperties1182Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        ((MappedRegistry<?>) BuiltInRegistries.FLUID).unfreeze();
        ((MappedRegistry<?>) NeoForgeRegistries.FLUID_TYPES).unfreeze();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("fluidtest", path);
    }

    private static FluidAttributes1182.Builder look(String name) {
        return FluidAttributes1182.builder(id("block/" + name + "_still"), id("block/" + name + "_flow"));
    }

    /** The two fluids of a mod, registered, and their types after the fluid type event. */
    private static Fluid[] fluids(String name, Supplier<FluidAttributes1182.Builder> source, Supplier<FluidAttributes1182.Builder> flowing) throws Exception {
        Fluid[] made = new Fluid[2];
        var first = Fluids1182.properties(() -> made[0], () -> made[1], source.get());
        var second = flowing == null ? first : Fluids1182.properties(() -> made[0], () -> made[1], flowing.get());
        made[0] = Registry.register(BuiltInRegistries.FLUID, id(name), new BaseFlowingFluid.Source(first));
        made[1] = Registry.register(BuiltInRegistries.FLUID, id(name + "_flowing"), new BaseFlowingFluid.Flowing(second));
        var event = RegisterEvent.class.getDeclaredConstructor(ResourceKey.class, Registry.class);
        event.setAccessible(true);
        Fluids1182.register(event.newInstance(NeoForgeRegistries.Keys.FLUID_TYPES, NeoForgeRegistries.FLUID_TYPES));
        for (Fluid f : made) {
            assertTrue(Fluids1182.types().contains(f.getFluidType()), BuiltInRegistries.FLUID.getKey(f) + ": its type gets the client extension");
            assertNotNull(NeoForgeRegistries.FLUID_TYPES.getKey(f.getFluidType()), BuiltInRegistries.FLUID.getKey(f) + ": its type is registered");
        }
        return made;
    }

    @Test
    void oneSetOfPropertiesIsOneType() throws Exception {
        Fluid[] f = fluids("once", () -> look("once"), null);
        assertSame(f[0].getFluidType(), f[1].getFluidType());
        assertEquals(id("once"), NeoForgeRegistries.FLUID_TYPES.getKey(f[0].getFluidType()));
    }

    @Test
    void equalPropertiesMadeTwiceAreOneTypeToo() throws Exception {
        Fluid[] f = fluids("twice", () -> look("twice"), () -> look("twice"));
        assertSame(f[0].getFluidType(), f[1].getFluidType());
        assertEquals(id("twice"), NeoForgeRegistries.FLUID_TYPES.getKey(f[0].getFluidType()));
    }

    @Test
    void otherPropertiesForTheFlowingFluidAreATypeOfItsOwn() throws Exception {
        Fluid[] f = fluids("apart", () -> look("apart").color(0xFF112233), () -> look("other").color(0xFF445566));
        assertNotSame(f[0].getFluidType(), f[1].getFluidType());
        assertEquals(id("apart"), NeoForgeRegistries.FLUID_TYPES.getKey(f[0].getFluidType()));
        assertEquals(id("apart_flowing"), NeoForgeRegistries.FLUID_TYPES.getKey(f[1].getFluidType()));
        assertEquals(id("block/other_still"), Fluids1182.ownAttributes(f[1]).getStillTexture());
        assertEquals(0xFF112233, Fluids1182.ownAttributes(f[0]).getColor());
    }

    /** Two mods' fluids that look alike are two fluids. */
    @Test
    void anotherFluidOfTheSameLookHasItsOwnType() throws Exception {
        Fluid[] a = fluids("like", () -> look("like").translationKey("fluid.like"), null), b = fluids("alike", () -> look("like").translationKey("fluid.like"), null);
        assertNotSame(a[0].getFluidType(), b[0].getFluidType());
        assertEquals(id("alike"), NeoForgeRegistries.FLUID_TYPES.getKey(b[1].getFluidType()));
    }

    /** The mod's suppliers and builder may start a class that another thread is starting, which makes properties of its own there. */
    @Test
    void theModsCodeRunsWithoutTheLayersLock() throws Exception {
        Fluid[] made = new Fluid[1];
        boolean[] free = new boolean[1];
        var properties = Fluids1182.properties(() -> {
            Thread other = new Thread(() -> Fluids1182.properties(() -> null, () -> null, look("elsewhere")));
            other.setDaemon(true);
            other.start();
            try {
                other.join(10_000);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            free[0] = !other.isAlive();
            return made[0];
        }, () -> made[0], look("waits"));
        made[0] = Registry.register(BuiltInRegistries.FLUID, id("waits"), new BaseFlowingFluid.Source(properties));
        made[0].getFluidType();
        assertTrue(free[0], "another thread could make properties meanwhile");
    }
}
