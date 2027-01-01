package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1 made an empty stack of a null item, and Forge an empty fluid stack of a null fluid (logged); 1.21.1 and NeoForge throw. A mod whose registry
 * field is not filled yet, or whose optional compat item is absent, kept going.
 */
class NullStacks1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aNullItemMakesAnEmptyStack() {
        assertSame(ItemStack.EMPTY, MiddleCompat.newStack(null));
        assertSame(ItemStack.EMPTY, MiddleCompat.newStack(null, 4));
        assertSame(ItemStack.EMPTY, MiddleCompat.newStack(null, 4, null));
        ItemStack apples = MiddleCompat.newStack(Items.APPLE, 3);
        assertEquals(Items.APPLE, apples.getItem());
        assertEquals(3, apples.getCount());
        assertEquals(1, MiddleCompat.newStack(Items.APPLE).getCount());
    }

    /** An empty stack was 64 high and stackable up to 1.20.4; 1.21.1 answers 1, and a machine slot that asks the stack it holds took one item. */
    @Test
    void anEmptyStackIsAsHighAsAir() {
        assertEquals(1, ItemStack.EMPTY.getMaxStackSize(), "what 1.21.1 answers itself");
        assertEquals(64, MiddleCompat.stackMaxStackSize(ItemStack.EMPTY));
        assertEquals(64, MiddleCompat.stackMaxStackSize(new ItemStack(Items.SNOWBALL, 0)), "a stack used up counts as air");
        assertEquals(16, MiddleCompat.stackMaxStackSize(new ItemStack(Items.SNOWBALL)));
        assertEquals(1, MiddleCompat.stackMaxStackSize(new ItemStack(Items.IRON_SWORD)));
        assertTrue(MiddleCompat.stackStackable(ItemStack.EMPTY));
        assertEquals(false, MiddleCompat.stackStackable(new ItemStack(Items.IRON_SWORD)));
    }

    /** {@code getItemRaw()} of a thrown item: 1.20.1 did not store a plain stack of the default item. */
    @Test
    void aThrownItemsPlainDefaultIsNoStoredStack() {
        ItemStack plain = new ItemStack(Items.SNOWBALL);
        assertTrue(ThrownItems1201.raw(plain, () -> Items.SNOWBALL).isEmpty());
        assertSame(plain, ThrownItems1201.raw(plain, () -> Items.EGG));
        assertSame(plain, ThrownItems1201.raw(plain, () -> null));
        ItemStack named = plain.copy();
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("x"));
        assertSame(named, ThrownItems1201.raw(named, () -> Items.SNOWBALL));
        assertTrue(ThrownItems1201.isDefault(plain, Items.SNOWBALL), "setItem leaves it out");
        assertFalse(ThrownItems1201.isDefault(plain, Items.EGG));
        assertFalse(ThrownItems1201.isDefault(plain, null));
        assertFalse(ThrownItems1201.isDefault(named, Items.SNOWBALL), "it has data of its own");
        assertTrue(ThrownItems1201.raw(ItemStack.EMPTY, () -> { throw new AssertionError("asked for nothing"); }).isEmpty());
    }

    /** {@code copy_name} asked {@code hasCustomName()} and took {@code getDisplayName()}, whatever {@code getCustomName()} says. */
    @Test
    void theNameTheLootTableCopies() {
        var own = net.minecraft.network.chat.Component.literal("own");
        var shown = net.minecraft.network.chat.Component.literal("shown");
        for (boolean has : new boolean[] {true, false}) {
            net.minecraft.world.Nameable named = new net.minecraft.world.Nameable() {
                @Override
                public net.minecraft.network.chat.Component getName() {
                    return shown;
                }

                @Override
                public net.minecraft.network.chat.Component getCustomName() {
                    return own;
                }

                @Override
                public boolean hasCustomName() {
                    return has;
                }
            };
            assertSame(has ? shown : null, CopiedNames1201.name(named));
        }
    }

    /** A chest boat without a loot table answers null, not a key without an id (which could not be saved). */
    @Test
    void noLootTableIsNoKey() {
        assertEquals(null, Round11Compat.lootTableKey(null));
    }

    @Test
    void aNullFluidMakesAnEmptyFluidStack() {
        assertTrue(ApiCompat.newFluidStack(null, 1000).isEmpty());
        assertTrue(ApiCompat.fluidWithTag(null, 1000, null).isEmpty());
        FluidStack water = ApiCompat.newFluidStack(Fluids.WATER, 250);
        assertEquals(Fluids.WATER, water.getFluid());
        assertEquals(250, water.getAmount());
    }

    @Test
    void translatableArgumentsThatCannotBeSentBecomeTheirString() {
        var pos = new net.minecraft.core.BlockPos(1, 2, 3);
        var c = MiscCompat.translatable("k", pos, 5, null, net.minecraft.network.chat.Component.literal("x"));
        Object[] args = ((net.minecraft.network.chat.contents.TranslatableContents) c.getContents()).getArgs();
        assertEquals(pos.toString(), args[0]);
        assertEquals(5, args[1]);
        assertEquals("null", args[2]);
        assertTrue(args[3] instanceof net.minecraft.network.chat.Component);
        var json = net.minecraft.network.chat.Component.Serializer.toJson(c, net.minecraft.core.RegistryAccess.EMPTY);
        assertTrue(json.contains("BlockPos"), json);
    }

    @Test
    void aTabBackgroundSuffixKeepsItsOwnExtension() {
        assertEquals("minecraft:textures/gui/container/creative_inventory/tab_botania.png", Round5Compat.tabBackground("botania.png").toString());
        assertEquals("minecraft:textures/gui/container/creative_inventory/tab_items.png", Round5Compat.tabBackground("items").toString());
    }
}
