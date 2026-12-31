package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;

/** Up to 1.6.4 an item's number was the item: a mod that put its own bucket on the water bucket's number ran its code for every water bucket. */
class ReplacedItemUseTest {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private OpenItemRegistry items;
    private Player player;
    private Level level;
    private Mods mods;

    /** The mod's item: notes what it was used with and does as told. */
    private static final class Mods extends Item {
        ItemStack held;
        java.util.function.Function<ItemStack, ItemStack> does = s -> s;
        int duration;
        boolean inHand = true;

        Mods() {
            super(new Item.Properties());
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            held = player.getItemInHand(hand);
            if (duration > 0) player.startUsingItem(hand);
            return InteractionResultHolder.success(does.apply(held));
        }

        @Override
        public InteractionResult useOn(UseOnContext at) {
            held = at.getItemInHand();
            if (inHand) assertSame(held, at.getPlayer().getItemInHand(at.getHand()));
            does.apply(held);
            return InteractionResult.SUCCESS;
        }

        @Override
        public int getUseDuration(ItemStack stack, LivingEntity user) {
            return duration;
        }
    }

    @BeforeEach
    void open() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        items = OpenItemRegistry.open();
        mods = new Mods();
        level = BlocksLevel.of(Map.of());
        level.capturedBlockSnapshots = new java.util.ArrayList<>(); // the test level has no constructor run
        player = AServerPlayer.source(level);
    }

    @AfterEach
    void close() throws Exception {
        items.restore();
    }

    private ItemStack hold(ItemStack stack) {
        player.setItemInHand(HAND, stack);
        return stack;
    }

    @Test
    void theModsItemIsUsedAndTheGamesComesBack() {
        ItemStack bucket = hold(new ItemStack(Items.WATER_BUCKET));
        var result = ReplacedItemUse.use(mods, bucket, level, player, HAND);
        assertTrue(mods.held.is(mods));
        assertSame(bucket, result.getObject());
        assertSame(bucket, player.getItemInHand(HAND));
        assertTrue(bucket.is(Items.WATER_BUCKET));
    }

    @Test
    void whatTheModGivesBackIsTaken() {
        ItemStack bucket = hold(new ItemStack(Items.WATER_BUCKET));
        mods.does = s -> new ItemStack(Items.BUCKET);
        assertTrue(ReplacedItemUse.use(mods, bucket, level, player, HAND).getObject().is(Items.BUCKET));
    }

    @Test
    void whatIsUsedUpIsGoneFromTheGamesStack() {
        ItemStack carts = hold(new ItemStack(Items.MINECART, 3));
        mods.does = s -> {
            s.shrink(1);
            return s;
        };
        var hit = new BlockHitResult(Vec3.ZERO, Direction.UP, BlockPos.ZERO, false);
        var result = ReplacedItemUse.useOn(mods, carts, new UseOnContext(level, player, HAND, carts, hit));
        assertEquals(InteractionResult.SUCCESS, result);
        assertTrue(mods.held.is(mods));
        assertSame(carts, player.getItemInHand(HAND));
        assertEquals("2 minecraft:minecart", carts.toString());
        carts.setCount(1);
        ReplacedItemUse.use(mods, carts, level, player, HAND);
        assertTrue(carts.isEmpty());
    }

    @Test
    void aChangedStackAndAnotherInTheHandAreKept() {
        ItemStack bow = hold(new ItemStack(Items.BOW));
        mods.does = s -> {
            s.set(DataComponents.DAMAGE, 7);
            return s;
        };
        ItemStack left = ReplacedItemUse.use(mods, bow, level, player, HAND).getObject();
        assertTrue(left.is(Items.BOW));
        assertEquals(7, left.get(DataComponents.DAMAGE));
        assertEquals(7, player.getItemInHand(HAND).get(DataComponents.DAMAGE));

        ItemStack other = new ItemStack(Items.STICK);
        mods.does = s -> {
            player.setItemInHand(HAND, other);
            return s;
        };
        ReplacedItemUse.use(mods, hold(new ItemStack(Items.BOW)), level, player, HAND);
        assertSame(other, player.getItemInHand(HAND));
    }

    /** Another mod uses a stack from its own slot, or through a stand-in player: the hand keeps what it holds. */
    @Test
    void aStackThatIsNotInTheHandLeavesTheHandAlone() {
        ItemStack diamonds = hold(new ItemStack(Items.DIAMOND, 5)), carts = new ItemStack(Items.MINECART, 3);
        mods.inHand = false;
        mods.does = s -> {
            s.shrink(1);
            s.set(DataComponents.DAMAGE, 7);
            return s;
        };
        var hit = new BlockHitResult(Vec3.ZERO, Direction.UP, BlockPos.ZERO, false);
        ReplacedItemUse.useOn(mods, carts, new UseOnContext(level, player, HAND, carts, hit));
        assertTrue(mods.held.is(mods));
        assertSame(diamonds, player.getItemInHand(HAND));
        assertEquals(5, diamonds.getCount());
        assertEquals(2, carts.getCount());
        assertEquals(7, carts.get(DataComponents.DAMAGE));
        assertTrue(carts.is(Items.MINECART));
        mods.does = s -> s;
        ReplacedItemUse.use(mods, carts, level, player, HAND);
        assertSame(diamonds, player.getItemInHand(HAND));
        assertEquals(5, diamonds.getCount());
    }

    /** The last one is used up and the mod hands out a new one of its own. */
    @Test
    void aNewStackForTheLastOneIsTheGamesItem() {
        ItemStack bucket = hold(new ItemStack(Items.WATER_BUCKET));
        mods.does = s -> {
            s.shrink(1);
            return new ItemStack(mods);
        };
        ItemStack left = ReplacedItemUse.use(mods, bucket, level, player, HAND).getObject();
        assertEquals("1 minecraft:water_bucket", left.toString());
    }

    @Test
    void aDrawnBowStaysTheMods() {
        ItemStack bow = hold(new ItemStack(Items.BOW));
        mods.duration = 72000;
        ItemStack left = ReplacedItemUse.use(mods, bow, level, player, HAND).getObject();
        assertTrue(left.is(mods));
        assertSame(left, player.getItemInHand(HAND));
        assertSame(left, player.getUseItem());
    }

    @Test
    void aFailingModLeavesTheGamesItem() {
        ItemStack bucket = hold(new ItemStack(Items.WATER_BUCKET));
        mods.does = s -> {
            throw new IllegalStateException("the mod");
        };
        assertThrows(IllegalStateException.class, () -> ReplacedItemUse.use(mods, bucket, level, player, HAND));
        assertSame(bucket, player.getItemInHand(HAND));
    }

    /** The whole way: the mod's item took the number of the water bucket, and the bucket in the hand is used. */
    @Test
    void theItemOnTheGamesNumberIsFound() throws Exception {
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("lctest", "replaced_bucket");
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM, id, mods);
        var games = org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.legacyOfVanilla(Items.WATER_BUCKET);
        var field = VanillaReplacements.class.getDeclaredField("REPLACED");
        field.setAccessible(true);
        var replaced = (Map<?, ?>) field.get(null);
        try {
            VanillaReplacements.note(games, org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.wrapModern("lctest:replaced_bucket", mods));
            ItemStack bucket = hold(new ItemStack(Items.WATER_BUCKET));
            assertSame(bucket, ReplacedItemUse.use(bucket, level, player, HAND).getObject());
            assertTrue(mods.held.is(mods));
            assertNull(ReplacedItemUse.use(new ItemStack(Items.LAVA_BUCKET), level, player, HAND));
        } finally {
            replaced.remove(games);
            var known = VanillaReplacements.class.getDeclaredField("modern");
            known.setAccessible(true);
            known.set(null, null);
        }
    }

    @Test
    void anItemNobodyReplacedIsTheGames() {
        assertNull(ReplacedItemUse.use(hold(new ItemStack(Items.WATER_BUCKET)), level, player, HAND));
    }
}
