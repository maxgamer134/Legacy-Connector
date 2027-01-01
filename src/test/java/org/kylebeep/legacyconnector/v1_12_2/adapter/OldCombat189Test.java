package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Properties;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemPickaxe;
import legacyconnector.v1_12_2.net.minecraft.item.ItemSword;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;

/** 1.8.9 had no cooldown and no sweep: its mods' weapons follow {@code items.modernCombat} and {@code combat.legacyAttacks}, those made for 1.9 on do not. */
class OldCombat189Test {
    private static OpenItemRegistry items;
    private static Legacy1122Item sword189, pickaxe189, sword1122;

    private Field values;
    private Object valuesBefore;
    private List<LegacyModRecord> mods, modsBefore;

    static class Pickaxe extends ItemPickaxe {
        Pickaxe() {
            super(Item.ToolMaterial.DIAMOND);
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        items = OpenItemRegistry.open();
        sword189 = modern(new ItemSword(Item.ToolMaterial.DIAMOND), "oldarms:sword");
        pickaxe189 = modern(new Pickaxe(), "oldarms:pickaxe");
        sword1122 = modern(new ItemSword(Item.ToolMaterial.DIAMOND), "newarms:sword");
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    private static Legacy1122Item modern(Item legacy, String name) {
        legacy.setRegistryName(name);
        return new Legacy1122Item(legacy, 0, new net.minecraft.world.item.Item.Properties());
    }

    @SuppressWarnings("unchecked")
    @BeforeEach
    void twoMods() throws Exception {
        values = LegacyConfig.class.getDeclaredField("values");
        values.setAccessible(true);
        valuesBefore = values.get(null);
        Field list = LegacyMods.class.getDeclaredField("MODS");
        list.setAccessible(true);
        mods = (List<LegacyModRecord>) list.get(null);
        modsBefore = List.copyOf(mods);
        mods.clear();
        mods.add(mod("oldarms", "1.8.9"));
        mods.add(mod("newarms", null));
    }

    @AfterEach
    void restore() throws Exception {
        values.set(null, valuesBefore);
        mods.clear();
        mods.addAll(modsBefore);
    }

    private static LegacyModRecord mod(String id, String source) {
        var meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("name", id);
        meta.addProperty("version", "1");
        if (source != null) meta.addProperty("sourceVersion", source);
        return new LegacyModRecord("1.12.2", id, "example.Main", null, null, meta);
    }

    private void options(boolean modernCombat, boolean legacyAttacks) throws Exception {
        var p = new Properties();
        p.setProperty("items.modernCombat", String.valueOf(modernCombat));
        p.setProperty("combat.legacyAttacks", String.valueOf(legacyAttacks));
        values.set(null, p);
    }

    /** What the player has with the item in hand: damage, attacks per second, and whether it sweeps. */
    private static void fights(double damage, double speed, boolean sweeps, Legacy1122Item item) {
        assertEquals(damage, held(item, Attributes.ATTACK_DAMAGE, 1.0D), 1.0E-6D, "damage");
        assertEquals(speed, held(item, Attributes.ATTACK_SPEED, 4.0D), 1.0E-6D, "speed");
        assertEquals(sweeps, new ItemStack(item).canPerformAction(ItemAbilities.SWORD_SWEEP), "sweep");
    }

    private static double held(Legacy1122Item item, Holder<Attribute> attribute, double base) {
        double[] sum = {base};
        item.getDefaultAttributeModifiers(new ItemStack(item)).forEach(EquipmentSlot.MAINHAND, (a, m) -> {
            if (a.is(attribute)) sum[0] += m.amount();
        });
        return sum[0];
    }

    @Test
    void byDefaultItFightsAsSwordsDoToday() throws Exception {
        options(true, true);
        fights(7, 1.6D, true, sword189);
        fights(5, 1.2D, false, pickaxe189);
    }

    /** 1.8.9's ItemSword: 4 and the material's 3 on top of the player's 1. */
    @Test
    void theOldCombatHasNoCooldownAndNoSweep() throws Exception {
        options(false, true);
        fights(8, 1024, false, sword189);
        fights(5, 1024, false, pickaxe189);
    }

    @Test
    void withoutEitherItSwingsLikeTheBareHand() throws Exception {
        options(false, false);
        fights(8, 4, false, sword189);
        fights(5, 4, false, pickaxe189);
    }

    @Test
    void aSwordMadeFor1122KeepsItsOwnRules() throws Exception {
        options(false, true);
        fights(7, 1.6D, true, sword1122);
    }

    /** Only players have the cooldown; a mob with the old sword hits for the point more (MobWeaponPoint). */
    @Test
    void aMobsOldSwordLacksAPointOnlyInTodaysCombat() throws Exception {
        options(true, true);
        assertEquals(List.of(true, false, false), lowered());
        options(false, true);
        assertEquals(List.of(false, false, false), lowered());
    }

    private static List<Boolean> lowered() {
        return java.util.stream.Stream.of(sword189, pickaxe189, sword1122).map(i -> OldCombat189.loweredSword(new ItemStack(i))).toList();
    }
}
