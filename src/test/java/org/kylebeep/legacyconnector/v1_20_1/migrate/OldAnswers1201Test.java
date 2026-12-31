package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Map;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.modprobes.ModProbes;
import org.kylebeep.legacyconnector.testsupport.ModJars;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/** Methods of a mod's own classes that 1.21.1 no longer asks are asked again, and only those of a mod hosted in place. */
class OldAnswers1201Test {
    @TempDir(cleanup = CleanupMode.NEVER)
    static Path dir;
    private static ModJars mod;
    private static ModJars shimmed;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        mod = ModJars.hostedAs(dir, "1.20.1");
        shimmed = ModJars.hostedAs(dir, "1.12.2");
        ((MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze();
        ((MappedRegistry<?>) BuiltInRegistries.ITEM).unfreeze();
    }

    private static <S> S make(ModJars jar, Class<? extends S> probe, Class<S> as) throws ReflectiveOperationException, ClassNotFoundException {
        return jar.get(probe, as).getConstructor().newInstance();
    }

    private static Object field(Object probe, String name) throws ReflectiveOperationException {
        return probe.getClass().getField(name).get(probe);
    }

    @Test
    void aSlotIsToldItsOwnWayThatItWasEmptied() throws Exception {
        Slot slot = Allocated.of(mod.get(ModProbes.OldSlot.class, Slot.class));
        assertTrue(OldAnswers1201.emptiedByPlayer(slot, ItemStack.EMPTY));
        assertEquals(1, field(slot, "told"));
        // the new form is the mod's own as well: the game's call reaches it
        Slot both = Allocated.of(mod.get(ModProbes.BothSlot.class, Slot.class));
        assertFalse(OldAnswers1201.emptiedByPlayer(both, ItemStack.EMPTY));
        assertEquals(0, field(both, "told"));
        Slot other = Allocated.of(shimmed.get(ModProbes.OldSlot.class, Slot.class));
        assertFalse(OldAnswers1201.emptiedByPlayer(other, ItemStack.EMPTY));
        assertFalse(OldAnswers1201.emptiedByPlayer(Allocated.of(ModProbes.OldSlot.class), ItemStack.EMPTY), "a class of no translated jar");
    }

    @Test
    void theRepairRatioIsReadInTheOldMeasure() throws Exception {
        Item own = make(mod, ModProbes.RatioItem.class, Item.class);
        ItemStack owned = new ItemStack(own);
        assertTrue(OldAnswers1201.oldRepairRatio(owned));
        assertEquals(2.0F, OldAnswers1201.repairRatio(owned));
        assertEquals(2.0F, OldAnswers1201.repairRatio(own, owned));
        ItemStack plain = new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        assertFalse(OldAnswers1201.oldRepairRatio(plain));
        assertEquals(2.0F, OldAnswers1201.repairRatio(plain), "1.21.1's 1.0 read as 1.20.1's 2.0");
        assertEquals(2.0F, OldAnswers1201.repairRatio(plain.getItem(), plain));
        assertEquals(2.0F, OldAnswers1201.superRepairRatio(own, owned));
    }

    @Test
    void twoRepairedPointsCostOneOfTheOrb() throws Exception {
        ItemStack owned = new ItemStack(make(mod, ModProbes.RatioItem.class, Item.class));
        assertEquals(6, OldAnswers1201.xpLeft(owned, 10, 8, 8));
        assertEquals(1, OldAnswers1201.xpLeft(owned, 1, 1, 1), "one point is free");
        assertEquals(-5, OldAnswers1201.xpLeft(owned, 10, 30, 3), "nothing is left");
        assertEquals(8, OldAnswers1201.xpLeft(new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE), 10, 8, 8));
    }

