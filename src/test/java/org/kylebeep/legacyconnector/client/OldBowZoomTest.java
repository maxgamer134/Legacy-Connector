package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;

/**
 * Forge 1.12.2's AbstractClientPlayer.getFovModifier: any ItemBow in use narrows the view by min(1, ticks / 20), squared below 1, times 0.15. Forge
 * 1.7.10's EntityPlayerSP.getFOVMultiplier did so for the game's own bow only.
 */
class OldBowZoomTest {
    private static OpenItemRegistry items;
    private static Item bow1122, plain1122, bow1710;
    private static Minecraft gameBefore;
    private static java.lang.reflect.Field instance;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        items = OpenItemRegistry.open();
        bow1122 = new Legacy1122Item(new legacyconnector.v1_12_2.net.minecraft.item.ItemBow() {}, 0, new Item.Properties());
        plain1122 = new Legacy1122Item(new legacyconnector.v1_12_2.net.minecraft.item.Item() {}, 0, new Item.Properties());
        bow1710 = new LegacyItemAdapter(new legacyconnector.v1_7_10.net.minecraft.item.ItemBow() {}, 0, new Item.Properties());
        instance = Minecraft.class.getDeclaredField("instance");
        instance.setAccessible(true);
        gameBefore = (Minecraft) instance.get(null);
    }

    @AfterAll
    static void close() throws Exception {
        instance.set(null, gameBefore);
        if (items != null) items.restore();
    }

    private static void effects(double scale) throws Exception {
        var option = Allocated.of(OptionInstance.class);
        Allocated.set(option, OptionInstance.class, "value", scale);
        var options = Allocated.of(Options.class);
        Allocated.set(options, Options.class, "fovEffectScale", option);
        var game = Allocated.of(Minecraft.class);
        Allocated.set(game, Minecraft.class, "options", options);
        instance.set(null, game);
    }

    private static ComputeFovModifierEvent drawing(Item item, int ticks, float raw) throws Exception {
        var held = new ItemStack(item);
        return new ComputeFovModifierEvent(new Player(BlocksLevel.of(Map.of()), BlockPos.ZERO, 0.0F, new GameProfile(new UUID(3, 5), "Somebody")) {
            @Override public boolean isUsingItem() { return ticks >= 0; }
            @Override public ItemStack getUseItem() { return held; }
            @Override public int getTicksUsingItem() { return ticks; }
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        }, raw);
    }

    private static float before1122(Item item, int ticks, float raw) throws Exception {
        var event = drawing(item, ticks, raw);
        OldBowZoom.before1122(event);
        return event.getNewFovModifier();
    }

    @Test
    void aBowOf1122NarrowsTheViewAsItIsDrawn() throws Exception {
        effects(1);
        assertEquals(1 - 0.25F * 0.15F, before1122(bow1122, 10, 1), 1.0E-6F);
        assertEquals(0.85F, before1122(bow1122, 20, 1), 1.0E-6F);
        assertEquals(1.2F * 0.85F, before1122(bow1122, 72, 1.2F), 1.0E-6F, "running");
        assertEquals(1, before1122(bow1122, -1, 1), "at rest");
        assertEquals(1, before1122(plain1122, 20, 1), "no bow");
        assertEquals(1, before1122(Items.BOW, 20, 1), "the game does its own");
        assertEquals(1, before1122(bow1710, 20, 1), "left to the other version's hook");
    }

    /** The game weakens the whole change by the setting: lerp(scale, 1, raw * zoom). */
    @Test
    void theFovEffectsSettingCounts() throws Exception {
        effects(0.5);
        assertEquals(0.5F + 0.5F * 1.2F * 0.85F, before1122(bow1122, 20, 1.2F), 1.0E-6F);
        effects(0);
        assertEquals(1, before1122(bow1122, 20, 1.2F), 1.0E-6F);
    }

    /** Forge 1.8.9 to 1.11.2 mods zoom for their own bows. */
    @Test
    void aBowOfAnOlderModIsLeftToItsModFirst() throws Exception {
        for (String older : new String[] {"1.8", "1.8.9", "1.9", "1.9.4", "1.10.2", "1.11", "1.11.2"}) assertEquals(true, OldBowZoom.gameBowOnly(older), older);
        for (String every : new String[] {"", "1.12", "1.12.2", "1.7.10", "1.1", "1.13.2"}) assertEquals(false, OldBowZoom.gameBowOnly(every), every);
        effects(1);
        var own = drawing(bow1122, 20, 1);
        OldBowZoom.before1122(own, "1.11.2");
        assertEquals(1, own.getNewFovModifier(), 1.0E-6F, "the mod is asked first");
        own.setNewFovModifier(0.8F);
        OldBowZoom.afterOlder(own, 1, true, "1.11.2");
        assertEquals(0.8F, own.getNewFovModifier(), 1.0E-6F, "zoomed once");
        var alone = drawing(bow1122, 20, 1);
        OldBowZoom.before1122(alone, "1.11.2");
        OldBowZoom.afterOlder(alone, 1, false, "1.11.2");
        assertEquals(1, alone.getNewFovModifier(), 1.0E-6F, "the old combat");
        OldBowZoom.afterOlder(alone, 1, true, "1.11.2");
        assertEquals(0.85F, alone.getNewFovModifier(), 1.0E-6F);
        var later = drawing(bow1122, 20, 1);
        OldBowZoom.afterOlder(later, 1, true, "1.12.2");
        assertEquals(1, later.getNewFovModifier(), 1.0E-6F, "had its zoom before the event");
        OldBowZoom.before1122(later, "1.12.2");
        assertEquals(0.85F, later.getNewFovModifier(), 1.0E-6F);
        var twice = drawing(bow1122, 20, 1);
        OldBowZoom.before1122(twice);
        OldBowZoom.afterOlder(twice, twice.getNewFovModifier());
        assertEquals(0.85F, twice.getNewFovModifier(), 1.0E-6F, "a 1.12.2 bow once");
    }

    @Test
    void aBowOf1710WhoseModZoomsItselfZoomsOnce() throws Exception {
        effects(1);
        var alone = drawing(bow1710, 20, 1);
        OldBowZoom.after1710(alone, alone.getNewFovModifier(), true);
        assertEquals(0.85F, alone.getNewFovModifier(), 1.0E-6F);

        var own = drawing(bow1710, 20, 1);
        float before = own.getNewFovModifier();
        own.setNewFovModifier(before * 0.8F); // the mod's FOVUpdateEvent handler
        OldBowZoom.after1710(own, before, true);
        assertEquals(0.8F, own.getNewFovModifier(), 1.0E-6F);

        var original = drawing(bow1710, 20, 1);
        OldBowZoom.after1710(original, original.getNewFovModifier(), false);
        assertEquals(1, original.getNewFovModifier(), "items.modernCombat = false: 1.7.10 zoomed for its own bow only");
    }
}
