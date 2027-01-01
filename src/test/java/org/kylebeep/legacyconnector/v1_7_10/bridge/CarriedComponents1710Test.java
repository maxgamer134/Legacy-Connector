package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Instruments;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.PotDecorations;
import net.minecraft.world.level.saveddata.maps.MapId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;

/** A 1.7.10 storage keeps an item's number, damage and tag: what the game of today says about the stack beyond those comes back out of it. */
class CarriedComponents1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1710Test.bootstrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void enterWorld() {
        new EnchantmentWorld("minecraft:mending").withHorns().join();
    }

    @AfterEach
    void leaveWorld() {
        EnchantmentWorld.leave();
    }

    private static <T> net.minecraft.world.item.ItemStack with(net.minecraft.world.item.Item item, DataComponentType<T> type, T value) {
        var stack = new net.minecraft.world.item.ItemStack(item);
        stack.set(type, value);
        return stack;
    }

    static Stream<net.minecraft.world.item.ItemStack> stacks() {
        var fish = new CompoundTag();
        fish.putInt("BucketVariantTag", 65536);
        return Stream.of(
                with(Items.GOAT_HORN, DataComponents.INSTRUMENT, BuiltInRegistries.INSTRUMENT.getHolderOrThrow(Instruments.SING_GOAT_HORN)),
                with(Items.BEE_NEST, DataComponents.BEES, List.of(BeehiveBlockEntity.Occupant.create(40))),
                with(Items.COMPASS, DataComponents.LODESTONE_TRACKER,
                        new LodestoneTracker(Optional.of(GlobalPos.of(Level.NETHER, new BlockPos(1, 2, 3))), true)),
                with(Items.OMINOUS_BOTTLE, DataComponents.OMINOUS_BOTTLE_AMPLIFIER, 3),
                with(Items.DECORATED_POT, DataComponents.POT_DECORATIONS, new PotDecorations(Items.ANGLER_POTTERY_SHERD, Items.BRICK, Items.BRICK, Items.BRICK)),
                with(Items.TROPICAL_FISH_BUCKET, DataComponents.BUCKET_ENTITY_DATA, CustomData.of(fish)),
                with(Items.COBBLESTONE, DataComponents.MAX_STACK_SIZE, 16),
                with(Items.STICK, DataComponents.RARITY, Rarity.EPIC));
    }

    private static NBTTagCompound tag(net.minecraft.world.item.ItemStack modern) {
        return ItemStack.mcc$wrap(modern.copy()).getTagCompound();
    }

    @ParameterizedTest
    @MethodSource("stacks")
    void whatNumberDamageAndTagKeepMakesTheSameStack(net.minecraft.world.item.ItemStack modern) {
        ItemStack kept = ItemStack.mcc$wrap(modern.copy());
        ItemStack again = new ItemStack(kept.getItem(), 1, kept.getItemDamage());
        again.setTagCompound((NBTTagCompound) kept.getTagCompound().copy());
        assertEquals(modern.getComponentsPatch(), again.mcc$modern().getComponentsPatch());
    }

    /** A chest of a mod writes the stack with writeToNBT. */
    @ParameterizedTest
    @MethodSource("stacks")
    void aChestKeepsIt(net.minecraft.world.item.ItemStack modern) {
        var saved = new NBTTagCompound();
        ItemStack.mcc$wrap(modern.copy()).writeToNBT(saved);
        assertEquals(modern.getComponentsPatch(), ItemStack.loadItemStackFromNBT(saved).mcc$modern().getComponentsPatch());
    }

    /** A storage puts things together by number, damage and tag. */
    @ParameterizedTest
    @MethodSource("stacks")
    void equalThingsLieTogether(net.minecraft.world.item.ItemStack modern) {
        ItemStack a = ItemStack.mcc$wrap(modern.copy()), b = ItemStack.mcc$wrap(modern.copy());
        assertTrue(ItemStack.areItemStackTagsEqual(a, b));
        var saved = new NBTTagCompound();
        b.writeToNBT(saved);
        assertTrue(ItemStack.areItemStackTagsEqual(a, ItemStack.loadItemStackFromNBT(saved)));
        assertFalse(ItemStack.areItemStackTagsEqual(a, ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(modern.getItem()))));
    }

    /** A storage of a world whose mod is gone, or a value the registries do not know: the rest is kept. */
    @Test
    void oneThatCannotBeKeptDoesNotTakeTheOthers() {
        var modern = with(Items.GOAT_HORN, DataComponents.INSTRUMENT,
                net.minecraft.core.Holder.Reference.createStandAlone(new net.minecraft.core.HolderOwner<net.minecraft.world.item.Instrument>() {}, Instruments.SING_GOAT_HORN));
        modern.set(DataComponents.MAX_STACK_SIZE, 16);
        ItemStack kept = ItemStack.mcc$wrap(modern);
        NBTTagCompound tag = (NBTTagCompound) kept.getTagCompound().copy();
        assertTrue(tag.hasKey(ComponentCarrier.KEY));
        tag.mcc$modern().getCompound(ComponentCarrier.KEY).putInt("gone:component", 1);
        ItemStack again = new ItemStack(kept.getItem(), 1, 0);
        again.setTagCompound(tag);
        assertEquals(16, again.mcc$modern().get(DataComponents.MAX_STACK_SIZE));
    }

    @Test
    void whatWasTakenAwayStaysAway() {
        var apple = new net.minecraft.world.item.ItemStack(Items.APPLE);
        apple.remove(DataComponents.FOOD);
        aChestKeepsIt(apple);
    }

    @Test
    void aThingWithADurabilityOfItsOwnKeepsItsWear() {
        var stick = new net.minecraft.world.item.ItemStack(Items.STICK);
        stick.set(DataComponents.MAX_STACK_SIZE, 1);
        stick.set(DataComponents.MAX_DAMAGE, 100);
        stick.set(DataComponents.DAMAGE, 5);
        aChestKeepsIt(stick);
    }

    @Test
    void whatTheOldStackSaysItselfIsNotSaidTwice() {
        var worn = new net.minecraft.world.item.ItemStack(Items.DIAMOND_SWORD);
        worn.setDamageValue(37);
        assertNull(tag(worn));
        assertNull(tag(with(Items.FILLED_MAP, DataComponents.MAP_ID, new MapId(5))));
        var data = new CompoundTag();
        data.putInt("power", 3);
        assertEquals(1, tag(with(Items.STICK, DataComponents.CUSTOM_DATA, CustomData.of(data))).mcc$modern().size());
        assertNull(tag(Brewing1710.stackOf(8194)), "a potion's name is made from its damage value");
    }
}