    /** The place the mixin names: value, points on offer, points used and the rest are the method's four numbers, each stored once. */
    @Test
    void theOrbsRestIsTheFourthNumber() throws Exception {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = net.minecraft.world.entity.ExperienceOrb.class.getResourceAsStream("ExperienceOrb.class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
        }
        var method = node.methods.stream().filter(m -> m.name.equals("repairPlayerItems")).findFirst().orElseThrow();
        assertEquals("(Lnet/minecraft/server/level/ServerPlayer;I)I", method.desc);
        var stores = new java.util.ArrayList<org.objectweb.asm.tree.VarInsnNode>();
        for (var in : method.instructions) {
            if (in instanceof org.objectweb.asm.tree.VarInsnNode v && v.getOpcode() == org.objectweb.asm.Opcodes.ISTORE) stores.add(v);
        }
        assertEquals(3, stores.size());
        assertTrue(stores.get(0).var < stores.get(1).var && stores.get(1).var < stores.get(2).var);
        assertEquals(org.objectweb.asm.Opcodes.ISUB, stores.get(2).getPrevious().getOpcode());
        assertEquals(1, method.localVariables.stream().filter(v -> v.desc.equals("Lnet/minecraft/world/item/ItemStack;")).count());
    }

    @Test
    void foodThatCannotBePlacedKeepsItsOwnUse() throws Exception {
        Item meal = make(mod, ModProbes.Meal.class, Item.class);
        assertEquals(InteractionResult.FAIL, OldAnswers1201.eatenWhenNotPlaced(meal, null, null, null));
        assertEquals(1, field(meal, "used"));
        meal.getClass().getField("consume").set(meal, true);
        assertEquals(InteractionResult.CONSUME_PARTIAL, OldAnswers1201.eatenWhenNotPlaced(meal, null, null, null));
        assertNull(OldAnswers1201.eatenWhenNotPlaced(net.minecraft.world.item.Items.BREAD, null, null, null), "no use of its own");
    }

    @SuppressWarnings("unchecked")
    private static <V> Map<String, V> notes(String name) throws ReflectiveOperationException {
        var field = LegacyCallers.class.getDeclaredField(name);
        field.setAccessible(true);
        return (Map<String, V>) field.get(null);
    }

    /** The blocks here are unregistered or the game's, so their namespace is {@code minecraft}: the notes are given for it and taken back. */
    @Test
    void whatLavaLightsBurnsForA120ModWithoutItsOwnAnswer() throws Exception {
        Map<String, Boolean> inPlace = notes("IN_PLACE");
        Map<String, String> registeredBy = notes("REGISTERED_BY");
        Boolean wasInPlace = inPlace.get("minecraft");
        String wasRegisteredBy = registeredBy.get("minecraft");
        try {
            var planks = Blocks.OAK_PLANKS.defaultBlockState();
            inPlace.put("minecraft", true);
            registeredBy.put("minecraft", "");
            assertTrue(OldAnswers1201.burnsLikeLava(planks));
            assertFalse(OldAnswers1201.burnsLikeLava(Blocks.STONE.defaultBlockState()), "lava lights no stone");
            assertFalse(OldAnswers1201.burnsLikeLava(make(mod, ModProbes.Fireproof.class, net.minecraft.world.level.block.Block.class).defaultBlockState()), "its own isFlammable");
            registeredBy.put("minecraft", "1.20");
            assertTrue(OldAnswers1201.burnsLikeLava(planks));
            registeredBy.put("minecraft", "1.19.2");
            assertFalse(OldAnswers1201.burnsLikeLava(planks));
            registeredBy.put("minecraft", "");
            inPlace.put("minecraft", false);
            assertFalse(OldAnswers1201.burnsLikeLava(planks), "not a hosted mod's block");
        } finally {
            if (wasInPlace == null) inPlace.remove("minecraft"); else inPlace.put("minecraft", wasInPlace);
            if (wasRegisteredBy == null) registeredBy.remove("minecraft"); else registeredBy.put("minecraft", wasRegisteredBy);
        }
    }

