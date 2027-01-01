package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemRecord;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** Music discs of a 1.12.2 mod. */
public final class Discs1122 {
    private Discs1122() {}

    public static class Plain extends ItemRecord {
        public Plain(String item, SoundEvent sound) {
            super(item, sound);
            setRegistryName("lctestdiscs", item);
        }
    }

    /** Plays its music with its own code. */
    public static class Own extends Plain {
        public Own(String item, SoundEvent sound) {
            super(item, sound);
        }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
            return EnumActionResult.SUCCESS;
        }
    }
}
