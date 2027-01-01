package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.data.CompatComponents;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Stage1Items;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat;

/** Forge 1.16.5 to 1.20.1 kept two stacks apart when the capabilities attached to them would save something else (ItemStack.areCapsCompatible). */
class CapsCompare1201Test {
    /** A counter in every stick. */
    static final class Counter implements ICapabilityProvider, legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable<CompoundTag> {
        int value;

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            var tag = new CompoundTag();
            tag.putInt("value", value);
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag tag) {
            value = tag.getInt("value");
        }
    }

    private static Counter last;
    private static boolean wasShutDown;
    private static final java.util.function.Consumer<AttachCapabilitiesEvent<?>> LISTENER = event -> {
        if (event.getObject() instanceof ItemStack stack && stack.is(Items.STICK)) {
            event.addCapability(ResourceLocation.fromNamespaceAndPath("test", "counter"), last = new Counter());
        }
    };

    private static java.lang.reflect.Field shutdownField() throws ReflectiveOperationException {
        var f = NeoForge.EVENT_BUS.getClass().getDeclaredField("shutdown");
        f.setAccessible(true);
        return f;
    }

    @BeforeAll
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void bootstrap() throws ReflectiveOperationException {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        TestComponents.registerForgeCaps();
        wasShutDown = shutdownField().getBoolean(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.start();
        NeoForge.EVENT_BUS.addListener((Class) AttachCapabilitiesEvent.class, (java.util.function.Consumer) LISTENER);
    }

    @AfterAll
    static void finish() throws ReflectiveOperationException {
        NeoForge.EVENT_BUS.unregister(LISTENER);
        shutdownField().setBoolean(NeoForge.EVENT_BUS, wasShutDown);
    }

    /** A stick whose counter a mod changed after the stack was last saved. */
    private static ItemStack stick(int value) {
        var stack = new ItemStack(Items.STICK);
        Caps1201.attach(stack);
        last.value = value;
        return stack;
    }

    @Test
    void whatIsAttachedNowDecides() {
        assertTrue(ItemStack.isSameItemSameComponents(stick(1), stick(2)), "the components do not show it");
        assertEquals(false, Caps1201.sameStack(stick(1), stick(2)));
        assertEquals(true, Caps1201.sameStack(stick(2), stick(2)));
        assertFalse(RoundCompat.areCapsCompatible(stick(1), stick(2)));
        assertTrue(RoundCompat.areCapsCompatible(stick(2), stick(2)));
        assertFalse(Stage1Items.tagMatches(stick(1), stick(2)));
        assertTrue(Stage1Items.tagMatches(stick(2), stick(2)));
    }

    /** One of them was saved, the other never asked: the component is on one side only, and Forge stacked them. */
    @Test
    void aStackThatWasSavedIsTheSameAsANewOne() {
        var saved = stick(0);
        Caps1201.writeBack(saved);
        assertTrue(saved.has(CompatComponents.FORGE_CAPS.get()));
        assertEquals(true, Caps1201.sameStack(saved, new ItemStack(Items.STICK)));
        assertEquals(true, Caps1201.sameStack(new ItemStack(Items.STICK), saved));
        var changed = stick(3);
        Caps1201.writeBack(changed);
        assertEquals(true, Caps1201.sameStack(changed, stick(3)));
        assertEquals(false, Caps1201.sameStack(changed, new ItemStack(Items.STICK)));
    }

    /**
     * Forge's private {@code ItemStack.capNBT}, which mods read to tell stacks apart: what the stack was made with. Null for a new one, also after it was
     * saved; a copy has what its original would have saved.
     */
    @Test
    void theDataAStackWasMadeWithIsReadFromForgesField() throws Exception {
        var field = Early1201.classGetDeclaredField(ItemStack.class, "capNBT");
        var original = stick(6);
        assertEquals(null, Early1201.fieldGet(field, original));
        Caps1201.writeBack(original); // what the game's copy and save do first
        assertEquals(null, Early1201.fieldGet(field, original));
        var copy = new ItemStack(original.getItemHolder(), 1, original.getComponentsPatch());
        var read = (CompoundTag) Early1201.fieldGet(field, copy);
        assertEquals(6, read.getCompound("test:counter").getInt("value"));
        assertEquals(read, org.kylebeep.legacyconnector.v1_20_1.migrate.MemberGaps1201.stackCapabilityData(copy));
        Caps1201.attach(copy);
        assertEquals(6, last.value);
        last.value = 8;
        assertEquals(read, Early1201.fieldGet(field, copy), "as it was made, not as it is now");
    }

    /** A storage that keeps item, tag and capability data, and makes the stack again from them: the data is what the providers hold now. */
    @Test
    void aStackMadeAgainFromItsPartsHasItsData() throws Throwable {
        var caps = org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.serializeCapsHandle(null, stick(9));
        assertEquals(9, caps.getCompound("test:counter").getInt("value"));
        var again = org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat.newStack(Items.STICK, 2, caps);
        assertEquals(2, again.getCount());
        Caps1201.attach(again);
        assertEquals(9, last.value);
        assertEquals(null, org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.serializeCapsHandle(null, new ItemStack(Items.APPLE)), "nothing attached");
    }

    /** Written before the stack's providers are there: they start with it. */
    @Test
    void dataWrittenToForgesFieldReachesTheProviders() {
        var stack = new ItemStack(Items.STICK);
        var inner = new CompoundTag();
        inner.putInt("value", 11);
        var data = new CompoundTag();
        data.put("test:counter", inner);
        org.kylebeep.legacyconnector.v1_20_1.migrate.MemberGaps1201.setStackCapabilityData(stack, data);
        Caps1201.attach(stack);
        assertEquals(11, last.value);
    }

    /** Forge 36's ItemStack.deserializeNBT: {@code if (itemStack.capNBT != null) deserializeCaps(itemStack.capNBT);} */
    @Test
    void theCapabilitiesTakeTheSavedDataAtOnce() {
        org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.remember(net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY));
        try {
            var saved = org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.save(stick(7), new CompoundTag());
            var stack = stick(3);
            var counter = last;
            org.kylebeep.legacyconnector.v1_16_5.migrate.Items1165.deserializeNBT(stack, saved);
            assertEquals(7, counter.value);
            Caps1201.writeBack(stack);
            assertEquals(true, Caps1201.sameStack(stack, stick(7)));
            var plain = new CompoundTag();
            plain.putString("id", "minecraft:stick");
            plain.putByte("Count", (byte) 1);
            org.kylebeep.legacyconnector.v1_16_5.migrate.Items1165.deserializeNBT(stack, plain);
            assertEquals(7, counter.value, "nothing saved: they keep theirs");
            assertTrue(stack.has(CompatComponents.FORGE_CAPS.get()));
        } finally {
            org.kylebeep.legacyconnector.core.WorldStateReset.serverStopped();
        }
    }

    /** Read from a file: only the component is there, and nobody asked it for anything yet. */
    @Test
    void aStackThatWasLoadedIsTheSame() {
        var saved = stick(3);
        Caps1201.writeBack(saved);
        var loaded = new ItemStack(Items.STICK);
        loaded.set(CompatComponents.FORGE_CAPS.get(), saved.get(CompatComponents.FORGE_CAPS.get()).copy());
        assertEquals(true, Caps1201.sameStack(loaded, stick(3)));
        var other = new ItemStack(Items.STICK);
        other.set(CompatComponents.FORGE_CAPS.get(), saved.get(CompatComponents.FORGE_CAPS.get()).copy());
        assertEquals(false, Caps1201.sameStack(other, stick(4)));
    }

    /** Forge's {@code ItemStack.save} asked the capabilities and wrote {@code ForgeCaps} beside the tag; its constructor from a tag read it back. */
    @Test
    void aSavedStackHoldsWhatIsAttachedNow() {
        net.minecraft.core.RegistryAccess registries = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.remember(registries);
        var stack = stick(3);
        var tag = org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.save(stack, new CompoundTag());
        assertEquals(3, tag.getCompound("ForgeCaps").getCompound("test:counter").getInt("value"), tag.toString());
        var read = org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.of(tag);
        assertEquals(true, Caps1201.sameStack(read, stick(3)));
        assertEquals(tag, org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.save(read, new CompoundTag()));
        // a mod changed the saved stack
        tag.getCompound("ForgeCaps").getCompound("test:counter").putInt("value", 8);
        assertEquals(true, Caps1201.sameStack(org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.of(tag), stick(8)));
        // one of Forge's own files
        var old = new CompoundTag();
        old.putString("id", "minecraft:stick");
        old.putByte("Count", (byte) 2);
        old.put("ForgeCaps", tag.getCompound("ForgeCaps").copy());
        assertEquals(true, Caps1201.sameStack(org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.of(old), stick(8)));
        assertFalse(org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.save(new ItemStack(Items.DIRT), new CompoundTag()).contains("ForgeCaps"));
    }

    @Test
    void theOtherDataStillCounts() {
        var named = stick(1);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("mine"));
        assertEquals(false, Caps1201.sameStack(named, stick(1)));
    }

    @Test
    void stacksWithoutSuchDataAreLeftToTheGame() {
        assertNull(Caps1201.sameStack(new ItemStack(Items.STICK), new ItemStack(Items.STICK)));
        assertNull(Caps1201.sameStack(new ItemStack(Items.DIRT), new ItemStack(Items.DIRT)));
        assertNull(Caps1201.sameStack(ItemStack.EMPTY, stick(1)));
        assertNull(Caps1201.sameStack(stick(1), ItemStack.EMPTY));
    }

    /** The mod whose data it is is not installed: nothing may merge it away. */
    @Test
    void dataNobodyReadsKeepsStacksApart() {
        var tag = new CompoundTag();
        tag.putInt("missing:mod", 1);
        var dirt = new ItemStack(Items.DIRT);
        dirt.set(CompatComponents.FORGE_CAPS.get(), tag);
        assertEquals(false, Caps1201.sameStack(dirt, new ItemStack(Items.DIRT)));
        var same = new ItemStack(Items.DIRT);
        same.set(CompatComponents.FORGE_CAPS.get(), tag.copy());
        assertEquals(true, Caps1201.sameStack(dirt, same));
    }
}
