package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Forge 1.20.1's strict NBT ingredient: the same item, the same damage and the very same tag, no more and no less; the count does not matter. */
class StrictNbtIngredient1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.registerForgeCaps();
        TestComponents.register(LegacyComponents.FLUID_CONTENT, DataComponentType.<SimpleFluidContent>builder().persistent(SimpleFluidContent.CODEC).build());
        MigrateContext.remember(HolderLookup.Provider.create(Stream.of(BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
    }

    private static ItemStack stack(Item item, String nbt) throws Exception {
        ItemStack s = new ItemStack(item);
        ItemStackNbt.setTag(s, TagParser.parseTag(nbt));
        return s;
    }

    private static Ingredient json(String json) {
        return MiscCompat.legacyNbtIngredient((JsonElement) JsonParser.parseString(json));
    }

    @Test
    void onlyTheSameTagMatches() throws Exception {
        Ingredient i = json("{\"type\":\"forge:nbt\",\"item\":\"minecraft:stick\",\"nbt\":\"{a:1}\"}");
        assertTrue(i.test(stack(Items.STICK, "{a:1}")));
        assertTrue(i.test(stack(Items.STICK, "{a:1}").copyWithCount(5)));
        assertFalse(i.test(stack(Items.STICK, "{a:1,b:2}")));
        assertFalse(i.test(stack(Items.STICK, "{a:1,display:{Name:'{\"text\":\"n\"}'}}")), "a name is part of the tag");
        assertFalse(i.test(stack(Items.STICK, "{a:2}")));
        assertFalse(i.test(new ItemStack(Items.STICK)));
        assertFalse(i.test(stack(Items.DIRT, "{a:1}")));
        assertFalse(i.isSimple());
    }

    @Test
    void aNameAloneIsNotEnoughWhenThereIsMore() throws Exception {
        Ingredient i = json("{\"type\":\"forge:nbt\",\"item\":\"minecraft:stick\",\"nbt\":\"{display:{Name:'{\\\"text\\\":\\\"n\\\"}'}}\"}");
        assertTrue(i.test(stack(Items.STICK, "{display:{Name:'{\"text\":\"n\"}'}}")));
        assertFalse(i.test(stack(Items.STICK, "{display:{Name:'{\"text\":\"n\"}'},own:1}")));
        assertFalse(i.test(stack(Items.STICK, "{display:{Name:'{\"text\":\"n\"}'},RepairCost:2}")));
    }

    @Test
    void withoutATagOnlyAPlainStackMatches() throws Exception {
        Ingredient i = json("{\"type\":\"forge:nbt\",\"item\":\"minecraft:stick\"}");
        assertTrue(i.test(new ItemStack(Items.STICK)));
        assertFalse(i.test(stack(Items.STICK, "{a:1}")));
    }

    @Test
    void aToolsDamageIsPartOfIt() throws Exception {
        Ingredient fresh = json("{\"type\":\"forge:nbt\",\"item\":\"minecraft:iron_sword\",\"nbt\":{\"Damage\":0}}"), used = json("{\"type\":\"forge:nbt\",\"item\":\"minecraft:iron_sword\",\"nbt\":{\"Damage\":3}}"),
                own = json("{\"type\":\"forge:nbt\",\"item\":\"minecraft:iron_sword\",\"nbt\":{\"a\":1}}");
        ItemStack sword = new ItemStack(Items.IRON_SWORD), worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(3);
        assertTrue(fresh.test(sword));
        assertFalse(fresh.test(worn));
        assertTrue(used.test(worn));
        assertFalse(used.test(sword));
        assertTrue(own.test(stack(Items.IRON_SWORD, "{a:1}")));
        assertFalse(own.test(stack(Items.IRON_SWORD, "{a:1,Damage:3}")));
    }

    private static ItemStack tank(int amount) {
        ItemStack tank = new ItemStack(Items.STICK);
        if (amount > 0) tank.set(LegacyComponents.FLUID_CONTENT.get(), SimpleFluidContent.copyOf(new FluidStack(Fluids.WATER, amount)));
        return tank;
    }

    /** Forge 1.20.1's FluidHandlerItemStack kept the fluid in the stack's tag; here it is a component the tag view does not show. */
    @Test
    void anEmptyTankIsNotAFullOne() {
        Ingredient empty = RoundCompat.strictIngredient(tank(0)), full = RoundCompat.strictIngredient(tank(1000));
        assertTrue(empty.test(tank(0)));
        assertFalse(empty.test(tank(1000)));
        assertTrue(full.test(tank(1000)));
        assertFalse(full.test(tank(0)));
        assertFalse(full.test(tank(500)));
        assertTrue(MiddleCompat.areShareTagsEqual(tank(1000), tank(1000)));
        assertFalse(MiddleCompat.areShareTagsEqual(tank(1000), tank(0)));
    }

    /** What is asked for the fluid is still asked after the recipe was sent. */
    @Test
    void theFluidIsWrittenWithTheIngredient() {
        var ops = MigrateContext.provider().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var written = StrictNbtIngredient1201.TYPE.codec().codec().encodeStart(ops, new StrictNbtIngredient1201(tank(1000))).getOrThrow();
        var read = StrictNbtIngredient1201.TYPE.codec().codec().parse(ops, written).getOrThrow();
        assertTrue(read.test(tank(1000)));
        assertFalse(read.test(tank(0)));
    }

    @Test
    void aCaughtAnimalIsPartOfItAndCapabilityDataIsNot() {
        ItemStack caught = new ItemStack(Items.AXOLOTL_BUCKET), caps = new ItemStack(Items.STICK);
        var data = new net.minecraft.nbt.CompoundTag();
        data.putInt("Variant", 2);
        caught.set(DataComponents.BUCKET_ENTITY_DATA, net.minecraft.world.item.component.CustomData.of(data));
        assertFalse(RoundCompat.strictIngredient(new ItemStack(Items.AXOLOTL_BUCKET)).test(caught));
        assertTrue(RoundCompat.strictIngredient(caught).test(caught.copy()));
        caps.set(org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get(), data);
        assertTrue(RoundCompat.strictIngredient(new ItemStack(Items.STICK)).test(caps), "Forge compared the share tag alone");
    }

    @Test
    void codeThatMakesOneGetsTheSame() throws Exception {
        Ingredient i = RoundCompat.strictIngredient(stack(Items.STICK, "{a:1}"));
        assertTrue(i.test(stack(Items.STICK, "{a:1}")));
        assertFalse(i.test(stack(Items.STICK, "{a:1,b:2}")));
        assertTrue(Round6Compat.isStrictIngredient(i));
        assertFalse(Round6Compat.isPartialIngredient(i));
        assertEquals(1, ItemStackNbt.getTag(Round6Compat.strictIngredientStack(i)).getInt("a"));
        // a tag taken away leaves a removed component, which 1.20.1's tag knew nothing of
        ItemStack cleared = stack(Items.IRON_SWORD, "{Enchantments:[],display:{Name:'{\"text\":\"n\"}'}}");
        ItemStackNbt.setTag(cleared, null);
        cleared.remove(DataComponents.CUSTOM_NAME);
        assertTrue(RoundCompat.strictIngredient(new ItemStack(Items.IRON_SWORD)).test(cleared));
    }
}
