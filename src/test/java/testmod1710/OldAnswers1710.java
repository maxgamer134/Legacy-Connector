package testmod1710;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import legacyconnector.v1_6_4.net.minecraftforge.liquids.ILiquid;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Mod;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockTNT;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentDamage;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemPickaxe;
import legacyconnector.v1_7_10.net.minecraft.item.ItemSword;
import legacyconnector.v1_7_10.net.minecraft.world.Explosion;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** What mods answer in the old games' hooks, for the tests of blocks, tools and enchantments of every version up to 1.7.10. */
public final class OldAnswers1710 {
    private OldAnswers1710() {}

    /** Notes what it is told. */
    public static class Listener extends Block {
        public final List<String> told = new CopyOnWriteArrayList<>();

        public Listener() {
            super(Material.rock);
        }

        @Override
        public void onBlockDestroyedByExplosion(World world, int x, int y, int z, Explosion explosion) {
            told.add("destroyed");
        }

        @Override
        public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
            told.add("walked");
        }

        @Override
        public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
            told.add("harvested");
        }

        @Override
        public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
            told.add("removed");
            return true;
        }
    }

    public static class Plain extends Block {
        public Plain() {
            super(Material.rock);
        }
    }

    /** A silverfish that adds nothing to the game's. */
    public static class Pest extends legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySilverfish {
        public Pest(World world) {
            super(world);
        }
    }

    /** A TNT that adds nothing to the game's. */
    public static class Bomb extends BlockTNT {}

    /** A liquid of Forge up to 1.5.2: any block with this interface. */
    public static class Pool extends Block implements ILiquid {
        public final boolean kinds;

        public Pool(Material material, boolean kinds) {
            super(material);
            this.kinds = kinds;
        }

        @Override
        public int stillLiquidId() {
            return 0;
        }

        @Override
        public boolean isMetaSensitive() {
            return kinds;
        }

        @Override
        public int stillLiquidMeta() {
            return 0;
        }
    }

    /** A pickaxe that takes cloth and nothing else. */
    public static class ClothPick extends ItemPickaxe {
        public ClothPick() {
            super(Item.ToolMaterial.EMERALD);
        }

        @Override
        public boolean canItemHarvestBlock(Block block) {
            return block.getMaterial() == Material.cloth;
        }
    }

    /** Rock that says itself that a pickaxe is right for it, without a level: the layer then went by the tool's material. */
    public static class PickRock extends Tools1710.Lump {
        public PickRock() {
            super(Material.rock);
        }

        @Override
        public boolean isToolEffective(String type, int metadata) {
            return "pickaxe".equals(type);
        }
    }

    public static class Pick extends ItemPickaxe {
        public Pick() {
            super(Item.ToolMaterial.IRON);
        }
    }

    public static class Sword extends ItemSword {
        public Sword() {
            super(Item.ToolMaterial.IRON);
        }
    }

    /** Says for each target how much it hurts, as every item did up to 1.5.2. */
    public static class Bane extends ItemSword {
        public Bane() {
            super(Item.ToolMaterial.IRON);
        }

        public int getDamageVsEntity(Entity target) {
            return 9;
        }
    }

    /** A second smite. */
    public static class Blessing extends EnchantmentDamage {
        public Blessing(int id) {
            super(id, 1, 1);
        }
    }

    /** Its own number for every target. */
    public static class Grudge extends EnchantmentDamage {
        public Grudge(int id) {
            super(id, 1, 1);
        }

        public int calcModifierLiving(int level, EntityLivingBase target) {
            return level * 7;
        }
    }

    /** Names no icon. */
    public static class Tab extends CreativeTabs {
        public Tab() {
            super("oldanswers");
        }
    }

    /** Asks whether a class is there. */
    public static class Asker {
        public static Class<?> ask(String name) throws ClassNotFoundException {
            return ReflectionCompat.forName(name, false, Asker.class.getClassLoader());
        }
    }

    public static class Main {
        @Mod.IMCCallback
        public void messages(FMLInterModComms.IMCEvent event) {}

        public void other(FMLInterModComms.IMCEvent event) {}
    }
}