    private static <T extends LivingEntity> T at(Class<T> type, double x) throws ReflectiveOperationException {
        T mob = Allocated.of(type);
        Allocated.set(mob, Entity.class, "position", new Vec3(x, 0, 0));
        Allocated.set(mob, Entity.class, "dimensions", EntityDimensions.scalable(0.5F, 1));
        return mob;
    }

    @Test
    void theMobsOwnReachAndDistanceDecideAHit() throws Exception {
        Cow far = at(Cow.class, 6);
        Mob plain = at(Cow.class, 0);
        assertFalse(HitRules1201.reaches(plain, far, true), "the formula: 36 > 1.6");
        assertTrue(HitRules1201.reaches(at(mod.get(ModProbes.LongArm.class, Cow.class), 0), far, true));
        assertFalse(HitRules1201.reaches(at(mod.get(ModProbes.LongArm.class, Cow.class), 0), at(Cow.class, 11), true));
        Mob near = at(mod.get(ModProbes.Near.class, Cow.class), 0);
        assertTrue(HitRules1201.reaches(near, far, true), "its own distance against the formula");
        assertFalse(HitRules1201.reaches(at(mod.get(ModProbes.FarSighted.class, Cow.class), 0), at(Cow.class, 1), true), "101 > 100");
        assertEquals(Boolean.TRUE, HitRules1201.withinReach(at(mod.get(ModProbes.LongArm.class, Cow.class), 0), far));
        assertFalse(HitRules1201.reaches(at(shimmed.get(ModProbes.LongArm.class, Cow.class), 0), far, true), "not hosted in place");
    }

    @Test
    void aNavigationSaysItselfWhetherItsMobSwims() throws Exception {
        var swimmer = Allocated.of(mod.get(ModProbes.Swimmer.class, GroundPathNavigation.class));
        assertTrue(OldAnswers1201.inLiquid(swimmer, () -> false));
        var plain = Allocated.of(GroundPathNavigation.class);
        assertTrue(OldAnswers1201.inLiquid(plain, () -> true));
        assertFalse(OldAnswers1201.inLiquid(plain, () -> false));
    }

    @Test
    void aContainersOwnUnsidedHandlerIsUsed() throws Exception {
        BaseContainerBlockEntity box = Allocated.of(mod.get(ModProbes.Box.class, BaseContainerBlockEntity.class));
        IItemHandler own = legacyconnector.v1_20_1.Caps1201.unSidedHandler(box);
        assertSame(field(box, "own"), own);
        assertNotSame(InvWrapper.class, own.getClass());
        assertEquals(InvWrapper.class, legacyconnector.v1_20_1.Caps1201.unSidedHandler(Allocated.of(ChestBlockEntity.class)).getClass());

        // and it is what Forge's item capability answers with
        var types = (MappedRegistry<BlockEntityType<?>>) BuiltInRegistries.BLOCK_ENTITY_TYPE;
        types.unfreeze();
        BlockEntityType<?> type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(ResourceLocation.fromNamespaceAndPath("oldbox", "box")).orElse(null);
        if (type == null) {
            type = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("oldbox", "box"),
                    BlockEntityType.Builder.of((BlockPos p, net.minecraft.world.level.block.state.BlockState s) -> null, Blocks.CHEST).build(null));
        }
        BaseContainerBlockEntity placed = Allocated.of(mod.get(ModProbes.Box.class, BaseContainerBlockEntity.class));
        Allocated.set(placed, BlockEntity.class, "type", type);
        var handler = Caps1201.class.getDeclaredMethod("defaultContainerHandler", Object.class, Capability.class, net.minecraft.core.Direction.class);
        handler.setAccessible(true);
        LazyOptional<?> answered = (LazyOptional<?>) handler.invoke(null, placed, ForgeCapabilities.ITEM_HANDLER, null);
        assertSame(field(placed, "own"), answered.orElse(null));
    }
}
