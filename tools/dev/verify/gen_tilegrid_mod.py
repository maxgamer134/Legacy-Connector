#!/usr/bin/env python3
"""Builds the test mod of scenario tilegrid1122: a Forge 1.12.2 jar, in SRG names, of our own code (#732).

``lctestgrid:table`` is a crafting table that keeps its grid in its tile entity, built as The Betweenlands' weedwood workbench is: the container extends the
game's workbench and replaces its slots, grid and result; the grid writes into the tile's list and tells every open container; grid and result send the
tile to the clients when a slot changes, and the tile's data leaves out empty slots. A JSON recipe of the mod makes nine clay balls of a flint.

The class files are compiled against stand-ins of the game's and Forge's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_tilegrid_mod.py <out dir>      (writes <out dir>/lctestgrid-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
"""
import importlib.util
import os
import subprocess
import sys
import tempfile
import zipfile

# generators are run with python -I, which leaves this folder out of the import path: the one neighbour this needs is named
_spec = importlib.util.spec_from_file_location("gen_throw_mod", os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_throw_mod.py"))
_throw = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_throw)
javac, png, stub = _throw.javac, _throw.png, _throw.stub

N = "net.minecraft."
WORLD, POS, STATE, BLOCK, STACK = N + "world.World", N + "util.math.BlockPos", N + "block.state.IBlockState", N + "block.Block", N + "item.ItemStack"
PLAYER, INV, TILE, TAG = N + "entity.player.EntityPlayer", N + "inventory.IInventory", N + "tileentity.TileEntity", N + "nbt.NBTTagCompound"
CRAFTING, CONTAINER, SLOT = N + "inventory.InventoryCrafting", N + "inventory.Container", N + "inventory.Slot"
LIST, UPDATE = N + "util.NonNullList", N + "network.play.server.SPacketUpdateTileEntity"
FML = "net/minecraftforge/fml/common/"
RUNTIME = "@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)"

