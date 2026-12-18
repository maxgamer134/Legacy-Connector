package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockSlime;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.core.StaticFields;

/**
 * Forge 1.12.2 let a mod register its block, item or potion under a vanilla name, replacing the entry: the world's block or effect of that
 * name ran the mod's code. The vanilla modern block or effect stays and runs the mod's object; the name, its id and the vanilla constants
 * answer the mod's object, and no second entry is made.
 */
class VanillaSwap1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final java.util.List<Runnable> UNDO = new java.util.ArrayList<>();

    /** Puts the vanilla objects back for the other tests of this JVM. */
    @AfterAll
    static void restore() {
        for (int i = UNDO.size() - 1; i >= 0; i--) UNDO.get(i).run();
    }

    private static void keep(Class<?> owner, String field, Object vanilla, Object modern) throws Exception {
        var f = owner.getField(field);
        UNDO.add(() -> {
            try {
                StaticFields.set(f, vanilla);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            VanillaSwap1122.forget(modern);
        });
    }

    /** A mod's slime block: bounces as vanilla's and counts what touches it. */
    static class Springy extends BlockSlime {
        int collisions;

        @Override
        public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
            collisions++;
        }

        @Override
        public void onLanded(World world, Entity entity) {
            super.onLanded(world, entity);
        }
    }

    @Test
    void aModsBlockUnderAVanillaNameRunsInTheVanillaBlock() throws Exception {
        var name = new ResourceLocation("minecraft", "slime");
        Block vanilla = Registries1122.BLOCKS.getValue(name);
        assertNotNull(vanilla);
        assertSame(vanilla, Blocks.SLIME_BLOCK);
        var modern = net.minecraft.world.level.block.Blocks.SLIME_BLOCK;
        assertSame(modern, vanilla.mcc$modern);
        int id = Registries1122.BLOCKS.getID(vanilla);
        int modernBlocks = BuiltInRegistries.BLOCK.size();
        keep(Blocks.class, "SLIME_BLOCK", vanilla, modern);

        Springy springy = new Springy();
        springy.setRegistryName(name);
        Registries1122.BLOCKS.register(springy);
        UNDO.add(() -> Registries1122.BLOCKS.register(vanilla));

        // the name, its id, the delegate and the Blocks constant answer the mod's block; no second entry anywhere
        assertSame(springy, Registries1122.BLOCKS.getValue(name));
        assertEquals(id, Registries1122.BLOCKS.getID(springy));
        assertSame(springy, vanilla.delegate.get());
        assertSame(springy, Blocks.SLIME_BLOCK);
        assertEquals(name, springy.getRegistryName());
        assertEquals(modernBlocks, BuiltInRegistries.BLOCK.size());
        // the world's slime block reads as the mod's, and the mod's states place vanilla's
        assertSame(modern, springy.mcc$modern);
        assertSame(springy, StatesBridge1122.legacyBlock(modern.defaultBlockState()));
        assertSame(springy, StatesBridge1122.toLegacy(modern.defaultBlockState()).getBlock());
        assertSame(modern, StatesBridge1122.toModern(springy.getDefaultState()).getBlock());
        // the hooks the mod's class declares are forwarded, the others stay vanilla's
        var swap = VanillaSwap1122.swapOf(modern);
        assertNotNull(swap);
        assertSame(springy, swap.replacement());
        assertTrue(swap.collision);
        assertTrue(swap.landed);
        assertFalse(swap.walk);
        assertFalse(swap.tick);
        assertNull(VanillaSwap1122.swapOf(net.minecraft.world.level.block.Blocks.STONE));
    }

    /** A mod's obsidian with its own breaking and ticks, passing the break on to the base class. */
    static class Crumbling extends Block {
        int broken, ticks;

        Crumbling() {
            super(Material.ROCK);
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            broken++;
            super.breakBlock(world, pos, state);
        }

        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {
            ticks++;
        }
    }

    @Test
    void aSuperCallOfAForwardedHookRunsTheVanillaBehaviourOnce() throws Exception {
        var crumbling = new Crumbling();
        crumbling.setRegistryName("minecraft", "obsidian");
        var vanilla = Registries1122.BLOCKS.getValue(new ResourceLocation("minecraft", "obsidian"));
        var modern = (net.minecraft.world.level.block.Block) vanilla.mcc$modern;
        keep(Blocks.class, "OBSIDIAN", vanilla, modern);
        assertTrue(VanillaSwap1122.adoptBlock(vanilla, crumbling));
        var swap = VanillaSwap1122.swapOf(modern);
        assertTrue(swap.broken);
        assertTrue(swap.tick);
        assertTrue(swap.randomTick);
        int[] vanillaRuns = {0};
        VanillaSwap1122.forward("onRemove", swap, () -> vanillaRuns[0]++, () -> crumbling.breakBlock(null, null, null));
        assertEquals(1, crumbling.broken);
        assertEquals(1, vanillaRuns[0]);
        // an override that does not call super leaves the vanilla call out
        VanillaSwap1122.forward("tick", swap, () -> vanillaRuns[0]++, () -> crumbling.updateTick(null, null, null, new Random()));
        assertEquals(1, crumbling.ticks);
        assertEquals(1, vanillaRuns[0]);
        // outside a forwarded call the base class does what it always did
        assertFalse(VanillaSwap1122.superToVanilla(crumbling));
    }

    /** A block with tile entities cannot run in a vanilla block that has none. */
    static class Vault extends Block {
        Vault() {
            super(Material.ROCK);
        }

        @Override
        public boolean hasTileEntity(IBlockState state) {
            return true;
        }
    }

    @Test
    void aBlockTheVanillaBlockCannotHoldIsNotSwapped() {
        var vault = new Vault();
        vault.setRegistryName("minecraft", "bookshelf");
        var vanilla = Registries1122.BLOCKS.getValue(new ResourceLocation("minecraft", "bookshelf"));
        assertFalse(VanillaSwap1122.adoptBlock(vanilla, vault));
        assertNull(VanillaSwap1122.swapOf((net.minecraft.world.level.block.Block) vanilla.mcc$modern));
    }

    /** A mod's saturation, ticking on its own schedule. */
    static class Sated extends Potion {
        int performed;

        Sated() {
            super(false, 0xF82423);
        }

        @Override
        public void performEffect(EntityLivingBase entity, int amplifier) {
            performed++;
        }

        @Override
        public boolean isReady(int duration, int amplifier) {
            return duration % 7 == 0;
        }
    }

    @Test
    void aModsPotionUnderAVanillaNameRunsInTheVanillaEffect() throws Exception {
        var name = new ResourceLocation("minecraft", "saturation");
        Potion vanilla = MobEffects.SATURATION;
        assertSame(vanilla, Registries1122.POTIONS.getValue(name));
        var modern = vanilla.mcc$modern().value();
        int effects = BuiltInRegistries.MOB_EFFECT.size();
        keep(MobEffects.class, "SATURATION", vanilla, modern);

        var sated = new Sated();
        sated.setRegistryName(name);
        Registries1122.POTIONS.register(sated);
        UNDO.add(() -> Registries1122.POTIONS.register(vanilla));

        assertSame(sated, Registries1122.POTIONS.getValue(name));
        assertSame(sated, MobEffects.SATURATION);
        assertEquals(effects, BuiltInRegistries.MOB_EFFECT.size());
        var swap = VanillaSwap1122.effectSwapOf(modern);
        assertNotNull(swap);
        assertTrue(swap.ticks);
        assertTrue(swap.ready);
        assertEquals(Boolean.TRUE, VanillaSwap1122.shouldApply(swap, 14, 0));
        assertEquals(Boolean.FALSE, VanillaSwap1122.shouldApply(swap, 15, 0));
        assertNull(VanillaSwap1122.effectSwapOf(net.minecraft.world.effect.MobEffects.REGENERATION.value()));
    }

    @Test
    void aModsItemUnderAVanillaNameAnswersLegacyLookups() throws Exception {
        var name = new ResourceLocation("minecraft", "stick");
        Item vanilla = Registries1122.ITEMS.getValue(name);
        assertNotNull(vanilla);
        keep(Items.class, "STICK", vanilla, null);
        var twig = new Item();
        twig.setRegistryName(name);
        Registries1122.ITEMS.register(twig);
        UNDO.add(() -> Registries1122.ITEMS.register(vanilla));
        assertSame(twig, Registries1122.ITEMS.getValue(name));
        assertSame(twig, Items.STICK);
        assertSame(vanilla.mcc$vanillaModern, twig.mcc$vanillaModern);
    }
}
