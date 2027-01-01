package testmod1122;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.Explosion;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** A 1.12.2 mod's items, blocks, mobs and screens, each answering one question itself. */
public final class LostDefaults1122 {
    private LostDefaults1122() {}

    /** A cell that does not stack once it is filled; reads the stack and calls super. */
    public static class Cell extends Item {
        @Override
        public int getItemStackLimit(ItemStack stack) {
            stack.getItemDamage();
            return stack.getTagCompound() != null ? 1 : super.getItemStackLimit(stack) - 4;
        }
    }

    public static class Lasting extends Item {
        @Override
        public int getEntityLifespan(ItemStack stack, World world) {
            return super.getEntityLifespan(stack, world) + 200;
        }
    }

    public static class TagWear extends Item {
        public TagWear() {
            setMaxStackSize(1);
            setMaxDamage(100);
        }

        @Override
        public int getDamage(ItemStack stack) {
            return stack.getTagCompound() == null ? 0 : stack.getTagCompound().getInteger("wear");
        }

        @Override
        public void setDamage(ItemStack stack, int damage) {
            if (stack.getTagCompound() == null) stack.setTagCompound(new NBTTagCompound());
            stack.getTagCompound().setInteger("wear", damage);
        }
    }

    /** Its reading is the stored one plus one, by its call of super. */
    public static class PlusOne extends Item {
        public PlusOne() {
            setMaxStackSize(1);
            setMaxDamage(100);
        }

        @Override
        public int getDamage(ItemStack stack) {
            return super.getDamage(stack) + 1;
        }
    }

    /** Reads the damage, then keeps it at five at most through super. */
    public static class Capped extends Item {
        public int calls;

        public Capped() {
            setMaxStackSize(1);
            setMaxDamage(100);
        }

        @Override
        public void setDamage(ItemStack stack, int damage) {
            calls++;
            stack.getItemDamage();
            super.setDamage(stack, Math.min(damage, 5));
        }
    }

    public static class Unwearing extends Item {
        public Unwearing() {
            setMaxStackSize(1);
            setMaxDamage(100);
        }

        @Override
        public void setDamage(ItemStack stack, int damage) {}
    }

    public static class Crate extends ItemBlock {
        public Crate(Block block) {
            super(block);
        }

        @Override
        public int getItemStackLimit(ItemStack stack) {
            return 3;
        }

        @Override
        public int getEntityLifespan(ItemStack stack, World world) {
            return 40;
        }
    }

    public static class Lit extends Block {
        public final List<String> told = new ArrayList<>();

        public Lit() {
            super(Material.ROCK);
        }

        @Override
        public void onExplosionDestroy(World world, BlockPos pos, Explosion explosion) {
            told.add("destroyed");
        }
    }

    public static class Fused extends Block {
        public final List<String> told = new ArrayList<>();

        public Fused() {
            super(Material.ROCK);
        }

        @Override
        public void onBlockDestroyedByExplosion(World world, BlockPos pos, Explosion explosion) {
            told.add("blown");
        }
    }

    /** A rock cube without a solid top. */
    public static class Hollow extends Block {
        public Hollow() {
            super(Material.ROCK);
        }

