package legacyconnector.v1_7_10.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.component.DataComponents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A stack a mod counted down to 0 and then goes on using (another item, a tag, the count raised again): the same stack in 1.7.10. */
class UsedUpStack1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static NBTTagCompound tag(String value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("k", value);
        return tag;
    }

    @Test
    void aUsedUpStackBecomesAnotherItemAndKeepsItsTag() {
        ItemStack stack = new ItemStack(Items.paper, 1);
        stack.setTagCompound(tag("old"));
        stack.mcc$setCount(0);
        stack.setItem(Items.book);
        assertEquals(0, stack.mcc$count(), "the item change leaves the count alone");
        stack.mcc$setCount(1);
        assertSame(net.minecraft.world.item.Items.BOOK, stack.mcc$modern().getItem());
        assertEquals("old", stack.getTagCompound().getString("k"));
    }

    @Test
    void aTagAssignedAtCountZeroIsOnTheStackWhenItIsRaised() {
        var slot = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER);
        ItemStack view = ItemStack.mcc$wrap(slot);
        view.mcc$setCount(0);
        view.setTagCompound(tag("new"));
        view.mcc$setCount(1);
        var data = slot.get(DataComponents.CUSTOM_DATA);
        assertNotNull(data);
        assertEquals("new", data.copyTag().getStringOr("k", ""));
        assertEquals(1, slot.getCount());
    }

    @Test
    void theTagKeptFromBeforeIsNotWrittenAgain() {
        var slot = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER);
        ItemStack view = ItemStack.mcc$wrap(slot);
        view.setTagCompound(tag("a"));
        view.mcc$setCount(0);
        view.mcc$setCount(1);
        assertEquals("a", slot.get(DataComponents.CUSTOM_DATA).copyTag().getStringOr("k", ""));
    }
}
