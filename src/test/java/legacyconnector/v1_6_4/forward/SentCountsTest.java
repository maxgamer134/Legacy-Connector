package legacyconnector.v1_6_4.forward;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import legacyconnector.v1_7_10.codechicken.lib.data.MCDataInputStream;
import legacyconnector.v1_7_10.codechicken.lib.data.MCDataOutputWrapper;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Counts over a byte in the packets mods write themselves: 1.6.4's {@code Packet.writeItemStack} and CodeChickenLib's streams. */
class SentCountsTest {
    private static final int[] COUNTS = {1, 127, 128, 200, 256, 100000};

    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void throughThePacketsOf164() throws Exception {
        for (int count : COUNTS) {
            var bytes = new ByteArrayOutputStream();
            Forward164.writeItemStack(ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Items.COBBLESTONE, count)), new DataOutputStream(bytes));
            var in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
            ItemStack read = Forward164.readItemStack(in);
            assertEquals(count, ItemStack.mcc$get$stackSize(read));
            assertNull(read.getTagCompound(), "the mod sees no tag of ours");
            assertEquals(0, in.available());
        }
    }

    @Test
    void throughCodeChickenLib() {
        for (int count : COUNTS) {
            var bytes = new ByteArrayOutputStream();
            new MCDataOutputWrapper(new DataOutputStream(bytes)).writeItemStack(ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Items.COBBLESTONE, count)));
            ItemStack read = new MCDataInputStream(new ByteArrayInputStream(bytes.toByteArray())).readItemStack();
            assertEquals(count, ItemStack.mcc$get$stackSize(read));
            assertNull(read.getTagCompound(), "the mod sees no tag of ours");
        }
    }
}
