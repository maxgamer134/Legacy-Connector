package legacyconnector.v1_12_2.net.minecraft.entity.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A detached inventory ({@code new InventoryPlayer(null)}) and a player's inventory exchange lists (a shell's stored inventory merged into the
 * player's NBT): both write the format EntityPlayer NBT holds (1.21 stacks) and read either format, so no item loses its count or components.
 */
class DetachedInventoryFormat1122Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        REGISTRIES = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static RegistryAccess REGISTRIES;

    private static ItemStack namedSword() {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Blade"));
        CompoundTag data = new CompoundTag();
        data.putInt("Parts", 3);
        sword.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        sword.setDamageValue(7);
        return sword;
    }

    private static CompoundTag modernEntry(ItemStack stack, int slot) {
        CompoundTag entry = new CompoundTag();
        entry.putByte("Slot", (byte) slot);
        return (CompoundTag) org.kylebeep.legacyconnector.core.OldStacks.save(stack, REGISTRIES, entry);
    }

    @Test void aPlayersListPassesThroughADetachedInventoryUnchanged() {
        ItemStack sword = namedSword();
        ItemStack apples = new ItemStack(Items.APPLE, 12);
        NBTTagList written = new NBTTagList();
        written.mcc$modern().add(modernEntry(sword, 0));
        written.mcc$modern().add(modernEntry(apples, 101)); // an armor slot id, as Inventory.save writes it

        InventoryPlayer detached = new InventoryPlayer(null);
        detached.readFromNBT(written);
        assertEquals(12, detached.getStackInSlot(37).getCount());

        NBTTagList back = detached.writeToNBT(new NBTTagList());
        assertEquals(2, back.tagCount());
        CompoundTag first = back.mcc$modern().getCompoundOrEmpty(0);
        assertEquals(0, first.getByteOr("Slot", (byte) 0));
        assertTrue(first.contains("count") || first.contains("id"), first.toString());
        ItemStack read = org.kylebeep.legacyconnector.core.OldStacks.parseOptional(REGISTRIES, first);
        assertTrue(ItemStack.isSameItemSameComponents(sword, read), read + " " + read.getComponentsPatch());
        ItemStack armor = org.kylebeep.legacyconnector.core.OldStacks.parseOptional(REGISTRIES, back.mcc$modern().getCompoundOrEmpty(1));
        assertEquals(101, back.mcc$modern().getCompoundOrEmpty(1).getByteOr("Slot", (byte) 0));
        assertSame(Items.APPLE, armor.getItem());
        assertEquals(12, armor.getCount());
    }

    @Test void aDetachedInventoryStillReadsLegacyEntries() {
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setByte("Slot", (byte) 3);
        legacy.setString("id", "minecraft:diamond_sword");
        legacy.setByte("Count", (byte) 1);
        legacy.setShort("Damage", (short) 5);
        NBTTagList list = new NBTTagList();
        list.appendTag(legacy);

        InventoryPlayer detached = new InventoryPlayer(null);
        detached.readFromNBT(list);
        assertEquals(5, detached.getStackInSlot(3).getItemDamage());
        assertEquals(1, detached.getStackInSlot(3).getCount());
    }
}
