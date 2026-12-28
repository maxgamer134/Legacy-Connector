package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityTippedArrow;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBow;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** A 1.12.2 mod's bow shoots through its own methods; who may pick an arrow up and what is on its tip reach the game's arrow. */
class OwnBow1122Test {
    public static final class Bow extends ItemBow {
        ItemStack quiver = ItemStack.EMPTY;
        int asked;

        @Override
        public ItemStack findAmmo(EntityPlayer player) {
            return quiver;
        }

        @Override
        public EntityArrow customizeArrow(EntityArrow arrow) {
            asked++;
            arrow.setDamage(7.0D);
            return arrow;
        }
    }

    private static OpenItemRegistry items;
    private static Bow bow;
    private BlocksLevel level;
    private World world;
    private EntityPlayer player;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        items = OpenItemRegistry.open();
        bow = new Bow();
        var modern = Registry.register(BuiltInRegistries.ITEM, Identifier.fromNamespaceAndPath("testmod", "own_bow"),
                new Legacy1122Item(bow, 0, new net.minecraft.world.item.Item.Properties()));
        variants().put(bow, Map.of(0, modern));
    }

    @SuppressWarnings("unchecked")
    private static Map<Item, Map<Integer, net.minecraft.world.item.Item>> variants() throws Exception {
        var field = ItemBridge1122.class.getDeclaredField("VARIANTS");
        field.setAccessible(true);
        return (Map<Item, Map<Integer, net.minecraft.world.item.Item>>) field.get(null);
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
        if (bow != null) variants().remove(bow);
    }

    @BeforeEach
    void place() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withWorldData();
        world = WorldBridge1122.wrap(level);
        player = (EntityPlayer) EntityBridge1122.wrap(AServerPlayer.source(level));
        bow.asked = 0;
    }

    /** Drawn for this many ticks and let go; the arrow, null: none flew. */
    private AbstractArrow shoot(int drawn) {
        ItemStack held = new ItemStack(bow);
        bow.onPlayerStoppedUsing(held, world, player, bow.getMaxItemUseDuration(held) - drawn);
        assertTrue(level.added.size() < 2);
        return level.added.isEmpty() ? null : (AbstractArrow) level.added.getFirst();
    }

    @Test
    void itsOwnQuiverAndArrow() {
        bow.quiver = new ItemStack(Items.ARROW, 3);
        var arrow = shoot(20);
        assertEquals(1, bow.asked);
        assertEquals(7.0D, arrow.getBaseDamage());
        assertTrue(arrow.isCritArrow());
        assertEquals(AbstractArrow.Pickup.ALLOWED, arrow.pickup);
        assertEquals(2, bow.quiver.getCount());
    }

    @Test
    void withoutAmmunitionNothingFlies() {
        bow.quiver = ItemStack.EMPTY;
        assertSame(null, shoot(20));
        assertEquals(0, bow.asked);
        bow.quiver = new ItemStack(Items.ARROW, 3);
        assertSame(null, shoot(1), "hardly drawn");
        assertEquals(3, bow.quiver.getCount());
    }

    @Test
    void thePickupRuleIsTheGamesArrows() {
        var arrow = new EntityTippedArrow(world, player);
        var modern = (AbstractArrow) arrow.mcc$entity;
        assertEquals(AbstractArrow.Pickup.ALLOWED, modern.pickup);
        EntityArrow.mcc$set$pickupStatus(arrow, EntityArrow.PickupStatus.CREATIVE_ONLY);
        assertEquals(AbstractArrow.Pickup.CREATIVE_ONLY, modern.pickup);
        modern.pickup = AbstractArrow.Pickup.DISALLOWED;
        assertSame(EntityArrow.PickupStatus.DISALLOWED, EntityArrow.mcc$get$pickupStatus(arrow));
    }

    @Test
    void aTippedArrowKeepsItsItem() {
        var tipped = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TIPPED_ARROW);
        tipped.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.POISON));
        var arrow = new EntityTippedArrow(world, player);
        arrow.setPotionEffect(Stacks1122.fromModern(tipped));
        var modern = (AbstractArrow) arrow.mcc$entity;
        assertTrue(net.minecraft.world.item.ItemStack.isSameItemSameComponents(tipped, modern.getPickupItemStackOrigin()));
        assertEquals(AbstractArrow.Pickup.ALLOWED, modern.pickup);
        assertSame(player.mcc$entity, modern.getOwner());
    }
}
