package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** Mods read Forge's private field {@code ItemStack.capabilities} and build a stack from it, as Forge's own {@code copy()} does (storage mods' prototypes). */
class StackCapabilitiesField1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static CapabilityDispatcher field(ItemStack stack) throws ReflectiveOperationException {
        return (CapabilityDispatcher) ReflectionCompat.get(ReflectionCompat.getDeclaredField(ItemStack.class, "capabilities"), stack);
    }

    /** The mod's own way: item, damage, the capabilities' data, and the tag set afterwards. */
    private static ItemStack prototype(ItemStack stack) throws ReflectiveOperationException {
        CapabilityDispatcher caps = field(stack);
        ItemStack made = new ItemStack(stack.getItem(), 1, stack.getItemDamage(), caps == null ? null : caps.serializeNBT());
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null) made.setTagCompound(tag);
        return made;
    }

    private static net.minecraft.world.item.ItemStack compass(boolean tracked) {
        var compass = new net.minecraft.world.item.ItemStack(Items.COMPASS);
        compass.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(java.util.Optional.empty(), tracked));
        return compass;
    }

    @Test
    void aStackBuiltFromTheFieldKeepsWhatNoTagSays() throws ReflectiveOperationException {
        for (boolean tracked : new boolean[] {true, false}) {
            var modern = compass(tracked);
            ItemStack made = prototype(Stacks1122.fromModern(modern));
            assertTrue(net.minecraft.world.item.ItemStack.isSameItemSameComponents(modern, Stacks1122.toModern(made)), Stacks1122.toModern(made).getComponentsPatch()::toString);
            assertTrue(ItemStack.areItemStackTagsEqual(Stacks1122.fromModern(modern), made));
            assertFalse(ItemStack.areItemStackTagsEqual(Stacks1122.fromModern(compass(!tracked)), made));
        }
    }

    private static final class Charge implements ICapabilitySerializable<NBTTagCompound> {
        int value;

        @Override
        public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
            return true;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
            return (T) this;
        }

        @Override
        public NBTTagCompound serializeNBT() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("charge", value);
            return tag;
        }

        @Override
        public void deserializeNBT(NBTTagCompound tag) {
            value = tag.getInteger("charge");
        }
    }

    @Test
    void aStackBuiltFromTheFieldKeepsTheModsOwnData() throws ReflectiveOperationException {
        Item item = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                return new Charge();
            }
        };
        ItemStack stack = new ItemStack(item, 1, 0);
        Object charge = stack.getCapability((Capability<Object>) null, null);
        ((Charge) charge).value = 1200;
        Object copied = prototype(stack).getCapability((Capability<Object>) null, null);
        assertNotSame(charge, copied);
        assertEquals(1200, ((Charge) copied).value);
    }

    @Test
    void aStackWithNothingMoreHasNone() throws ReflectiveOperationException {
        ItemStack plain = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(Items.STICK, 3));
        assertNull(field(plain));
        assertNull(field(ItemStack.EMPTY));
    }

    @Test
    void theDataHandedInStaysAsItWas() throws ReflectiveOperationException {
        NBTTagCompound data = field(Stacks1122.fromModern(compass(true))).serializeNBT();
        NBTTagCompound before = (NBTTagCompound) data.copy();
        data.setInteger("other:data", 7);
        before.setInteger("other:data", 7);
        NBTTagCompound rest = Stacks1122.takeUnsaid(new ItemStack(Stacks1122.fromModern(compass(true)).getItem(), 1, 0), data);
        assertEquals(before, data);
        assertNotSame(data, rest);
        assertEquals(java.util.Set.of("other:data"), rest.getKeySet());
    }
}
