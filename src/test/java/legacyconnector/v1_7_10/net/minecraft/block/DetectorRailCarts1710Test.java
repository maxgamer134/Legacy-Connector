package legacyconnector.v1_7_10.net.minecraft.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Movers1710;

/** BlockRailDetector.getComparatorInputOverride: a command cart answers with its last command's success, before any cart's inventory. */
class DetectorRailCarts1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    private static final class Track extends World {
        List<?> carts = List.of();
        int meta;

        Track() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            return meta;
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public List getEntitiesWithinAABB(Class kind, AxisAlignedBB box) {
            return carts.stream().filter(kind::isInstance).toList();
        }
    }

    @Test
    void aModsCommandCartIsRead() {
        var track = new Track();
        var cart = new Movers1710.CommandCart(null);
        var tag = new NBTTagCompound();
        tag.setInteger("SuccessCount", 7);
        cart.func_145822_e().readDataFromNBT(tag);
        track.carts = List.of(cart);
        var rail = new BlockRailDetector();
        assertEquals(0, rail.getComparatorInputOverride(track, 3, 64, 5, 0));
        track.meta = 8;
        assertEquals(7, rail.getComparatorInputOverride(track, 3, 64, 5, 0));
    }
}
