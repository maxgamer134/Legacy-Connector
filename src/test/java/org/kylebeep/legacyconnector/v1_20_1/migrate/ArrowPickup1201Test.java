package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

/** An arrow asked for its item before its own constructor set it (#659) has an empty one; only a translated mod's arrow is excused. */
class ArrowPickup1201Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final ItemStack thrown = null;

    @Test
    void anItemNotSetYetIsEmpty() {
        assertSame(ItemStack.EMPTY, ArrowPickup1201.orEmpty(() -> thrown.copy()));
        assertSame(ItemStack.EMPTY, ArrowPickup1201.orEmpty(() -> null));
    }

    /** 1.20.1's bow set the pickup of whatever arrow the item made; 1.21.1 only marks the ammunition, which an old arrow's constructor never sees. */
    @Test
    void anArrowOfAShotThatCostNothingIsForCreativePlayers() throws Exception {
        var arrow = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.entity.projectile.Arrow.class);
        arrow.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.ALLOWED;
        ArrowPickup1201.notUsedUp(arrow);
        assertSame(net.minecraft.world.entity.projectile.AbstractArrow.Pickup.CREATIVE_ONLY, arrow.pickup);
    }

    /** 1.21.1's own arrows and those of other mods keep what they decided. */
    @Test
    void aModernArrowKeepsItsPickup() throws Exception {
        var arrow = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.entity.projectile.Arrow.class);
        arrow.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.ALLOWED;
        ItemStack ammo = new ItemStack(net.minecraft.world.item.Items.ARROW);
        ammo.set(net.minecraft.core.component.DataComponents.INTANGIBLE_PROJECTILE, net.minecraft.util.Unit.INSTANCE);
        ItemStack[] handed = {null};
        assertSame(arrow, ArrowPickup1201.shot(new ItemStack(net.minecraft.world.item.Items.BOW), ammo, stack -> {
            handed[0] = stack;
            return arrow;
        }));
        assertSame(ammo, handed[0]);
        assertSame(net.minecraft.world.entity.projectile.AbstractArrow.Pickup.ALLOWED, arrow.pickup);
    }

    @Test
    void aModernArrowFailsAsBefore() {
        assertThrows(NullPointerException.class, () -> ArrowPickup1201.early(ArrowPickup1201Test.class, () -> thrown.copy()));
    }
}
