package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BucketItem;

/** Forge 1.12.2's universal bucket holds the whole fluid stack: the tag tells a fluid's colour and name, and goes in and out of tanks with it. */
class TaggedFluidBucket1122Test {
    private static final String NAME = "lctest_dye";
    private static Fluid dye;
    private static Legacy1122BucketItem bucket;
    private static net.minecraft.world.level.material.Fluid modernDye;
    /** Another test of the run may have made items it never registered: freezing the registry the usual way fails then. */
    private static RegistryAsItWas fluids, items;

    /** The modern fluid of a mod's fluid, with the type the layer makes for one. */
    private static final class Typed extends net.minecraft.world.level.material.LavaFluid.Source {
        private final net.neoforged.neoforge.fluids.FluidType type;

        Typed(net.neoforged.neoforge.fluids.FluidType type) {
            this.type = type;
        }

        @Override
        public net.neoforged.neoforge.fluids.FluidType getFluidType() {
            return type;
        }

        @Override
        public net.minecraft.world.item.Item getBucket() {
            return bucket;
        }
    }

    @SuppressWarnings("unchecked")
    private static <K, V> Map<K, V> table(String name) throws ReflectiveOperationException {
        var f = FluidBridge1122.class.getDeclaredField(name);
        f.setAccessible(true);
        return (Map<K, V>) f.get(null);
    }

    @BeforeAll
    static void aFluidWithABucket() throws ReflectiveOperationException {
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindForgeCaps1122();
        dye = new Fluid(NAME, new ResourceLocation("lctest", "still"), new ResourceLocation("lctest", "flow")) {
            @Override
            public String getLocalizedName(FluidStack stack) {
                return stack.tag == null ? "Dye" : stack.tag.getString("name") + " Dye";
            }
        };
        var flag = FluidRegistry.class.getDeclaredField("universalBucket");
        flag.setAccessible(true);
        boolean enabled = flag.getBoolean(null);
        flag.setBoolean(null, true);
        FluidRegistry.registerFluid(dye);
        FluidRegistry.addBucketForFluid(dye);
        flag.setBoolean(null, enabled);
        var type = Class.forName(FluidBridge1122.class.getName() + "$LegacyFluidType").getDeclaredConstructor(String.class, Fluid.class);
        type.setAccessible(true);
        fluids = RegistryAsItWas.open(BuiltInRegistries.FLUID);
        modernDye = net.minecraft.core.Registry.register(BuiltInRegistries.FLUID, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("lctest", "dye"),
                new Typed((net.neoforged.neoforge.fluids.FluidType) type.newInstance(NAME, dye)));
        items = RegistryAsItWas.open(BuiltInRegistries.ITEM);
        bucket = net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("lctest", "dye_bucket"),
                new Legacy1122BucketItem(modernDye, new net.minecraft.world.item.Item.Properties().stacksTo(1)));
        // what register() does for a mod's fluid
        TaggedFluidBucket1122Test.<String, Object>table("MODERN").put(NAME, modernDye);
        TaggedFluidBucket1122Test.<Object, String>table("NAMES").put(modernDye, NAME);
        TaggedFluidBucket1122Test.<String, Object>table("BUCKETS").put(NAME, bucket);
        TaggedFluidBucket1122Test.<Object, String>table("BUCKET_FLUIDS").put(bucket, NAME);
        TaggedFluidBucket1122Test.<Object, String>table("GENERATED").put(bucket, NAME);
    }

    @AfterAll
    static void forget() throws ReflectiveOperationException {
        table("MODERN").remove(NAME);
        table("NAMES").remove(modernDye);
        table("BUCKETS").remove(NAME);
        table("BUCKET_FLUIDS").remove(bucket);
        table("GENERATED").remove(bucket);
        items.restore();
        fluids.restore();
    }

    private static FluidStack tagged() {
        var tag = new NBTTagCompound();
        tag.setInteger("color", 0xFF40E080);
        tag.setString("name", "Green");
        return new FluidStack(dye, 1000, tag);
    }

    @Test
    void theBucketHoldsTheTagInBothGames() {
        var legacy = FluidUtil.getFilledBucket(tagged());
        assertEquals(tagged().tag, FluidUtil.getFluidContained(legacy).tag, "Forge's own bucket");
        var modern = Stacks1122.toModern(legacy);
        assertSame(bucket, modern.getItem());
        var back = Stacks1122.fromModern(modern.copy());
        assertEquals(tagged().tag, FluidUtil.getFluidContained(back).tag);
        assertTrue(FluidUtil.getFluidContained(back).isFluidEqual(tagged()));
        // one without a tag has none
        var plain = Stacks1122.toModern(FluidUtil.getFilledBucket(new FluidStack(dye, 1000)));
        assertSame(bucket, plain.getItem());
        assertTrue(plain.getComponentsPatch().isEmpty());
        assertNull(FluidUtil.getFluidContained(Stacks1122.fromModern(plain)).tag);
        assertFalse(ItemStack.isSameItemSameComponents(plain, modern));
    }

    /** What modern tanks, pipes and the bucket's own tint read. */
    @Test
    void modernTanksReadIt() throws ReflectiveOperationException {
        var made = RegisterCapabilitiesEvent.class.getDeclaredConstructor();
        made.setAccessible(true);
        FluidBridge1122.registerCapabilities(made.newInstance());
        var modern = Stacks1122.toModern(FluidUtil.getFilledBucket(tagged()));
        var handler = modern.getCapability(Capabilities.FluidHandler.ITEM);
        assertNotNull(handler);
        var held = handler.drain(1000, FluidAction.SIMULATE);
        assertEquals(1000, held.getAmount());
        assertEquals(tagged().tag, FluidBridge1122.fromModern(held).tag);
        assertEquals(1000, handler.drain(FluidBridge1122.toModern(tagged()), FluidAction.SIMULATE).getAmount());
        assertTrue(handler.drain(FluidBridge1122.toModern(new FluidStack(dye, 1000)), FluidAction.SIMULATE).isEmpty(), "another tag is another fluid");
        assertSame(net.minecraft.world.item.Items.BUCKET, emptied(handler).getItem());
        assertTrue(modern.getHoverName().getString().contains("Green Dye"), modern.getHoverName().getString());
    }

    private static ItemStack emptied(net.neoforged.neoforge.fluids.capability.IFluidHandlerItem handler) {
        handler.drain(1000, FluidAction.EXECUTE);
        return handler.getContainer();
    }

    /** Forge: tagged water needs the universal bucket, which water has only when a mod asks for it. */
    @Test
    void taggedWaterIsNoPlainWaterBucket() {
        var water = new FluidStack(FluidRegistry.WATER, 1000);
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Items.WATER_BUCKET, FluidUtil.getFilledBucket(water).getItem());
        water.tag = new NBTTagCompound();
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Items.WATER_BUCKET, FluidUtil.getFilledBucket(water).getItem(), "an empty tag is none");
        water.tag.setInteger("heat", 3);
        assertNotSame(legacyconnector.v1_12_2.net.minecraft.init.Items.WATER_BUCKET, FluidUtil.getFilledBucket(water).getItem());
    }
}
