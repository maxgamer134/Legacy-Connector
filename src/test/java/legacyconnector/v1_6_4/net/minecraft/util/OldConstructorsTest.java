package legacyconnector.v1_6_4.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockChest;
import legacyconnector.v1_7_10.net.minecraft.block.BlockFence;
import legacyconnector.v1_7_10.net.minecraft.block.BlockFlower;
import legacyconnector.v1_7_10.net.minecraft.block.BlockPistonBase;
import legacyconnector.v1_7_10.net.minecraft.block.BlockRail;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSlab;
import legacyconnector.v1_7_10.net.minecraft.block.BlockTorch;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBucket;
import legacyconnector.v1_7_10.net.minecraft.item.ItemSeedFood;
import legacyconnector.v1_7_10.net.minecraft.item.ItemSeeds;
import legacyconnector.v1_7_10.net.minecraft.item.ItemTool;
import legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.ItemFluidContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.kylebeep.legacyconnector.loader.synth.SynthDemand;
import org.kylebeep.legacyconnector.loader.transform.Hierarchy;
import org.kylebeep.legacyconnector.loader.transform.LinkReport;
import org.kylebeep.legacyconnector.loader.transform.ShimLinker;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * What the numbers of old constructors mean: a class of a mod extends the game's as it did up to 1.6.4 ({@code super(id, 3, material, blocks)}), goes through
 * the linker and is made against the real classes of the layer. The meanings are those of the original constructors of 1.4.7, 1.5.2 and 1.6.4.
 */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class OldConstructorsTest implements Opcodes {
    private static final IdRegistry.Resolver NO_OBJECTS = new IdRegistry.Resolver() {
        public Object block(String n) { return null; }
        public Object item(String n) { return null; }
        public Object biome(String f) { return null; }
        public Object potion(String f) { return null; }
        public Object enchantment(String f) { return null; }
    };
    private static final String BLOCKS = "[" + Type.getDescriptor(Block.class), MATERIAL = Type.getDescriptor(Item.ToolMaterial.class);
    private static int made;

    @BeforeEach
    void freshTables() {
        Ids.useForTest(IdRegistry.vanilla(NO_OBJECTS).logTo(s -> {}), new Block[IdRegistry.Kind.BLOCK.size], new Item[IdRegistry.Kind.ITEM.size]);
    }

    @AfterAll
    static void leaveNoTables() {
        Ids.forgetForTest();
    }

    private static class Plain extends Block {
        Plain(int id) {
            super(Material.rock);
            Ids.claimBlock(this, id);
        }
    }

    private static void add(Map<String, ClassInfo> shim, Class<?> c) throws Exception {
        if (c == null || shim.containsKey(Type.getInternalName(c))) return;
        ClassNode n = new ClassNode();
        try (var in = c.getResourceAsStream("/" + Type.getInternalName(c) + ".class")) {
            if (in == null) return;
            new ClassReader(in.readAllBytes()).accept(n, ClassReader.SKIP_CODE);
        }
        shim.put(n.name, ClassInfo.of(n));
        add(shim, c.getSuperclass());
        for (Class<?> i : c.getInterfaces()) add(shim, i);
    }

    /** {@code class Mod extends sup { Mod(args) { super(args); } }}, linked as a jar of that version. */
    private static ClassNode linked(LegacyVersion version, Class<?> sup, String desc) throws Exception {
        Map<String, ClassInfo> shim = new HashMap<>();
        for (Class<?> c : new Class<?>[] {sup, Block.class, Item.class, legacyconnector.v1_6_4.facade.net.minecraft.block.Block.class,
                legacyconnector.v1_6_4.facade.net.minecraft.item.Item.class}) add(shim, c);
        Hierarchy h = new Hierarchy(new ShimIndex(shim), null, Map.of(), version);
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = "legacyconnector/v1_6_4/net/minecraft/util/OldConstructorsTest$Mod" + made++;
        n.superName = Type.getInternalName(sup);
        MethodNode ctor = new MethodNode(ACC_PUBLIC, "<init>", desc, null, null);
        ctor.visitVarInsn(ALOAD, 0);
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            ctor.visitVarInsn(t.getOpcode(ILOAD), slot);
            slot += t.getSize();
        }
        ctor.visitMethodInsn(INVOKESPECIAL, n.superName, "<init>", desc, false);
        ctor.visitInsn(RETURN);
        ctor.maxLocals = slot;
        ctor.maxStack = slot;
        n.methods.add(ctor);
        h.addLocal(ClassInfo.of(n));
        ShimLinker.apply(n, h, new LinkReport(), new SynthDemand());
        return n;
    }

    @SuppressWarnings("unchecked")
    private static <T> T make(LegacyVersion version, Class<T> sup, String desc, Object... args) throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        linked(version, sup, desc).accept(w);
        Class<?> mod = java.lang.invoke.MethodHandles.lookup().defineClass(w.toByteArray());
        return (T) mod.getDeclaredConstructors()[0].newInstance(args);
    }

    private static Object read(Object o, Class<?> owner, String field) throws Exception {
        var f = owner.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(o);
    }

    @Test
    void aToolKeepsItsDamageAndItsBlocks() throws Exception {
        Block mine = new Plain(3000);
        for (LegacyVersion v : List.of(LegacyVersion.V1_4_7, LegacyVersion.V1_5_2)) {
            ItemTool tool = make(v, ItemTool.class, "(II" + MATERIAL + BLOCKS + ")V", 5000, 3, Item.ToolMaterial.IRON, new Block[] {mine});
            assertEquals(3 + Item.ToolMaterial.IRON.getDamageVsEntity(), (float) read(tool, ItemTool.class, "damageVsEntity"), v.toString());
            assertTrue(tool.effectiveBlocksTool.contains(mine), v.toString());
        }
        ItemTool tool = make(LegacyVersion.V1_6_4, ItemTool.class, "(IF" + MATERIAL + BLOCKS + ")V", 5001, 2.5F, Item.ToolMaterial.IRON, new Block[] {mine});
        assertEquals(2.5F + Item.ToolMaterial.IRON.getDamageVsEntity(), (float) read(tool, ItemTool.class, "damageVsEntity"));
        assertTrue(tool.effectiveBlocksTool.contains(mine));
        assertSame(tool, Ids.item(5001 + 256));
    }

    /** Also when the crop is made after its seeds. */
    @Test
    void seedsKnowTheirCrop() throws Exception {
        ItemSeeds seeds = make(LegacyVersion.V1_5_2, ItemSeeds.class, "(III)V", 5000, 3000, 3001);
        ItemSeedFood food = make(LegacyVersion.V1_6_4, ItemSeedFood.class, "(IIFII)V", 5001, 4, 0.5F, 3000, 3001);
        Block crop = new Plain(3000);
        for (IPlantable p : List.of(seeds, food)) assertSame(crop, p.getPlant(null, 0, 0, 0));
        assertEquals(4, food.getHealAmount(null));
        assertSame(food, Ids.item(5001 + 256));
    }

    @Test
    void aBucketKeepsWhatIsInIt() throws Exception {
        ItemBucket full = make(LegacyVersion.V1_6_4, ItemBucket.class, "(II)V", 5000, 3000);
        ItemBucket empty = make(LegacyVersion.V1_4_7, ItemBucket.class, "(II)V", 5001, 0);
        Block liquid = new Plain(3000);
        assertSame(liquid, full.mcc$contained());
        assertSame(Blocks.air, empty.mcc$contained());
    }

    @Test
    void theOnlyNumberOfABlockIsItsId() throws Exception {
        BlockChest chest = make(LegacyVersion.V1_4_7, BlockChest.class, "(I)V", 3000);
        assertEquals(0, chest.chestType);
        assertSame(chest, Ids.block(3000));
        for (LegacyVersion v : List.of(LegacyVersion.V1_5_2, LegacyVersion.V1_6_4)) {
            int id = 3001 + v.ordinal() * 2;
            BlockFlower flower = make(v, BlockFlower.class, "(I)V", id);
            assertSame(flower, Ids.block(id), v.toString());
            BlockTorch torch = make(v, BlockTorch.class, "(I)V", id + 1);
            assertSame(torch, Ids.block(id + 1), v.toString());
        }
    }

    @Test
    void aFluidContainerHasItsIdAndItsCapacity() throws Exception {
        ItemFluidContainer cell = make(LegacyVersion.V1_6_4, ItemFluidContainer.class, "(II)V", 5000, 4000);
        assertEquals(4000, read(cell, ItemFluidContainer.class, "capacity"));
        assertSame(cell, Ids.item(5000 + 256));
    }

    @Test
    void aBlockOf147IsDrawnWithItsTile() throws Exception {
        BlockRail rail = make(LegacyVersion.V1_4_7, BlockRail.class, "(IIZ)V", 3000, 99, true);
        assertEquals(99, rail.blockIndexInTexture);
        assertEquals(true, read(rail, BlockRail.class.getSuperclass(), "isPowered"));
        assertSame(rail, Ids.block(3000));
        BlockPistonBase piston = make(LegacyVersion.V1_4_7, BlockPistonBase.class, "(IIZ)V", 3001, 98, true);
        assertEquals(98, piston.blockIndexInTexture);
        assertEquals(true, read(piston, BlockPistonBase.class, "isSticky"));
        BlockFence fence = make(LegacyVersion.V1_4_7, BlockFence.class, "(II)V", 3002, 97);
        assertEquals(97, fence.blockIndexInTexture);
        assertSame(Material.wood, fence.getMaterial());
    }

    @Test
    void theStoneSlabIsOfRockAndInItsTab() throws Exception {
        BlockSlab slab = make(LegacyVersion.V1_6_4, BlockSlab.class, "(IZ)V", 3000, false);
        assertSame(Material.rock, slab.getMaterial());
        assertSame(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabBlock, slab.getCreativeTabToDisplayOn());
    }

    private static class Generator extends legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator {
        Generator() {}

        Generator(boolean notify) {
            super(notify);
        }

        @Override
        public boolean generate(legacyconnector.v1_7_10.net.minecraft.world.World world, java.util.Random random, int x, int y, int z) {
            return false;
        }
    }

    /** {@code setBlockAndMetadata} of 1.6.4 and older: flag 2 while land is made, 3 only for a generator made to tell the neighbours. */
    @Test
    void aGeneratorTellsTheNeighboursOnlyWhenItWasMadeTo() throws Exception {
        List<Integer> flags = new java.util.ArrayList<>();
        var world = new legacyconnector.v1_7_10.net.minecraft.world.World(org.kylebeep.legacyconnector.BlocksLevel.of(Map.of())) {
            @Override
            public boolean setBlock(int x, int y, int z, Block block, int meta, int flag) {
                flags.add(flag);
                return true;
            }
        };
        new Plain(3000);
        for (Generator g : List.of(new Generator(), new Generator(false), new Generator(true))) {
            legacyconnector.v1_6_4.facade.net.minecraft.world.gen.feature.WorldGenerator.setBlockAndMetadata(g, world, 0, 64, 0, 3000, 2);
        }
        assertEquals(List.of(2, 2, 3), flags);
    }
}
