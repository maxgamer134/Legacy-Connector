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

    /** UniversalBucket.getSubItems. */
    @Test
    void theBucketListsTheFluidsThatHaveOne() {
        var bucketed = new Fluid("testlisted", new ResourceLocation("testmod:blocks/a"), new ResourceLocation("testmod:blocks/a"));
        FluidRegistry.registerFluid(bucketed);
        FluidRegistry.addBucketForFluid(bucketed);
        FluidRegistry.registerFluid(new Fluid("testunlisted", new ResourceLocation("testmod:blocks/b"), new ResourceLocation("testmod:blocks/b")));
        FluidRegistry.addBucketForFluid(milk());
        FluidRegistry.enableUniversalBucket();
        assertEquals(List.of("testlisted 1000"), listed(new UniversalBucket(), legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.MISC));
        assertEquals(List.of("testlisted 1000"), listed(new UniversalBucket(), legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.SEARCH));
        assertEquals(List.of(), listed(new UniversalBucket(), legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.FOOD), "not its tab");
        assertEquals(List.of(), listed(new UniversalBucket(500, new ItemStack(Items.BUCKET), false),
                legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.MISC), "Forge's bucket takes a whole bucket or nothing");
    }

    private static List<String> listed(UniversalBucket bucket, legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs tab) {
        legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> items = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create();
        bucket.getSubItems(tab, items);
        List<String> out = new ArrayList<>();
        for (ItemStack stack : items) {
            var held = bucket.getFluid(stack);
            // another test class of the same run may have left a fluid of its own behind
            if (held == null || held.getFluid().getName().startsWith("test") || held.getFluid().getName().equals("milk")) out.add(held == null ? "empty" : held.getFluid().getName() + " " + held.amount);
        }
        return out;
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

    private static FluidStack syrup() {
        if (FluidRegistry.getFluid("testsyrup") == null) {
            FluidRegistry.registerFluid(new Fluid("testsyrup", new ResourceLocation("testmod:blocks/syrup"), new ResourceLocation("testmod:blocks/syrup")) {
                @Override
                public String getLocalizedName(FluidStack stack) {
                    return "Syrup of " + stack.amount;
                }
            });
        }
        return new FluidStack(FluidRegistry.getFluid("testsyrup"), 1000);
    }

    private static ItemStack filled(UniversalBucket bucket, FluidStack held) {
        var stack = new ItemStack(bucket);
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        held.writeToNBT(tag);
        stack.setTagCompound(tag);
        return stack;
    }

    /** UniversalBucket.getItemStackDisplayName: the fluid stack's own name in Forge's "%s Bucket", or the words a language has for that fluid's bucket. */
    @Test
    void aFilledBucketIsNamedAfterItsFluid() {
        var forges = legacyconnector.v1_12_2.net.minecraftforge.common.ForgeModContainer.mcc$get$universalBucket(null);
        var stack = filled(forges, syrup());
        assertEquals("Syrup of 1000 Bucket", forges.getItemStackDisplayName(stack));
        assertEquals("Syrup of 1000 Bucket", stack.getDisplayName());
        var english = org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.table("en_us");
        english.put("item.forge.bucketFilled.testsyrup", "Jug of Syrup");
        try {
            assertEquals("Jug of Syrup", forges.getItemStackDisplayName(stack));
        } finally {
            english.remove("item.forge.bucketFilled.testsyrup");
        }
    }

    @Test
    void anEmptyOneIsItsContainer() {
        var bucket = new UniversalBucket(1000, new ItemStack(Items.BOWL), false);
        assertEquals(new ItemStack(Items.BOWL).getDisplayName(), bucket.getItemStackDisplayName(new ItemStack(bucket)));
        var full = filled(bucket, syrup());
        assertTrue(bucket.hasContainerItem(full), "crafting takes the container with the fluid");
        assertSame(Items.BOWL, bucket.getContainerItem(full).getItem());
    }

    @Test
    void theModOfABucketIsItsFluids() {
        var bucket = new UniversalBucket();
        bucket.setRegistryName(new ResourceLocation("testmod:own_bucket"));
        assertEquals("testmod", bucket.getCreatorModId(new ItemStack(bucket)));
        assertEquals("minecraft", bucket.getCreatorModId(filled(bucket, new FluidStack(FluidRegistry.WATER, 1000))));
    }

    /** FluidUtil.getFluidHandler of a block: a fluid block and the game's liquids hold fluid without a tile entity. */
    @Test
    void aFluidInTheWorldHasAHandler() throws Exception {
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var blocks = org.kylebeep.legacyconnector.util.RegistryAsItWas.open(net.minecraft.core.registries.BuiltInRegistries.BLOCK);
        try {
            var pool = new testmod1122.Asked1122.Pool(syrup().getFluid());
            var host = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock(pool, net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
            pool.mcc$modern = host;
            var a = new net.minecraft.core.BlockPos(3, 70, -5);
            var world = WorldBridge1122.wrap(org.kylebeep.legacyconnector.BlocksLevel.of(Map.of(a, host.defaultBlockState(),
                    a.above(), net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState(), a.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState())).withServer());
            var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 70, -5);
            var up = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;
            var handler = FluidUtil.getFluidHandler(world, at, up);
            assertNotNull(handler, "a mod's fluid block");
            assertEquals(500, handler.getTankProperties()[0].getContents().amount);
            assertEquals("testsyrup", handler.drain(1000, true).getFluid().getName());
            assertTrue(pool.drained);
            var lava = FluidUtil.getFluidHandler(world, at.up(), up);
            assertNotNull(lava, "the game's lava");
            assertSame(FluidRegistry.LAVA, lava.drain(1000, false).getFluid());
            org.junit.jupiter.api.Assertions.assertNull(FluidUtil.getFluidHandler(world, at.down(), up));
        } finally {
            blocks.restore();
        }
    }

    private static legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.FillBucketEvent fill(UniversalBucket bucket,
            net.minecraft.world.level.block.state.BlockState aimedAt) throws Exception {
        var a = new net.minecraft.core.BlockPos(3, 70, -5);
        var world = WorldBridge1122.wrap(org.kylebeep.legacyconnector.BlocksLevel.of(new java.util.HashMap<>(Map.of(a, aimedAt))).withServer().writable());
        var hit = new legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult(new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(3.5D, 71.0D, -4.5D),
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 70, -5));
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.FillBucketEvent(null, new ItemStack(Items.BUCKET), world, hit);
        bucket.onFillBucket(event);
        return event;
    }

    @Test
    void aBucketOnTheEventBusFillsItsContainer() throws Exception {
        var event = fill(new UniversalBucket(), net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState());
        assertEquals(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW, event.getResult());
        assertSame(Items.LAVA_BUCKET, event.getFilledBucket().getItem());
        assertTrue(fill(new UniversalBucket(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()).isCanceled());
        var other = fill(new UniversalBucket(1000, new ItemStack(Items.BOWL), false), net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState());
        assertEquals(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT, other.getResult());
    }
}
