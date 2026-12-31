package testmod1122;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerChest;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityCommandBlock;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign;
import legacyconnector.v1_12_2.net.minecraft.world.IInteractionObject;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.IChunkLoader;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.FakePlayer;

/** A mod's machine: its player that opens nothing but notes what it is asked, its boxes and its chunk storage. */
public final class Machine1122 {
    private Machine1122() {}

    public static class Operator extends FakePlayer {
        public final List<String> asked = new ArrayList<>();
        public boolean spectates, commands, passesOn;
        public boolean takesPotions = true;

        public Operator(WorldServer world, GameProfile profile) {
            super(world, profile);
        }

        @Override
        public void displayGUIChest(IInventory inventory) {
            asked.add("chest " + inventory.getSizeInventory());
            if (passesOn) super.displayGUIChest(inventory);
        }

        @Override
        public void displayGui(IInteractionObject object) {
            asked.add("window " + object.getGuiID());
            if (passesOn) super.displayGui(object);
        }

        @Override
        public void openEditSign(TileEntitySign sign) {
            asked.add("sign");
            if (passesOn) super.openEditSign(sign);
        }

        @Override
        public void displayGuiCommandBlock(TileEntityCommandBlock block) {
            asked.add("command block");
        }

        @Override
        public void openGuiHorseInventory(legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse horse, IInventory inventory) {
            asked.add("horse " + inventory.getSizeInventory());
        }

        @Override
        public boolean isSpectator() {
            return spectates;
        }

        @Override
        public boolean canUseCommand(int level, String name) {
            asked.add("may " + level + name);
            return commands;
        }

        @Override
        public boolean isPotionApplicable(PotionEffect effect) {
            asked.add("potion");
            return takesPotions && super.isPotionApplicable(effect);
        }
    }

    /** One that overrides none of it. */
    public static class Plain extends FakePlayer {
        public Plain(WorldServer world, GameProfile profile) {
            super(world, profile);
        }
    }

    public static class OwnContainer extends Container {
        public final IInventory box;

        OwnContainer(IInventory box) {
            this.box = box;
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    public abstract static class Box extends InventoryBasic implements IInteractionObject {
        public int made;

        Box() {
            super("box", false, 9);
        }

        @Override
        public String getGuiID() {
            return "minecraft:chest";
        }
    }

    public static class OwnBox extends Box {
        @Override
        public Container createContainer(InventoryPlayer inventory, EntityPlayer player) {
            made++;
            return new OwnContainer(this);
        }
    }

    public static class LaterBox extends OwnBox {}

    public static class HelpedBox extends Box {
        static OwnContainer help(IInventory box) {
            return new OwnContainer(box);
        }

        @Override
        public Container createContainer(InventoryPlayer inventory, EntityPlayer player) {
            return help(this);
        }
    }

    public static class GameBox extends Box {
        @Override
        public Container createContainer(InventoryPlayer inventory, EntityPlayer player) {
            return new ContainerChest(inventory, this, player);
        }
    }

    public static class Storage implements IChunkLoader {
        public final List<String> asked = new ArrayList<>();
        public Chunk chunk;

        @Override
        public Chunk loadChunk(World world, int x, int z) {
            asked.add("load " + x + " " + z);
            return x == 7 ? chunk : null;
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
        public void flush() {
            asked.add("flush");
        }

        @Override
        public boolean isChunkGeneratedAt(int x, int z) {
            asked.add("asked " + x + " " + z);
            return z == 1;
        }
    }
}
