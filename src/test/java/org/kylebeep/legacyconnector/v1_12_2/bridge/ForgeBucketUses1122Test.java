package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.BlockDispenser;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.DispenseFluidContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.UniversalBucket;
import net.minecraft.world.level.block.DispenserBlock;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What Forge 1.12.2's buckets do besides being drawn: a dispenser empties them, and a bucket of milk is one of the fluid "milk". */
class ForgeBucketUses1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A field of the fluid registry with its value and, for a table that can be changed, what stood in it. */
    private record Kept(Field field, Object value, Object content) {}

    /** The fluid registry before a test: the next test class finds none of these fluids in it. */
    private final List<Kept> before = new ArrayList<>();

    @BeforeEach
    void noteTheFluids() throws IllegalAccessException {
        for (Field field : FluidRegistry.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) continue;
            field.setAccessible(true);
            Object value = field.get(null);
            before.add(new Kept(field, value, value instanceof Map<?, ?> map ? new LinkedHashMap<>(map) : value instanceof Set<?> set ? new LinkedHashSet<>(set) : null));
        }
    }

    /** The build takes "final" off the fields of the shim, so it says nothing about which of them are tables. */
    @AfterEach
    @SuppressWarnings("unchecked")
    void takeTheFluidsOutAgain() throws IllegalAccessException {
        for (Kept kept : before) {
            if (kept.field.get(null) != kept.value) kept.field.set(null, kept.value);
            if (kept.content == null || kept.content.equals(kept.value)) continue;
            if (kept.value instanceof Map<?, ?> map) {
                map.clear();
                ((Map<Object, Object>) map).putAll((Map<Object, Object>) kept.content);
            } else if (kept.value instanceof Set<?> set) {
                set.clear();
                ((Set<Object>) set).addAll((Set<Object>) kept.content);
            }
        }
    }

    @AfterAll
    static void theRegistryIsWhole() throws IllegalAccessException {
        for (String name : List.of("FLUIDS", "IDS", "OWNERS", "BUCKET_FLUIDS", "WATER")) {
            try {
                Field field = FluidRegistry.class.getDeclaredField(name);
                field.setAccessible(true);
                assertNotNull(field.get(null), name + " is gone for every later test");
            } catch (NoSuchFieldException e) {
                throw new AssertionError(e);
            }
        }
    }

    private static Fluid milk() {
        Fluid milk = FluidRegistry.getFluid("milk");
        if (milk != null) return milk;
        FluidRegistry.registerFluid(new Fluid("milk", new ResourceLocation("testmod:blocks/milk"), new ResourceLocation("testmod:blocks/milk")));
        return FluidRegistry.getFluid("milk");
    }

    @Test
    void aDispenserEmptiesAModsUniversalBucket() {
        var bucket = new UniversalBucket();
        assertInstanceOf(DispenseFluidContainer.class, BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(bucket),
                "the dispenser throws the filled bucket out");
    }

    @Test
    void aDispenserEmptiesTheBucketMadeForAModsFluid() throws Exception {
        var fluid = new Fluid("testbroth", new ResourceLocation("testmod:blocks/broth"), new ResourceLocation("testmod:blocks/broth"));
        FluidRegistry.registerFluid(fluid);
        FluidRegistry.addBucketForFluid(fluid);
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.ITEM).unfreeze(); // left open, as the other tests that make content do
        var register = FluidBridge1122.class.getDeclaredMethod("registerBucket", String.class, Fluid.class, net.minecraft.world.level.material.Fluid.class,
                net.minecraft.resources.ResourceLocation.class);
        register.setAccessible(true);
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("testmod", "testbroth");
        assertTrue((boolean) register.invoke(null, "testbroth", fluid, net.minecraft.world.level.material.Fluids.WATER, id));
        var bucket = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id.withSuffix("_bucket"));
        assertInstanceOf(net.neoforged.neoforge.fluids.DispenseFluidContainer.class, DispenserBlock.DISPENSER_REGISTRY.get(bucket));
    }

    @Test
    void aBucketFilledWithMilkIsTheMilkBucket() {
        assertSame(Items.MILK_BUCKET, FluidUtil.getFilledBucket(new FluidStack(milk(), 1000)).getItem());
        var handler = FluidUtil.getFluidHandler(new ItemStack(Items.BUCKET));
        assertEquals(1000, handler.fill(new FluidStack(milk(), 1000), true));
        assertSame(Items.MILK_BUCKET, handler.getContainer().getItem());
    }

    @Test
    void aMilkBucketHoldsMilkAndIsNeverFilled() {
        milk();
        var handler = FluidUtil.getFluidHandler(new ItemStack(Items.MILK_BUCKET));
        assertNotNull(handler, "a tank does not take the milk of a bucket");
        assertEquals(0, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        var drained = handler.drain(1000, true);
        assertEquals("milk", drained.getFluid().getName());
        assertSame(Items.BUCKET, handler.getContainer().getItem());
    }
}