STUBS = dict([
    stub("net/minecraft/world/World", "public final boolean field_72995_K = false; public %s func_175625_s(%s p) { return null; } public %s func_180495_p(%s p)"
         " { return null; } public void func_184138_a(%s p, %s a, %s b, int f) {}" % (TILE, POS, STATE, POS, POS, STATE, STATE)),
    stub("net/minecraft/util/math/BlockPos", "public BlockPos(int x, int y, int z) {} public int func_177958_n() { return 0; }"
         " public int func_177956_o() { return 0; } public int func_177952_p() { return 0; }"),
    stub("net/minecraft/block/state/IBlockState", "", "interface"),
    stub("net/minecraft/block/material/Material", "public static final Material field_151575_d = null;"),
    stub("net/minecraft/util/EnumHand"), stub("net/minecraft/util/EnumFacing"), stub("net/minecraft/util/EnumBlockRenderType",
         "MODEL;", "enum"),
    stub("net/minecraft/item/ItemStack", "public static final ItemStack field_190927_a = null; public ItemStack(%s t) {} public boolean func_190926_b()"
         " { return true; } public %s func_77955_b(%s t) { return t; }" % (TAG, TAG, TAG)),
    stub("net/minecraft/item/Item", "public Item setRegistryName(net.minecraft.util.ResourceLocation n) { return this; }", "class",
         "net.minecraftforge.registries.IForgeRegistryEntry.Impl<Item>"),
    stub("net/minecraft/item/ItemBlock", "public ItemBlock(%s b) {}" % BLOCK, "class", N + "item.Item"),
    stub("net/minecraft/util/ResourceLocation"),
    stub("net/minecraft/block/Block", "public Block(%sblock.material.Material m) {} public boolean func_180639_a(%s w, %s p, %s s, %s e, %sutil.EnumHand h,"
         " %sutil.EnumFacing f, float x, float y, float z) { return false; }" % (N, WORLD, POS, STATE, PLAYER, N, N), "class",
         "net.minecraftforge.registries.IForgeRegistryEntry.Impl<Block>"),
    stub("net/minecraft/block/BlockContainer", "protected BlockContainer(%sblock.material.Material m) { super(m); } public abstract %s func_149915_a(%s w, int m);"
         " public %sutil.EnumBlockRenderType func_149645_b(%s s) { return null; }" % (N, TILE, WORLD, N, STATE), "abstract class", BLOCK),
    stub("net/minecraft/entity/player/EntityPlayer", "public InventoryPlayer field_71071_by; public void openGui(Object mod, int id, %s w, int x, int y, int z) {}" % WORLD),
    stub("net/minecraft/entity/player/InventoryPlayer", "public EntityPlayer field_70458_d;", "class", implements=INV),
    stub("net/minecraft/inventory/IInventory", "", "interface"),
    stub("net/minecraft/inventory/Slot", "public Slot(%s i, int n, int x, int y) {}" % INV),
    stub("net/minecraft/inventory/SlotCrafting", "public SlotCrafting(%s p, %s c, %s i, int n, int x, int y) { super(i, n, x, y); }" % (PLAYER, CRAFTING, INV), "class", SLOT),
    stub("net/minecraft/inventory/Container", "public java.util.List<Slot> field_75151_b; public %s<%s> field_75153_a; protected Slot func_75146_a(Slot s) { return s; }"
         " public boolean func_75145_c(%s p) { return true; } public void func_75134_a(%s p) {} public void func_75130_a(%s i) {}" % (LIST, STACK, PLAYER, PLAYER, INV),
         "abstract class"),
    stub("net/minecraft/inventory/ContainerWorkbench", "public InventoryCrafting field_75162_e; public InventoryCraftResult field_75160_f;"
         " public ContainerWorkbench(%sentity.player.InventoryPlayer i, %s w, %s p) {}" % (N, WORLD, POS), "class", CONTAINER),
    stub("net/minecraft/inventory/InventoryCrafting", "public Container field_70465_c; public InventoryCrafting(Container c, int w, int h) {}"
         " public int func_70302_i_() { return 0; } public %(s)s func_70301_a(int i) { return null; } public %(s)s func_70463_b(int r, int c) { return null; }"
         " public %(s)s func_70298_a(int i, int n) { return null; } public void func_70299_a(int i, %(s)s s) {} public void func_70296_d() {}"
         " public void func_174889_b(%(p)s p) {} public void func_174886_c(%(p)s p) {}" % {"s": STACK, "p": PLAYER}, "class", implements=INV),
    stub("net/minecraft/inventory/InventoryCraftResult", "public void func_70296_d() {}", "class", implements=INV),
    stub("net/minecraft/inventory/ItemStackHelper", "public static %s func_188382_a(java.util.List<%s> l, int i, int n) { return null; }" % (STACK, STACK)),
    stub("net/minecraft/util/NonNullList", "public static <E> NonNullList<E> func_191197_a(int n, E e) { return null; } public E get(int i) { return null; }"
         " public int size() { return 0; }", "class", "java.util.AbstractList<E>", generics="<E>"),
    stub("net/minecraft/nbt/NBTBase"),
    stub("net/minecraft/nbt/NBTTagList", "public int func_74745_c() { return 0; } public NBTTagCompound func_150305_b(int i) { return null; }"
         " public void func_74742_a(NBTBase t) {}", "class", N + "nbt.NBTBase"),
    stub("net/minecraft/nbt/NBTTagCompound", "public NBTTagList func_150295_c(String k, int t) { return null; } public byte func_74771_c(String k) { return 0; }"
         " public void func_74774_a(String k, byte v) {} public void func_74782_a(String k, NBTBase v) {}", "class", N + "nbt.NBTBase"),
    stub("net/minecraft/network/NetworkManager"),
    stub("net/minecraft/network/play/server/SPacketUpdateTileEntity", "public SPacketUpdateTileEntity(%s p, int t, %s n) {} public %s func_148857_g() { return null; }"
         % (POS, TAG, TAG)),
    stub("net/minecraft/tileentity/TileEntity", "protected %s field_174879_c; public %s func_145831_w() { return null; } public %s func_174877_v() { return null; }"
         " public void func_70296_d() {} public %s func_189518_D_() { return null; } public void onDataPacket(%snetwork.NetworkManager n, %s p) {}"
         " public void func_145839_a(%s t) {} public %s func_189515_b(%s t) { return t; } public %s func_189517_E_() { return null; }"
         % (POS, WORLD, POS, UPDATE, N, UPDATE, TAG, TAG, TAG, TAG)),
    stub("net/minecraft/client/gui/inventory/GuiContainer", "public GuiContainer(%s c) {} protected abstract void func_146976_a(float p, int x, int y);" % CONTAINER,
         "abstract class"),
    ("net/minecraftforge/registries/IForgeRegistryEntry.java", "package net.minecraftforge.registries;\npublic interface IForgeRegistryEntry<V> {\n"
     "  class Impl<T extends IForgeRegistryEntry<T>> implements IForgeRegistryEntry<T> { public final T setRegistryName(String name) { return null; } }\n}\n"),
    stub("net/minecraftforge/registries/IForgeRegistry", "void register(V value);", "interface", generics="<V extends IForgeRegistryEntry<V>>"),
    stub(FML + "registry/ForgeRegistries", "public static final net.minecraftforge.registries.IForgeRegistry<%s> BLOCKS = null;"
         " public static final net.minecraftforge.registries.IForgeRegistry<%sitem.Item> ITEMS = null;" % (BLOCK, N)),
    stub(FML + "registry/GameRegistry", "public static void registerTileEntity(Class<? extends %s> c, String n) {}" % TILE),
    stub(FML + "network/IGuiHandler", "Object getServerGuiElement(int id, %(p)s p, %(w)s w, int x, int y, int z); Object getClientGuiElement(int id, %(p)s p,"
         " %(w)s w, int x, int y, int z);" % {"p": PLAYER, "w": WORLD}, "interface"),
    stub(FML + "network/NetworkRegistry", "INSTANCE; public void registerGuiHandler(Object mod, IGuiHandler h) {}", "enum"),
    stub(FML + "event/FMLPreInitializationEvent"),
    (FML + "Mod.java", "package net.minecraftforge.fml.common;\n" + RUNTIME + "\npublic @interface Mod {\n  String modid(); String name(); String version();\n"
     "  " + RUNTIME + " @interface EventHandler {}\n}\n"),
])

