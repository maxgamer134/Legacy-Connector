package org.kylebeep.legacyconnector.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.entity.ArrowAmmo1710;

/** An old bow's code applies four enchantments itself; the arrow's weapon keeps the others, so none is lost and none acts twice. */
class BowEnchantmentsTest {
    private static net.minecraft.core.HolderLookup.RegistryLookup<Enchantment> known;
    private static java.lang.reflect.Method bind;
    private static java.lang.reflect.Field current;
    private static List<TagKey<Item>> before;
    private Player player;
    private Arrow arrow;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        known = VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
        bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        before = Items.TIPPED_ARROW.builtInRegistryHolder().tags().toList();
        bind.invoke(Items.TIPPED_ARROW.builtInRegistryHolder(), List.of(ItemTags.ARROWS));
        current = ServerLifecycleHooks.class.getDeclaredField("currentServer");
        current.setAccessible(true);
    }

    @AfterAll
    static void unbind() throws ReflectiveOperationException {
        bind.invoke(Items.TIPPED_ARROW.builtInRegistryHolder(), before);
    }

    @AfterEach
    void noServer() throws ReflectiveOperationException {
        current.set(null, null);
    }

    @BeforeEach
    void place() throws ReflectiveOperationException {
        // the enchantments ask the running server for its registries, and its loot registries for the context of an effect
        var level = BlocksLevel.of(Map.of()).withWorldData().withDrops(Blocks.STONE, Items.STONE);
        Allocated.set(level.getServer(), MinecraftServer.class, "registries", new LayeredRegistryAccess<>(List.of(RegistryLayer.values())));
        current.set(null, level.getServer());
        player = AServerPlayer.source(level);
        arrow = new Arrow(EntityType.ARROW, level);
        arrow.setOwner(player);
    }

    private static ItemStack bow(Map<ResourceKey<Enchantment>, Integer> levels) {
        var on = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        levels.forEach((key, level) -> on.set(known.getOrThrow(key), level));
        var bow = new ItemStack(Items.BOW);
        bow.set(DataComponents.ENCHANTMENTS, on.toImmutable());
        return bow;
    }

    @Test
    void theWeaponKeepsWhatTheOldBowDoesNotKnow() {
        assertFalse(BowEnchantments.keepOthers(bow(Map.of(Enchantments.POWER, 5, Enchantments.FLAME, 1))));
        var bow = bow(Map.of(Enchantments.POWER, 5, Enchantments.FLAME, 1, Enchantments.PIERCING, 2));
        assertTrue(BowEnchantments.keepOthers(bow));
        assertEquals(1, bow.get(DataComponents.ENCHANTMENTS).size());
        assertEquals(2, bow.get(DataComponents.ENCHANTMENTS).getLevel(known.getOrThrow(Enchantments.PIERCING)));
    }

    @Test
    void theArrowOfAnOldBowInUseGetsTheOthers() {
        var bow = bow(Map.of(Enchantments.POWER, 5, Enchantments.PIERCING, 2));
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        BowEnchantments.fromBowInUse(arrow, s -> true);
        assertNull(arrow.getWeaponItem(), "only while the bow is let go");
        player.startUsingItem(InteractionHand.MAIN_HAND);
        BowEnchantments.fromBowInUse(arrow, s -> false);
        assertNull(arrow.getWeaponItem(), "the game's own bow does it itself");
        BowEnchantments.fromBowInUse(arrow, s -> true);
        assertNotNull(arrow.getWeaponItem());
        assertEquals(2, arrow.getPierceLevel());
        assertEquals(0, arrow.getWeaponItem().get(DataComponents.ENCHANTMENTS).getLevel(known.getOrThrow(Enchantments.POWER)));
        assertEquals(2, bow.get(DataComponents.ENCHANTMENTS).size(), "the bow keeps all of them");
    }

    /** The 1.7.10 bow put Power on the arrow's damage and Punch beside it; a tipped arrow made from it must not count them again through its weapon. */
    @Test
    void aTippedArrowFromAnOldBowCountsPowerOnce() {
        player.setItemInHand(InteractionHand.MAIN_HAND, bow(Map.of(Enchantments.POWER, 5, Enchantments.PUNCH, 2)));
        player.getInventory().setItem(9, PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.POISON));
        arrow.setBaseDamage(5.0D);
        assertTrue(ArrowAmmo1710.consume(player.getInventory()));
        var tipped = ArrowAmmo1710.special(arrow, player);
        assertNotNull(tipped);
        assertEquals(5.0D, tipped.getBaseDamage());
        assertNull(tipped.getWeaponItem());
    }
}
