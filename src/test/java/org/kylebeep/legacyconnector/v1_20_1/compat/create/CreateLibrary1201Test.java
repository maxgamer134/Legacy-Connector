package org.kylebeep.legacyconnector.v1_20_1.compat.create;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.simibubi.create.content.trains.station.TrainEditPacket;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.LibraryChannel;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Backtank air in parts of a unit, and a library's own packet on its channel. */
class CreateLibrary1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        // Create's component types come with registries of its own, which it adds before a game closes the list
        ((net.minecraft.core.MappedRegistry<?>) (net.minecraft.core.Registry<?>) net.minecraft.core.registries.BuiltInRegistries.REGISTRY).unfreeze();
    }

    /** Ten uses of a tenth take one unit, not none and not ten. */
    @Test
    void partsOfAUnitAddUp() {
        float used = 0;
        int whole = 0;
        for (int i = 0; i < 64; i++) {
            BacktankAir1201.Taken t = BacktankAir1201.take(used, 0.125F);
            used = t.part();
            whole += t.whole();
        }
        assertEquals(8, whole);
        assertEquals(0, used);
        assertEquals(new BacktankAir1201.Taken(2, 0.25F), BacktankAir1201.take(0.75F, 1.5F));
    }

    @Test
    void theUsedPartStaysOnTheTankUntilItIsFilled() {
        ItemStack tank = new ItemStack(Items.IRON_CHESTPLATE);
        BacktankAir1201.write(tank, 0.25F, 40);
        assertEquals(0.25F, BacktankAir1201.used(tank, 40));
        assertEquals(0.25F, BacktankAir1201.used(tank.copy(), 40));
        assertEquals(0, BacktankAir1201.used(tank, 41));
        BacktankAir1201.write(tank, 0, 40);
        assertNull(tank.get(DataComponents.CUSTOM_DATA));
        BacktankAir1201.write(tank, 0, 40);
        assertNull(tank.get(DataComponents.CUSTOM_DATA));
    }

    /** The tag key 1.20.1 add-ons fill a tank with, and take air from. */
    @Test
    void airWrittenIntoTheTagIsTheTanksAir() {
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var before = items.getTags().collect(java.util.stream.Collectors.toMap(com.mojang.datafixers.util.Pair::getFirst, p -> p.getSecond().stream().toList()));
        var with = new java.util.HashMap<net.minecraft.tags.TagKey<net.minecraft.world.item.Item>, List<net.minecraft.core.Holder<net.minecraft.world.item.Item>>>(before);
        with.put(com.simibubi.create.AllTags.AllItemTags.PRESSURIZED_AIR_SOURCES.tag, List.of(Items.IRON_CHESTPLATE.builtInRegistryHolder()));
        items.bindTags(with);
        try {
            BacktankAir1201.install();
            var air = com.simibubi.create.AllDataComponents.BACKTANK_AIR;
            ItemStack tank = new ItemStack(Items.IRON_CHESTPLATE);
            var tag = org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.getOrCreateTag(tank);
            assertEquals(false, tag.contains("Air"));
            tag.putInt("Air", 900);
            assertEquals(900, tank.get(air));
            // whole units are the component alone (asking for the tag to write leaves an empty one, as in 1.20.1)
            assertEquals(false, tank.get(DataComponents.CUSTOM_DATA).copyTag().contains("Air"));
            tag.putFloat("Air", 899.25F);
            assertEquals(900, tank.get(air));
            assertEquals(899.25F, tag.getFloat("Air"));
            assertEquals(899.25F, org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.getOrCreateTag(tank.copy()).getFloat("Air"));
            assertEquals(0.75F, BacktankAir1201.used(tank, 900));
            // the library fills or empties it: the part is of that unit no more once there is more air
            tank.set(air, 901);
            assertEquals(901, org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.getOrCreateTag(tank).getFloat("Air"));
            org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.getOrCreateTag(tank).remove("Air");
            assertNull(tank.get(air));
            // on any other item the name is a mod's own
            ItemStack other = new ItemStack(Items.STICK);
            org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.getOrCreateTag(other).putInt("Air", 7);
            assertNull(other.get(air));
            assertEquals(7, other.get(DataComponents.CUSTOM_DATA).copyTag().getInt("Air"));
        } finally {
            items.bindTags(before);
        }
    }

    /** What 1.20.1's potion fluid had in its tag, in the components Create 6 reads. */
    @Test
    void aPotionFluidsTagBecomesItsComponents() {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("Potion", "minecraft:swiftness");
        tag.putString("Bottle", "SPLASH");
        var stack = FluidIngredients1201.potion(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 250), tag);
        assertEquals(true, stack.get(DataComponents.POTION_CONTENTS).is(net.minecraft.world.item.alchemy.Potions.SWIFTNESS));
        assertEquals(com.simibubi.create.content.fluids.potion.PotionFluid.BottleType.SPLASH,
                stack.get(com.simibubi.create.AllDataComponents.POTION_FLUID_BOTTLE_TYPE));
        assertNull(stack.get(DataComponents.CUSTOM_DATA));
        assertEquals("SPLASH", tag.getString("Bottle"));
        assertEquals(250, stack.getAmount());
    }

    @Test
    void aLibrarysPacketGoesOutAsItsPayload() {
        SimplePacketBase edit = CreatePackets1201.trainEdit(new UUID(1, 2), "Express", ResourceLocation.parse("create:traditional"), 3);
        SimpleChannel channel = LibraryChannel.shared();
        var sent = (ServerboundCustomPayloadPacket) channel.toVanillaPacket(edit, NetworkDirection.PLAY_TO_SERVER);
        assertInstanceOf(TrainEditPacket.Serverbound.class, sent.payload());
        assertSame(sent.payload(), ((ServerboundCustomPayloadPacket) channel.toVanillaPacket(sent.payload(), NetworkDirection.PLAY_TO_SERVER)).payload());
    }

    @Test
    void theLibraryChannelIsNoChannelOfItsOwn() {
        SimpleChannel channel = LibraryChannel.shared();
        assertNull(SimpleChannel.existing(ResourceLocation.fromNamespaceAndPath("legacyconnector", "library")));
        assertThrows(IllegalArgumentException.class, () -> channel.sendToServer("text"));
        assertThrows(UnsupportedOperationException.class, () -> channel.registerMessage(0, String.class, (m, b) -> {}, b -> "", (m, c) -> {}, Optional.empty()));
    }
}