SOURCES = {
    "lctest/grid/LcGrid.java": """package lctest.grid;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
@Mod(modid = "lctestgrid", name = "LC tile grid", version = "1.0")
public class LcGrid implements net.minecraftforge.fml.common.network.IGuiHandler {
    public static LcGrid instance;
    @Mod.EventHandler public void pre(net.minecraftforge.fml.common.event.FMLPreInitializationEvent e) {
        instance = this;
        LcTable table = new LcTable();
        ForgeRegistries.BLOCKS.register(table.setRegistryName("table"));
        ForgeRegistries.ITEMS.register(new net.minecraft.item.ItemBlock(table).setRegistryName("table"));
        net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(LcTile.class, "lctestgrid:table");
        net.minecraftforge.fml.common.network.NetworkRegistry.INSTANCE.registerGuiHandler(this, this);
    }
    private static LcMenu menu(net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w, int x, int y, int z) {
        return new LcMenu(p.field_71071_by, (LcTile) w.func_175625_s(new net.minecraft.util.math.BlockPos(x, y, z)));
    }
    public Object getServerGuiElement(int id, net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w, int x, int y, int z) { return menu(p, w, x, y, z); }
    public Object getClientGuiElement(int id, net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w, int x, int y, int z) { return new LcGui(menu(p, w, x, y, z)); }
}
""",
    "lctest/grid/LcGui.java": """package lctest.grid;
public class LcGui extends net.minecraft.client.gui.inventory.GuiContainer {
    public LcGui(net.minecraft.inventory.Container c) { super(c); }
    protected void func_146976_a(float p, int x, int y) {}
}
""",
    "lctest/grid/LcTable.java": """package lctest.grid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
public class LcTable extends net.minecraft.block.BlockContainer {
    public LcTable() { super(net.minecraft.block.material.Material.field_151575_d); }
    public net.minecraft.tileentity.TileEntity func_149915_a(World w, int meta) { return new LcTile(); }
    public net.minecraft.util.EnumBlockRenderType func_149645_b(IBlockState s) { return net.minecraft.util.EnumBlockRenderType.MODEL; }
    public boolean func_180639_a(World w, BlockPos p, IBlockState s, net.minecraft.entity.player.EntityPlayer e, net.minecraft.util.EnumHand h,
            net.minecraft.util.EnumFacing f, float x, float y, float z) {
        if (!w.field_72995_K) e.openGui(LcGrid.instance, 0, w, p.func_177958_n(), p.func_177956_o(), p.func_177952_p());
        return true;
    }
}
""",
    "lctest/grid/LcTile.java": """package lctest.grid;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.NonNullList;
public class LcTile extends net.minecraft.tileentity.TileEntity {
    public NonNullList<ItemStack> grid = NonNullList.func_191197_a(9, ItemStack.field_190927_a);
    private final java.util.Set<LcMatrix> open = new java.util.HashSet<>();
    public void open(LcMatrix m) { open.add(m); }
    public void close(LcMatrix m) { open.remove(m); }
    public void changed() { for (LcMatrix m : open) m.field_70465_c.func_75130_a(m); }
    public void tell() {
        func_70296_d();
        net.minecraft.block.state.IBlockState s = func_145831_w().func_180495_p(func_174877_v());
        func_145831_w().func_184138_a(func_174877_v(), s, s, 3);
    }
    public SPacketUpdateTileEntity func_189518_D_() { return new SPacketUpdateTileEntity(field_174879_c, 0, write(new NBTTagCompound())); }
    public void onDataPacket(net.minecraft.network.NetworkManager n, SPacketUpdateTileEntity p) { read(p.func_148857_g()); }
    public void func_145839_a(NBTTagCompound t) { super.func_145839_a(t); read(t); }
    public NBTTagCompound func_189515_b(NBTTagCompound t) { super.func_189515_b(t); return write(t); }
    public NBTTagCompound func_189517_E_() { return write(super.func_189517_E_()); }
    private void read(NBTTagCompound t) {
        NBTTagList items = t.func_150295_c("Items", 10);
        for (int i = 0; i < items.func_74745_c(); i++) { NBTTagCompound s = items.func_150305_b(i); grid.set(s.func_74771_c("Slot"), new ItemStack(s)); }
        changed();
    }
    private NBTTagCompound write(NBTTagCompound t) {
        NBTTagList items = new NBTTagList();
        for (int i = 0; i < grid.size(); i++) {
            if (grid.get(i).func_190926_b()) continue;
            NBTTagCompound s = new NBTTagCompound();
            s.func_74774_a("Slot", (byte) i);
            grid.get(i).func_77955_b(s);
            items.func_74742_a(s);
        }
        t.func_74782_a("Items", items);
        return t;
    }
}
""",
    "lctest/grid/LcMatrix.java": """package lctest.grid;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.player.EntityPlayer;
public class LcMatrix extends net.minecraft.inventory.InventoryCrafting {
    private net.minecraft.util.NonNullList<ItemStack> stackList;
    private final LcTile tile;
    public LcMatrix(net.minecraft.inventory.Container c, LcTile t) { super(c, 3, 3); stackList = t.grid; tile = t; }
    @Override public int func_70302_i_() { return stackList.size(); }
    @Override public ItemStack func_70301_a(int i) { return i >= func_70302_i_() ? ItemStack.field_190927_a : stackList.get(i); }
    @Override public ItemStack func_70463_b(int r, int c) { return r >= 0 && r < 3 ? func_70301_a(r + c * 3) : ItemStack.field_190927_a; }
    @Override public ItemStack func_70298_a(int i, int n) {
        ItemStack s = net.minecraft.inventory.ItemStackHelper.func_188382_a(stackList, i, n);
        if (!s.func_190926_b()) tile.changed();
        return s;
    }
    @Override public void func_70299_a(int i, ItemStack s) { stackList.set(i, s); tile.changed(); }
    @Override public void func_70296_d() { tile.tell(); }
    @Override public void func_174889_b(EntityPlayer p) { super.func_174889_b(p); tile.open(this); }
    @Override public void func_174886_c(EntityPlayer p) { super.func_174886_c(p); tile.close(this); }
}
""",
    "lctest/grid/LcResult.java": """package lctest.grid;
public class LcResult extends net.minecraft.inventory.InventoryCraftResult {
    private final LcTile tile;
    public LcResult(LcTile t) { tile = t; }
    @Override public void func_70296_d() { tile.tell(); }
}
""",
    "lctest/grid/LcMenu.java": """package lctest.grid;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
public class LcMenu extends net.minecraft.inventory.ContainerWorkbench {
    private final LcTile tile;
    public LcMenu(InventoryPlayer inv, LcTile t) {
        super(inv, t.func_145831_w(), t.func_174877_v());
        tile = t;
        field_75151_b.clear();
        field_75153_a.clear();
        field_75162_e = new LcMatrix(this, t);
        field_75162_e.func_174889_b(inv.field_70458_d);
        field_75160_f = new LcResult(t);
        func_75146_a(new net.minecraft.inventory.SlotCrafting(inv.field_70458_d, field_75162_e, field_75160_f, 0, 124, 35));
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) func_75146_a(new Slot(field_75162_e, c + r * 3, 30 + c * 18, 17 + r * 18));
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) func_75146_a(new Slot(inv, c + r * 9 + 9, 8 + c * 18, 84 + r * 18));
        for (int c = 0; c < 9; c++) func_75146_a(new Slot(inv, c, 8 + c * 18, 142));
        t.changed();
    }
    @Override public boolean func_75145_c(EntityPlayer p) { return true; }
    @Override public void func_75134_a(EntityPlayer p) { super.func_75134_a(p); field_75162_e.func_174886_c(p); }
}
""",
}

