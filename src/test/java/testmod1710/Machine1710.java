package testmod1710;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.IChunkLoader;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.FakePlayer;

/** A mod's machine: its player that opens nothing but notes what it is asked, and its chunk storage. */
public final class Machine1710 {
    private Machine1710() {}

    public static class Operator extends FakePlayer {
        public final List<String> asked = new ArrayList<>();

        public Operator(WorldServer world, GameProfile profile) {
            super(world, profile);
        }

        @Override
        public void displayGUIChest(IInventory inventory) {
            asked.add("chest " + inventory.getSizeInventory());
        }

        @Override
        public void displayGUIWorkbench(int x, int y, int z) {
            asked.add("workbench " + x);
        }

        @Override
        public void displayGUIEditSign(TileEntity tile) {
            asked.add("edit " + tile.getClass().getSimpleName());
        }

        @Override
        public boolean isPotionApplicable(PotionEffect effect) {
            asked.add("potion");
            return false;
        }
    }

    public static class Storage implements IChunkLoader {
        public final List<String> asked = new ArrayList<>();
        public Chunk chunk;

        @Override
        public Chunk loadChunk(World world, int x, int z) {
            asked.add("load " + x + " " + z);
            return chunk;
        }

        @Override
        public void saveChunk(World world, Chunk chunk) {
            asked.add("save");
        }

        @Override
        public void saveExtraChunkData(World world, Chunk chunk) {
            asked.add("extra");
        }

        @Override
        public void chunkTick() {
            asked.add("tick");
        }

        @Override
        public void saveExtraData() {
            asked.add("flush");
        }
    }
}
