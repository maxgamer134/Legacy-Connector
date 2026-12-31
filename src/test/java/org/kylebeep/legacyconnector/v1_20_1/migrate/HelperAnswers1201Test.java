package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.v1_16_5.migrate.BlockEntity1165;

/** What the helpers behind a 1.20.1 mod's calls answer, against 1.20.1's own methods. */
class HelperAnswers1201Test {
    private static final String BLOCK_STATE = "Lnet/minecraft/world/level/block/state/BlockState;";
    private static final String USE = "use(" + BLOCK_STATE + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;"
            + "Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;";

    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.living();
    }

    // ------------------------------------------------------------------ blocks

    /** Stands for a chest of the game. */
    public static class Parent extends Block {
        int opened;

        public Parent() {
            super(null);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            opened++;
            return InteractionResult.CONSUME;
        }

    }

    /** A mod's block as the loader leaves it: the bridge calls {@code use}, and {@code super.use} is a marked helper call. */
    public static class Child extends Parent {
        boolean asksParent;

        public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
            if (!asksParent) return InteractionResult.PASS;
            SuperCalls.enter(this, USE, Child.class.getName().replace('.', '/'));
            try {
                return BridgeHelpers.superUse(this, state, level, pos, player, hand, hit);
            } finally {
                SuperCalls.exit();
            }
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
            return BridgeHelpers.toItemResult(use(state, level, pos, player, hand, hit));
        }

    }

    private static Child block(boolean asksParent) throws Exception {
        Child b = Allocated.of(Child.class);
        b.asksParent = asksParent;
        return b;
    }

    private static InteractionResult click(Block block) {
        return BridgeHelpers.blockUse(block, null, null, BlockPos.ZERO, null, InteractionHand.MAIN_HAND, null);
    }

    @Test
    void aClickPassedToAnotherBlockReachesIt() throws Exception {
        Parent chest = Allocated.of(Parent.class);
        assertEquals(InteractionResult.CONSUME, click(chest));
        assertEquals(1, chest.opened);
    }

    @Test
    void theParentClassIsAskedWhenTheModAsksIt() throws Exception {
        Child asks = block(true);
        assertEquals(InteractionResult.CONSUME, asks.use(null, null, BlockPos.ZERO, null, InteractionHand.MAIN_HAND, null));
        assertEquals(1, asks.opened);
        Child silent = block(false);
        assertEquals(InteractionResult.PASS, click(silent));
        assertEquals(0, silent.opened);
    }

    @Test
    void aPassEndsTheBlocksTurn() {
        assertEquals(ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION, BridgeHelpers.toItemResult(InteractionResult.PASS));
    }

    // ------------------------------------------------------------------ block entities

    public static class Sign extends BlockEntity {
        Sign() {
            super(BlockEntityType.CHEST, new BlockPos(1, 2, 3), Blocks.CHEST.defaultBlockState());
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            CompoundTag tag = super.getUpdateTag(registries);
            tag.putInt("lines", 4);
            return tag;
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("secret", 1);
        }
    }

    public static class ModSign extends Sign {
        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            throw new AssertionError("the mod's own method again");
        }
    }

    @Test
    void theUpdateTagOfTheParentClassHoldsNoSavedData() {
        ModSign sign = new ModSign();
        SuperCalls.enter(sign, "getUpdateTag()Lnet/minecraft/nbt/CompoundTag;", ModSign.class.getName().replace('.', '/'));
        CompoundTag tag = MiddleCompat.getUpdateTagSuper(sign);
        SuperCalls.exit();
        assertEquals(java.util.Set.of("lines"), tag.getAllKeys());
        CompoundTag old = BlockEntity1165.updateTagSuper(sign);
        assertEquals(java.util.Set.of("id", "x", "y", "z"), old.getAllKeys());
        assertEquals("minecraft:chest", old.getString("id"));
        assertEquals(3, old.getInt("z"));
    }

    // ------------------------------------------------------------------ modifiers

    @Test
    void modifiersOfOneNameAreTwo() {
        AttributeModifier a = HolderCompat.newModifier("Armor modifier", 1, AttributeModifier.Operation.ADD_VALUE);
        AttributeModifier b = HolderCompat.newModifier("Armor modifier", 1, AttributeModifier.Operation.ADD_VALUE);
        assertNotEquals(a.id(), b.id());
        assertEquals("Armor modifier", HolderCompat.modifierName(a));
        class Own extends LegacyAttributeModifier1201 {
            Own() {
                super("Own", 1, AttributeModifier.Operation.ADD_VALUE);
            }
        }
        assertNotEquals(new Own().getId(), new Own().getId());
        assertEquals("Own", HolderCompat.modifierName(LegacyAttributeModifier1201.record(new Own())));
    }

    @Test
    void aModifierKeepsItsName() {
        UUID id = new UUID(11, 12);
        AttributeModifier made = HolderCompat.newModifier(id, "Sprint boost", 1, AttributeModifier.Operation.ADD_VALUE);
        assertEquals("Sprint boost", HolderCompat.modifierName(made));
        assertEquals("Sprint boost", HolderCompat.modifierName(new AttributeModifier(made.id(), 1, AttributeModifier.Operation.ADD_VALUE)));
        assertEquals("Lazy", HolderCompat.modifierName(HolderCompat.newModifier2(new UUID(13, 14), () -> "Lazy", 1, AttributeModifier.Operation.ADD_VALUE)));
    }

    // ------------------------------------------------------------------ damage

    @Test
    void enchantmentsSpareAStackAndANegativeAmountMendsIt() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        assertFalse(EntityCompat.stackHurt(sword, 5, null, worn -> 0));
        assertEquals(0, sword.getDamageValue());
        assertFalse(EntityCompat.stackHurt(sword, 5, null, worn -> 2));
        assertEquals(2, sword.getDamageValue());
        assertFalse(EntityCompat.stackHurt(sword, -1, null, worn -> 99));
        assertEquals(1, sword.getDamageValue());
        assertTrue(EntityCompat.stackHurt(sword, sword.getMaxDamage(), null, worn -> worn));
    }

    @Test
    void aSparedStackStaysWorn() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(sword.getMaxDamage());
        MiscCompat.leftWhole(sword, false);
        assertEquals(sword.getMaxDamage(), sword.getDamageValue());
        MiscCompat.leftWhole(sword, true);
        assertEquals(0, sword.getDamageValue());
    }

    /** A tool that tells of its break and stays, worn as it is. */
    public static class Mendable extends Item {
        public Mendable() {
            super(new Item.Properties().durability(10));
        }

        @Override
        public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, T entity, java.util.function.Consumer<Item> onBroken) {
            stack.setDamageValue(9);
            onBroken.accept(this);
            return 0;
        }
    }

    @Test
    void aToolThatBreaksAndStaysIsNotMended() throws Exception {
        LivingEntity cow = EntityType.COW.create(org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withWorldData());
        Allocated.set(cow, Entity.class, "level", Allocated.of(net.minecraft.server.level.ServerLevel.class));
        var server = Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, "registries",
                new net.minecraft.core.LayeredRegistryAccess<>(List.of(net.minecraft.server.RegistryLayer.values())));
        var current = net.neoforged.neoforge.server.ServerLifecycleHooks.class.getDeclaredField("currentServer");
        current.setAccessible(true);
        current.set(null, server);
        var open = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        try {
            ItemStack tool = new ItemStack(new Mendable());
            int[] told = {0};
            MiscCompat.hurtAndBreak(tool, 1, cow, owner -> told[0]++);
            assertEquals(1, told[0]);
            assertEquals(1, tool.getCount());
            assertEquals(9, tool.getDamageValue());
        } finally {
            current.set(null, null);
            open.restore();
        }
    }

    @Test
    void theOwnerStillHoldsTheStackThatBreaks() throws Exception {
        LivingEntity cow = EntityType.COW.create(org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withWorldData());
        Allocated.set(cow, Entity.class, "level", Allocated.of(net.minecraft.server.level.ServerLevel.class));
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(sword.getMaxDamage() - 1);
        List<Object> seen = new ArrayList<>();
        // the enchantments are looked up at the running server: one whose registries are empty
        var server = Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, "registries",
                new net.minecraft.core.LayeredRegistryAccess<>(List.of(net.minecraft.server.RegistryLayer.values())));
        var current = net.neoforged.neoforge.server.ServerLifecycleHooks.class.getDeclaredField("currentServer");
        current.setAccessible(true);
        current.set(null, server);
        try {
            MiscCompat.hurtAndBreak(sword, 1, cow, owner -> {
                seen.add(owner);
                seen.add(sword.getItem());
            });
        } finally {
            current.set(null, null);
        }
        assertEquals(List.of(cow, Items.IRON_SWORD), seen);
        assertTrue(sword.isEmpty());
    }
}
