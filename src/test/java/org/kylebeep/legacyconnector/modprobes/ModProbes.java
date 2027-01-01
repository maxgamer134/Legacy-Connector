package org.kylebeep.legacyconnector.modprobes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Classes as a mod writes them, with methods 1.21.1 no longer asks. {@code ModJars} loads them again from a jar of their own, so this package holds nothing
 * else and they name no other test class. Counters are read by reflection.
 */
public final class ModProbes {
    private ModProbes() {}

    /** A listener that keeps neighbours from being told. */
    public static class Quiet implements java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent> {
        @Override
        public void accept(net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent event) {
            legacyconnector.v1_20_1.ForgeApi1201.eventSetCanceled(event, true);
        }
    }

    public static class OldSlot extends Slot {
        public int told;

        public OldSlot() {
            super(null, 0, 0, 0);
        }

        @Override
        public void setByPlayer(ItemStack now) {
            told++;
        }
    }

    public static class BothSlot extends OldSlot {
        @Override
        public void setByPlayer(ItemStack now, ItemStack before) {}
    }

    public static class RatioItem extends Item {
        public RatioItem() {
            super(new Properties().durability(10));
        }

        @Override
        public float getXpRepairRatio(ItemStack stack) {
            return 2.0F;
        }
    }

    public static class Meal extends Item {
        public int used;
        public boolean consume;

        public Meal() {
            super(new Properties());
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            used++;
            return consume ? InteractionResultHolder.consume(null) : InteractionResultHolder.fail(null);
        }
    }

    public static class Fireproof extends Block {
        public Fireproof() {
            super(Properties.of().ignitedByLava());
        }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return false;
        }
    }

    public static class LongArm extends Cow {
        public LongArm() {
            super(null, null);
        }

        public double getMeleeAttackRangeSqr(LivingEntity target) {
            return 100.0;
        }
    }

    public static class Near extends Cow {
        public Near() {
            super(null, null);
        }

        public double getPerceivedTargetDistanceSquareForMeleeAttack(LivingEntity target) {
            return 0.0;
        }
    }

    /** Both numbers its own: the perceived distance is held against the reach. */
    public static class FarSighted extends LongArm {
        public double getPerceivedTargetDistanceSquareForMeleeAttack(LivingEntity target) {
            return 101.0;
        }
    }

    public static class Swimmer extends GroundPathNavigation {
        public Swimmer(Mob mob, Level level) {
            super(mob, level);
        }

        public boolean isInLiquid() {
            return true;
        }
    }

    public static class Box extends ChestBlockEntity {
        public IItemHandler own;

        public Box() {
            super(BlockPos.ZERO, null);
        }

        public IItemHandler createUnSidedHandler() {
            if (own == null) own = new ItemStackHandler(1);
            return own;
        }
    }

    /** A plant that writes down what it is asked; {@code lit}: a shovel's block of level 0, else a pickaxe's of level 3. */
    public static class Asked extends Block implements net.minecraft.world.level.block.BonemealableBlock {
        public static final net.minecraft.world.level.block.state.properties.BooleanProperty LIT = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
        public final java.util.List<String> asked = new java.util.ArrayList<>();

        public Asked() {
            super(org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192.of(org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192.DIRT).requiresCorrectToolForDrops());
            registerDefaultState(defaultBlockState().setValue(LIT, false));
        }

        @Override
        protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIT);
        }

        public org.kylebeep.legacyconnector.v1_16_5.migrate.ToolType1165 getHarvestTool(BlockState state) {
            return state.getValue(LIT) ? org.kylebeep.legacyconnector.v1_16_5.migrate.ToolType1165.SHOVEL : org.kylebeep.legacyconnector.v1_16_5.migrate.ToolType1165.PICKAXE;
        }

        public int getHarvestLevel(BlockState state) {
            return state.getValue(LIT) ? 0 : 3;
        }

        @Override
        public boolean isValidBonemealTarget(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) {
            asked.add("valid");
            return true;
        }

        @Override
        public boolean isBonemealSuccess(Level level, net.minecraft.util.RandomSource random, BlockPos pos, BlockState state) {
            asked.add("success");
            return true;
        }

        @Override
        public void performBonemeal(net.minecraft.server.level.ServerLevel level, net.minecraft.util.RandomSource random, BlockPos pos, BlockState state) {
            asked.add("grow");
        }

        @Override
        public boolean canDropFromExplosion(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
            asked.add("drops?");
            return true;
        }

        @Override
        protected void spawnAfterBreak(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, ItemStack tool, boolean experience) {
            asked.add("broken");
        }

        @Override
        protected java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
            asked.add("drops");
            return java.util.List.of();
        }

        @Override
        public void onBlockExploded(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
            asked.add("exploded");
        }
    }

    /** Asks as a mod's own code whose numbers it is to be given. */
    public static class NumberAsker implements java.util.function.Supplier<String> {
        @Override
        public String get() {
            return legacyconnector.v1_6_4.net.minecraft.util.Ids.modVersionOnStack() + " " + legacyconnector.v1_6_4.net.minecraft.util.Ids.sourceVersionOnStack() + " "
                    + legacyconnector.v1_6_4.net.minecraft.util.Ids.releaseOnStack();
        }
    }

    /** A sprite that is a file of its own or, without one, a part of a sheet, as Forge for 1.6.4 let a mod write it. */
    public static class SheetSprite extends legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite {
        public boolean cut;

        public SheetSprite() {
            super("example:wire!cross");
        }

        @Override
        @SuppressWarnings("unchecked")
        public boolean load(legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager manager, legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location)
                throws java.io.IOException {
            try {
                super.load(manager, location);
            } catch (java.io.FileNotFoundException e) {
                cut = true;
                setIconWidth(16);
                setIconHeight(16);
                framesTextureData.add(new int[256]);
            }
            return true;
        }
    }
}
