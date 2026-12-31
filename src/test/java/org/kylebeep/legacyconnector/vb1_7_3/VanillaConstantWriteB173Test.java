package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.block.material.Material;
import legacyconnector.vb1_7_3.net.minecraft.src.ModLoader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/**
 * A mod that replaced a vanilla block cleared its id, built its own block there and wrote the vanilla constant through ModLoader
 * reflection. The layer serves those constants at run time; a write holds for every later read, as in the game.
 */
class VanillaConstantWriteB173Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** What Block's constructor writes for its id beside the block itself: the game's own rows are put back after each test. */
    private static Object[] rows() {
        return new Object[] {Block.BLOCKS_OPAQUE, Block.BLOCKS_WITH_ENTITY, Block.BLOCKS_LIGHT_OPACITY, Block.BLOCKS_ALLOW_VISION, Block.BLOCKS_LIGHT_LUMINANCE,
                Block.BLOCKS_IGNORE_META_UPDATE};
    }

    private Object[] before;

    @BeforeEach
    void keepRows() {
        VanillaB173.init();
        before = rows();
        for (int i = 0; i < before.length; i++) before[i] = before[i] instanceof int[] n ? n.clone() : ((boolean[]) before[i]).clone();
    }

    @AfterEach
    void putRowsBack() {
        Object[] now = rows();
        for (int i = 0; i < now.length; i++) System.arraycopy(before[i], 0, now[i], 0, java.lang.reflect.Array.getLength(now[i]));
    }

    static final class Replacement extends Block {
        Replacement(int id) { super(id, Material.SOIL); }
    }

    @Test
    void writingTheIdTablesEntryIsAccepted() throws Exception {
        int[] mark = ContentB173.mark();
        int id = VanillaB173.constantId(true, "FARMLAND");
        Block before = Block.BLOCKS[id];
        try {
            assertEquals(60, id);
            Block.BLOCKS[id] = null;
            Block mine = new Replacement(id);
            assertSame(mine, Block.BLOCKS[id]);
            ModLoader.setPrivateValue(Block.class, null, "FARMLAND", mine);
            assertSame(mine, ModLoader.getPrivateValue(Block.class, null, "aB"));
            ModLoader.setPrivateValue(Block.class, null, "aB", mine);
        } finally {
            Block.BLOCKS[id] = before;
            VanillaB173.assignConstant(true, "FARMLAND", before);
            ContentB173.release(mark);
        }
    }

    @Test
    void aWriteTheGameRefusedFails() {
        assertThrows(Exception.class, () -> ModLoader.setPrivateValue(Block.class, null, "FARMLAND", new Object()));
        assertThrows(Exception.class, () -> ModLoader.setPrivateValue(Block.class, null, "notAField", null));
    }

    /**
     * Better Coal's way: both slots emptied, then every field of Block compared with the constants, final taken off through Field.modifiers and the new
     * block written. The calls are the ones the loader puts in the place of java.lang.reflect's.
     */
    @Test
    void aModFindsTheConstantAmongBlocksFieldsAndReplacesIt() throws Exception {
        int[] mark = ContentB173.mark();
        Block ore = (Block) VanillaB173.constant(true, "COAL_ORE"), torch = (Block) VanillaB173.constant(true, "TORCH");
        Block[] mine = new Block[2];
        int failed = 0;
        try {
            assertSame(Block.BLOCKS[16], ore);
            Block.BLOCKS[16] = null;
            Block.BLOCKS[50] = null;
            for (var field : ReflectionCompat.getDeclaredFields(Block.class)) {
                try {
                    for (int i = 0; i < 2; i++) {
                        String name = i == 0 ? "COAL_ORE" : "TORCH";
                        if (!((Block) ReflectionCompat.get(field, null)).equals(VanillaB173.constant(true, name))) continue;
                        ReflectionCompat.setAccessible(field, true);
                        var modifiers = ReflectionCompat.getDeclaredField(java.lang.reflect.Field.class, "modifiers");
                        ReflectionCompat.setAccessible(modifiers, true);
                        assertTrue(java.lang.reflect.Modifier.isFinal(ReflectionCompat.getModifiers(field)));
                        ReflectionCompat.set(modifiers, field, ReflectionCompat.getModifiers(field) & -17);
                        assertFalse(java.lang.reflect.Modifier.isFinal(ReflectionCompat.getModifiers(field)));
                        assertTrue(java.lang.reflect.Modifier.isStatic(ReflectionCompat.getModifiers(field)));
                        ReflectionCompat.set(field, null, mine[i] = new Replacement(i == 0 ? 16 : 50));
                    }
                } catch (Exception e) {
                    failed++; // the mod's own catch: fields that are no Block
                }
            }
            assertTrue(failed > 0);
            assertSame(mine[0], Block.BLOCKS[16]);
            assertSame(mine[1], Block.BLOCKS[50]);
            assertSame(mine[0], VanillaB173.constant(true, "COAL_ORE"));
            assertSame(mine[1], org.kylebeep.legacyconnector.core.synth.Synth.getField(null, "net.minecraft.block.Block.TORCH", null));
        } finally {
            Block.BLOCKS[16] = ore;
            Block.BLOCKS[50] = torch;
            VanillaB173.assignConstant(true, "COAL_ORE", ore);
            VanillaB173.assignConstant(true, "TORCH", torch);
            ContentB173.release(mark);
        }
    }

    @Test
    void blocksFieldsAreInBetasOrder() {
        var fields = ReflectionCompat.getDeclaredFields(Block.class);
        assertEquals("BLOCKS", fields[9].getName());
        assertSame(VanillaB173.constant(true, "STONE"), assertDoesNotThrow(() -> ReflectionCompat.get(fields[17], null)));
    }
}