RESOURCES = {
    "mcmod.info": b'[{"modid": "lctestgrid", "name": "LC tile grid", "version": "1.0", "mcversion": "1.12.2"}]',
    "pack.mcmeta": b'{"pack": {"pack_format": 3, "description": "lctestgrid"}}',
    "assets/lctestgrid/recipes/clay_of_flint.json": b'{"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "minecraft:flint"}],'
                                                    b' "result": {"item": "minecraft:clay_ball", "count": 9}}',
    "assets/lctestgrid/blockstates/table.json": b'{"variants": {"normal": {"model": "lctestgrid:table"}}}',
    "assets/lctestgrid/models/block/table.json": b'{"parent": "block/cube_all", "textures": {"all": "lctestgrid:blocks/table"}}',
    "assets/lctestgrid/models/item/table.json": b'{"parent": "lctestgrid:block/table"}',
    "assets/lctestgrid/textures/blocks/table.png": png(160, 110, 60),
}


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = os.path.join(sys.argv[1], "lctestgrid-1.0.jar")
    os.makedirs(sys.argv[1], exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        src, classes = os.path.join(tmp, "src"), os.path.join(tmp, "classes")
        sources = dict(STUBS)
        sources.update(SOURCES)
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8") as f:
                f.write(text)
        subprocess.run([javac(), "--release", "8", "-proc:none", "-nowarn", "-Xlint:-options", "-d", classes] + [os.path.join(src, rel) for rel in sources], check=True)
        with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
            for name, data in sorted(RESOURCES.items()):
                z.writestr(name, data)
            for name in sorted(os.listdir(os.path.join(classes, "lctest", "grid"))):
                z.write(os.path.join(classes, "lctest", "grid", name), "lctest/grid/" + name)
    print(out)


if __name__ == "__main__":
    main()