        @Override
        public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
            return false;
        }
    }

    /** A rock cube that conducts nothing. */
    public static class Insulator extends Block {
        public Insulator() {
            super(Material.ROCK);
        }

        @Override
        public boolean isNormalCube(IBlockState state) {
            return false;
        }
    }

    /** A block of power that says nothing about its sides. */
    public static class PowerBlock extends legacyconnector.v1_12_2.net.minecraft.block.BlockCompressedPowered {
        public PowerBlock() {
            super(Material.IRON, legacyconnector.v1_12_2.net.minecraft.block.material.MapColor.TNT);
        }
    }

    /** Two slabs of glass in one block, or one of them at the bottom. */
    public static class GlassSlab extends legacyconnector.v1_12_2.net.minecraft.block.BlockSlab {
        private final boolean two;

        public GlassSlab(boolean two) {
            super(Material.GLASS);
            this.two = two;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer createBlockState() {
            return new legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer(this, HALF);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(HALF, meta == 0 ? EnumBlockHalf.BOTTOM : EnumBlockHalf.TOP);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(HALF) == EnumBlockHalf.TOP ? 1 : 0;
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) {
            return false;
        }

        @Override
        public String getTranslationKey(int meta) {
            return "glass";
        }

        @Override
        public boolean isDouble() {
            return two;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty<?> getVariantProperty() {
            return null;
        }

        @Override
        public Comparable<?> getTypeForItem(ItemStack stack) {
            return null;
        }
    }

    /** Placed as another block's state, as a torch's item places the wall torch. */
    public static class Placer extends Block {
        public IBlockState other;

        public Placer() {
            super(Material.ROCK);
        }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer) {
            return other;
        }
    }

    public static class Friend extends EntityCreature {
        public Entity friend;

        public Friend(World world) {
            super(world);
        }

        @Override
        public boolean isOnSameTeam(Entity other) {
            return other == friend;
        }
    }

    public static class Deferring extends EntityCreature {
        public int calls;

        public Deferring(World world) {
            super(world);
        }

        @Override
        public boolean isOnSameTeam(Entity other) {
            calls++;
            return super.isOnSameTeam(other);
        }
    }

    /** On the side of everybody whom its team does not count. */
    public static class Contrary extends EntityCreature {
        public int calls;

        public Contrary(World world) {
            super(world);
        }

        @Override
        public boolean isOnSameTeam(Entity other) {
            calls++;
            return !super.isOnSameTeam(other);
        }
    }

    public static class Silent extends EntityCreature {
        public Silent(World world) {
            super(world);
        }
    }

    public static class LinesScreen extends GuiScreen {
        @Override
        public List<String> getItemToolTip(ItemStack stack) {
            return List.of("mine");
        }
    }

    public static class DrawingScreen extends GuiScreen {
        @Override
        public void drawHoveringText(List<String> lines, int x, int y, FontRenderer font) {}
    }

    /** Inherits the lines of its parent screen. */
    public static class ChildScreen extends LinesScreen {}

    public static class PlainScreen extends GuiScreen {
        @Override
        public void initGui() {}

        public void show(ItemStack stack, int x, int y) {
            renderToolTip(stack, x, y);
        }
    }

    /** Its own lines in the game's frame. */
    public static class LinedScreen extends PlainScreen {
        @Override
        public List<String> getItemToolTip(ItemStack stack) {
            return List.of("mine", "of " + stack.getCount());
        }
    }

    /** Its own lines, and a hand in how they are drawn. */
    public static class FramedScreen extends LinedScreen {
        public final List<String> drawn = new ArrayList<>();

        @Override
        public void drawHoveringText(List<String> lines, int x, int y, FontRenderer font) {
            drawn.add(lines + " at " + x + " " + y);
            super.drawHoveringText(lines, x + 1, y, font);
        }
    }

    /** A container screen that shows its own lines for the slot under the mouse and takes the clicks on slots itself. */
    public static class Window extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer {
        public List<String> clicks = new ArrayList<>();
        /** Whether a click goes on to the game, with the right button in place of the left one. */
        public boolean passOn;

        public Window(legacyconnector.v1_12_2.net.minecraft.inventory.Container container) {
            super(container);
        }

        @Override
        public List<String> getItemToolTip(ItemStack stack) {
            return List.of("window");
        }

        public void hover(int x, int y) {
            renderHoveredToolTip(x, y);
        }

        @Override
        public void handleMouseClick(legacyconnector.v1_12_2.net.minecraft.inventory.Slot slot, int slotId, int button,
                legacyconnector.v1_12_2.net.minecraft.inventory.ClickType type) {
            clicks.add((slot == null ? "none" : "slot " + slot.slotNumber) + " " + slotId + " " + button + " " + type);
            if (passOn) super.handleMouseClick(slot, slotId, 1, type);
        }

        @Override
        public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}
    }

    /** One that leaves the clicks to the game. */
    public static class PlainWindow extends legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer {
        public PlainWindow(legacyconnector.v1_12_2.net.minecraft.inventory.Container container) {
            super(container);
        }

        @Override
        public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}
    }

    public static class Box extends legacyconnector.v1_12_2.net.minecraft.inventory.Container {
        @Override
        public boolean canInteractWith(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }
    }
}
