package org.kylebeep.legacyconnector.compat.mekanism;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalBuilder;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The four chemical kinds of 1.20.1's Mekanism over the one of its 1.21.1 build, against that build's own classes. */
class ChemicalBridge1201Test {
    private static Chemical gas;
    private static Chemical infuse;
    private static Chemical pigment;
    private static Chemical slurry;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!MekanismAPI.CHEMICAL_REGISTRY.containsKey(MekanismAPI.EMPTY_CHEMICAL_NAME)) {
            Registry.register(MekanismAPI.CHEMICAL_REGISTRY, MekanismAPI.EMPTY_CHEMICAL_NAME, MekanismAPI.EMPTY_CHEMICAL);
        }
        gas = register("test_gas", ChemicalBuilder.builder());
        infuse = register("test_infuse", ChemicalBuilder.infuseType());
        pigment = register("test_pigment", ChemicalBuilder.pigment());
        slurry = register("test_slurry", ChemicalBuilder.cleanSlurry());
    }

    private static Chemical register(String name, ChemicalBuilder builder) {
        return Registry.register(MekanismAPI.CHEMICAL_REGISTRY, ResourceLocation.fromNamespaceAndPath("lctest", name), new Chemical(builder));
    }

    /** One tank of the native handler: takes any chemical. */
    private static class Tanks implements IChemicalHandler {
        final ChemicalStack[] in;

        Tanks(ChemicalStack... in) {
            this.in = in;
        }

        @Override
        public int getChemicalTanks() {
            return in.length;
        }

        @Override
        public ChemicalStack getChemicalInTank(int tank) {
            return in[tank];
        }

        @Override
        public void setChemicalInTank(int tank, ChemicalStack stack) {
            in[tank] = stack;
        }

        @Override
        public long getChemicalTankCapacity(int tank) {
            return 1000;
        }

        @Override
        public boolean isValid(int tank, ChemicalStack stack) {
            return true;
        }

        @Override
        public ChemicalStack insertChemical(int tank, ChemicalStack stack, Action action) {
            if (stack.isEmpty() || !in[tank].isEmpty() && in[tank].getChemical() != stack.getChemical()) return stack;
            long taken = Math.min(1000 - in[tank].getAmount(), stack.getAmount());
            if (action.execute()) in[tank] = new ChemicalStack(stack.getChemical(), in[tank].getAmount() + taken);
            return taken == stack.getAmount() ? ChemicalStack.EMPTY : new ChemicalStack(stack.getChemical(), stack.getAmount() - taken);
        }

        @Override
        public ChemicalStack extractChemical(int tank, long amount, Action action) {
            long out = Math.min(amount, in[tank].getAmount());
            if (out <= 0) return ChemicalStack.EMPTY;
            ChemicalStack result = new ChemicalStack(in[tank].getChemical(), out);
            if (action.execute()) in[tank] = out == in[tank].getAmount() ? ChemicalStack.EMPTY : new ChemicalStack(in[tank].getChemical(), in[tank].getAmount() - out);
            return result;
        }
    }

    /** A 1.20.1 mod's own handler, with the old names only. */
    private static class ModHandler extends Tanks implements KindHandler {
        ModHandler(ChemicalStack... in) {
            super(in);
        }

        @Override
        public int getTanks() {
            return in.length;
        }

        @Override
        public long getTankCapacity(int tank) {
            return 500;
        }

        @Override
        public int getChemicalTanks() {
            return KindHandler.super.getChemicalTanks();
        }

        @Override
        public long getChemicalTankCapacity(int tank) {
            return KindHandler.super.getChemicalTankCapacity(tank);
        }
    }

    @Test
    void theKindOfAChemicalIsThatOfItsBuilder() {
        assertEquals(List.of(ChemicalKind.GAS, ChemicalKind.INFUSION, ChemicalKind.PIGMENT, ChemicalKind.SLURRY),
                List.of(ChemicalKind.of(gas), ChemicalKind.of(infuse), ChemicalKind.of(pigment), ChemicalKind.of(slurry)));
        assertEquals(ChemicalKind.SLURRY, ChemicalKind.of("block/own_picture", true), "a slurry with a texture of its own has its ore tag");
        assertTrue(ChemicalKind.isGas(gas) && !ChemicalKind.isGas(slurry) && !ChemicalKind.isGas("text") && !ChemicalKind.isGas(null));
        ChemicalStack s = new ChemicalStack(slurry, 5);
        assertTrue(ChemicalKind.isSlurryStack(s) && !ChemicalKind.isGasStack(s) && !ChemicalKind.isInfusionStack(s) && !ChemicalKind.isPigmentStack(s) && !ChemicalKind.isSlurry(s));
        assertTrue(ChemicalKind.isGasStack(ChemicalStack.EMPTY) && ChemicalKind.isSlurryStack(ChemicalStack.EMPTY), "each kind had an empty stack");
    }

    @Test
    void eachRegistryHoldsItsKindAndTheEmptyChemical() {
        IForgeRegistry<?>[] all = {MekanismCompat.gasRegistry(), MekanismCompat.infuseTypeRegistry(), MekanismCompat.pigmentRegistry(), MekanismCompat.slurryRegistry()};
        Chemical[] own = {gas, infuse, pigment, slurry};
        for (int i = 0; i < 4; i++) {
            Set<ResourceLocation> names = all[i].getKeys().stream().filter(id -> id.getNamespace().equals("lctest")).collect(Collectors.toSet());
            assertEquals(Set.of(own[i].getRegistryName()), names);
            assertTrue(all[i].containsKey(MekanismAPI.EMPTY_CHEMICAL_NAME));
            assertSame(own[i], all[i].getValue(own[i].getRegistryName()));
            assertNotEquals(all[i], all[(i + 1) % 4], "mods keep things by registry");
        }
        assertSame(all[0], MekanismCompat.gasRegistry());
    }

    @Test
    void aStackIsSavedAndSentInTheOldForm() {
        for (Chemical c : List.of(gas, infuse, pigment, slurry)) {
            CompoundTag tag = ChemicalCompat.write(new ChemicalStack(c, 1234567890123L), new CompoundTag());
            assertEquals(c.getRegistryName().toString(), tag.getString(ChemicalKind.of(c).nbtKey));
            ChemicalStack read = ChemicalCompat.readFromNBT(tag);
            assertSame(c, read.getChemical());
            assertEquals(1234567890123L, read.getAmount());
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            ChemicalCompat.writeToPacket(read, buf);
            ChemicalCompat.writeToPacket(ChemicalStack.EMPTY, buf);
            ChemicalStack sent = ChemicalCompat.readFromPacket(buf);
            assertTrue(sent.getChemical() == c && sent.getAmount() == 1234567890123L && ChemicalCompat.readFromPacket(buf).isEmpty());
            assertEquals(0, buf.readableBytes());
        }
        assertTrue(ChemicalCompat.readFromNBT(null).isEmpty() && ChemicalCompat.readFromNBT(new CompoundTag()).isEmpty());
        CompoundTag gone = new CompoundTag();
        gone.putString("gasName", "lctest:gone");
        gone.putLong("amount", 5);
        assertTrue(ChemicalCompat.readFromNBT(gone).isEmpty());
        BoxedChemical box = BoxedChemical.box(pigment);
        assertEquals(ChemicalType.PIGMENT, box.getChemicalType());
        assertEquals(box, BoxedChemical.read(box.write(new CompoundTag())));
        assertSame(BoxedChemical.EMPTY, BoxedChemical.box(MekanismAPI.EMPTY_CHEMICAL));
    }

    @Test
    void insertingFillsTheTanksOfThatChemicalBeforeEmptyOnes() {
        for (Action action : Action.values()) {
            var asked = new java.util.ArrayList<String>();
            ChemicalStack[] in = {ChemicalStack.EMPTY, new ChemicalStack(slurry, 1), new ChemicalStack(gas, 3), ChemicalStack.EMPTY, new ChemicalStack(gas, 9)};
            // each tank takes ten
            InsertChemical ten = (tank, stack, how) -> {
                asked.add(tank + " " + stack.getAmount() + " " + (how == action));
                return stack.getAmount() <= 10 ? ChemicalStack.EMPTY : new ChemicalStack(stack.getChemical(), stack.getAmount() - 10);
            };
            ChemicalStack none = new ChemicalStack(gas, 0);
            org.junit.jupiter.api.Assertions.assertSame(none, ChemicalCompat.insert(new ChemicalStack(gas, 25), action, none, () -> 5, i -> in[i], ten));
            assertEquals(java.util.List.of("2 25 true", "4 15 true", "0 5 true"), asked);
            assertEquals(60, ChemicalCompat.insert(new ChemicalStack(gas, 100), action, none, () -> 5, i -> in[i], ten).getAmount(), "four tanks take ten each");
            asked.clear();
            assertEquals(15, ChemicalCompat.insert(new ChemicalStack(gas, 25), action, none, () -> 1, i -> in[1], ten).getAmount());
            assertEquals(java.util.List.of("0 25 true"), asked, "the only tank decides for itself");
        }
    }

    @Test
    void extractingKeepsToTheFirstChemicalInTheTanksOrder() {
        for (Action action : Action.values()) {
            var asked = new java.util.ArrayList<String>();
            ChemicalStack[] in = {ChemicalStack.EMPTY, new ChemicalStack(gas, 3), new ChemicalStack(slurry, 8), new ChemicalStack(gas, 9), new ChemicalStack(gas, 5)};
            ExtractChemical out = (tank, amount, how) -> {
                asked.add(tank + " " + amount + " " + (how == action));
                return in[tank].isEmpty() ? ChemicalStack.EMPTY : new ChemicalStack(in[tank].getChemical(), Math.min(amount, in[tank].getAmount()));
            };
            ChemicalStack none = new ChemicalStack(gas, 0);
            ChemicalStack got = ChemicalCompat.extract(10, action, none, () -> 5, i -> in[i], out);
            assertSame(gas, got.getChemical());
            assertEquals(10, got.getAmount());
            assertEquals(java.util.List.of("0 10 true", "1 10 true", "3 7 true"), asked, "the slurry is passed over, the last tank is not needed");
            asked.clear();
            got = ChemicalCompat.extract(new ChemicalStack(slurry, 20), action, none, () -> 5, i -> in[i], out);
            assertSame(slurry, got.getChemical());
            assertEquals(8, got.getAmount());
            assertEquals(java.util.List.of("2 20 true"), asked, "only tanks with that chemical");
            assertSame(none, ChemicalCompat.extract(new ChemicalStack(pigment, 1), action, none, () -> 5, i -> in[i], out));
            asked.clear();
            assertSame(none, ChemicalCompat.extract(new ChemicalStack(gas, 4), action, none, () -> 1, i -> in[2], out), "the only tank has another chemical");
            assertEquals(java.util.List.of(), asked);
            assertEquals(3, ChemicalCompat.extract(new ChemicalStack(gas, 4), action, none, () -> 1, i -> in[1], (tank, amount, how) -> out.extract(1, amount, how)).getAmount());
        }
    }

    @Test
    void aStackInAPacketSaysFirstWhetherThereIsOne() {
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        ChemicalCompat.writeChemicalStack(buffer, ChemicalStack.EMPTY);
        assertEquals(1, buffer.readableBytes(), "one byte for nothing, as in 10.4");
        assertTrue(ChemicalCompat.readChemicalStack(buffer).isEmpty());
        CompoundTag nbt = new CompoundTag();
        assertSame(slurry, ChemicalCompat.readChemicalFromNBT(nbt, slurry, "gasName", id -> gas), "nothing saved");
        assertSame(slurry, ChemicalCompat.readChemicalFromNBT(null, slurry, "gasName", id -> gas));
        nbt.putString("gasName", "mekanism:hydrogen");
        assertSame(gas, ChemicalCompat.readChemicalFromNBT(nbt, slurry, "gasName", id -> id.toString().equals("mekanism:hydrogen") ? gas : null));
        assertSame(slurry, ChemicalCompat.readChemicalFromRegistry(null, slurry, null));
    }

    @Test
    void aNativeHandlerShowsEachKindItsOwnContents() {
        Tanks tanks = new Tanks(new ChemicalStack(slurry, 100), ChemicalStack.EMPTY, new ChemicalStack(gas, 30));
        KindHandler gases = KindViews.of(ChemicalKind.GAS, tanks);
        assertTrue(gases instanceof IGasHandler && !(gases instanceof ISlurryHandler));
        assertEquals(3, gases.getTanks());
        assertEquals(1000, gases.getTankCapacity(0));
        assertTrue(gases.getChemicalInTank(0).isEmpty(), "the slurry is no gas");
        assertTrue(gases.extractChemical(0, 10, Action.EXECUTE).isEmpty());
        assertEquals(30, gases.extractChemical(500, Action.SIMULATE).getAmount());
        assertSame(gas, gases.extractChemical(500, Action.SIMULATE).getChemical());
        ChemicalStack paint = new ChemicalStack(pigment, 5);
        assertSame(paint, gases.insertChemical(1, paint, Action.EXECUTE));
        assertSame(paint, gases.insertChemical(paint, Action.EXECUTE));
        assertFalse(gases.isValid(1, paint));
        assertTrue(gases.extractChemical(new ChemicalStack(slurry, 5), Action.EXECUTE).isEmpty());
        assertTrue(gases.insertChemical(new ChemicalStack(gas, 50), Action.EXECUTE).isEmpty());
        assertEquals(80, tanks.in[2].getAmount());
        assertEquals(100, tanks.in[0].getAmount());
        KindHandler slurries = KindViews.of(ChemicalKind.SLURRY, tanks);
        assertEquals(100, slurries.extractChemical(100, Action.EXECUTE).getAmount());
        assertTrue(tanks.in[0].isEmpty());
    }

    @Test
    void aModsHandlersAnswerTheNativeOneAndComeBackThemselves() {
        ModHandler gases = new ModHandler(new ChemicalStack(gas, 7));
        ModHandler slurries = new ModHandler(ChemicalStack.EMPTY, new ChemicalStack(slurry, 9));
        IChemicalHandler all = KindViews.combine(new KindHandler[] {gases, null, null, slurries});
        assertEquals(3, all.getChemicalTanks());
        assertEquals(500, all.getChemicalTankCapacity(2));
        assertEquals(List.of(7L, 0L, 9L), List.of(all.getChemicalInTank(0).getAmount(), all.getChemicalInTank(1).getAmount(), all.getChemicalInTank(2).getAmount()));
        ChemicalStack mud = new ChemicalStack(slurry, 20);
        assertSame(mud, all.insertChemical(0, mud, Action.EXECUTE), "a gas tank takes no slurry");
        assertFalse(all.isValid(0, mud));
        assertTrue(all.insertChemical(mud, Action.EXECUTE).isEmpty());
        assertEquals(7, gases.in[0].getAmount());
        assertEquals(29, slurries.in[1].getAmount());
        ChemicalStack paint = new ChemicalStack(pigment, 5);
        assertSame(paint, all.insertChemical(paint, Action.EXECUTE), "no handler for it");
        assertSame(gas, all.extractChemical(3, Action.EXECUTE).getChemical());
        assertEquals(4, gases.in[0].getAmount());
        assertSame(gases, KindViews.of(ChemicalKind.GAS, all), "another 1.20.1 mod gets the mod's own handler");
        assertNull(KindViews.of(ChemicalKind.PIGMENT, all));
        assertNull(KindViews.combine(new KindHandler[4]));
    }

    /** As the ore mods do it: a register of their own over the wrapper, a pair of slurries under the merged registry's name. */
    private static class Slurries extends WrappedDeferredRegister<Chemical> {
        Slurries() {
            super("lctest", MekanismAPI.CHEMICAL_REGISTRY_NAME);
        }

        net.neoforged.neoforge.registries.DeferredHolder<Chemical, Chemical> add(String name) {
            return internal.register(name, () -> new Chemical(ChemicalBuilder.dirtySlurry()));
        }
    }

    @Test
    void aRegisteredSlurryIsTheNativeHoldersOwn() {
        var dirty = new Slurries().add("test_slurry");
        var pair = new mekanism.common.registration.impl.SlurryRegistryObject<>(ChemicalCompat.deferred(dirty), ChemicalCompat.deferred(new Slurries().add("test_gas")));
        assertEquals(ResourceLocation.fromNamespaceAndPath("lctest", "test_slurry"), pair.getId());
        // looked up by their keys: the holders ask the game's registry of registries, which gets the library's one from an event no unit test fires
        assertSame(slurry, MekanismAPI.CHEMICAL_REGISTRY.get(pair.getId()));
        assertSame(gas, MekanismAPI.CHEMICAL_REGISTRY.get(pair.getCleanSlurry().getKey()));
    }
}
