package org.kylebeep.legacyconnector.compat.mekanism;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import mekanism.api.Action;
import mekanism.api.energy.IEnergyConversion;
import mekanism.api.energy.ISidedStrictEnergyHandler;
import mekanism.api.energy.IStrictEnergyHandler;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.config.IMekanismConfig;
import mekanism.common.config.value.CachedDoubleValue;
import mekanism.common.config.value.CachedLongValue;
import mekanism.common.config.value.CachedValue;
import mekanism.common.util.UnitDisplayUtils;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** 1.20.1's Mekanism counted energy with four decimals, its 1.21.1 build counts whole joules: the numbers, and transfers between the two. */
class EnergyBridge1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static FloatingLong n(String s) {
        return FloatingLong.parseFloatingLong(s);
    }

    private static void is(String expected, FloatingLong n) {
        assertEquals(expected, n.toString());
    }

    // ---- the number

    @Test
    void itCountsWithFourDecimals() {
        is("2.5000", FloatingLong.create(2.5));
        is("0.3000", n("0.1").add(n("0.2")));
        is("2", n("1.5").add(n("0.5")));
        is("0.7500", n("1.25").subtract(n("0.5")));
        is("0", n("1").subtract(n("2")));
        is("6.2500", n("2.5").multiply(n("2.5")));
        is("25", n("2.5").multiply(10));
        is("0.3333", n("1").divide(3));
        is("0.6667", n("2").divide(3));
        is("0.4000", FloatingLong.ONE.divide(n("2.5")));
        assertEquals(3, n("10").divideToInt(n("3")));
        assertThrows(ArithmeticException.class, () -> n("1").divide(0));
        assertThrows(IllegalArgumentException.class, () -> n("1").multiply(-1.0));
        is("0", FloatingLong.create(-1.0));
    }

    /** A constant multiplied past the signed long's end keeps a negative rest in the original, and its text is cut like any other. */
    @Test
    void aNegativeRestHasAText() {
        is("1844489939930217.-257", FloatingLong.createConst(1844674407370955L).timesEqual(n("0.9999")));
    }

    /** Above the signed long's end, up to its own; the plain long a mod reads stops at the signed one. */
    @Test
    void itIsUnsignedAndStopsAtItsEnd() {
        FloatingLong big = n("18446744073709551000");
        assertTrue(big.greaterThan(FloatingLong.create(Long.MAX_VALUE)));
        assertEquals(Long.MAX_VALUE, big.longValue());
        assertEquals(Integer.MAX_VALUE, big.intValue());
        is("18446744073709551615.9999", big.add(big));
        is("18446744073709551615.9999", big.multiply(2));
        assertSame(FloatingLong.MAX_VALUE, FloatingLong.create(1e30));
    }

    @Test
    void theEqualMethodsChangeTheNumberButNoConstant() {
        FloatingLong a = FloatingLong.create(2);
        assertSame(a, a.plusEqual(3));
        is("5", a);
        assertNotSame(a, a.add(1));
        is("5", a);
        FloatingLong c = FloatingLong.createConst(2);
        assertNotSame(c, c.plusEqual(3));
        is("2", c);
        is("0", FloatingLong.ZERO.plusEqual(0));
        FloatingLong.ONE.timesEqual(7);
        is("1", FloatingLong.ONE);
    }

    @Test
    void itGoesThroughAPacket() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        n("123456789012.0405").writeToBuffer(buf);
        is("123456789012.0405", FloatingLong.readFromBuffer(buf));
        assertFalse(buf.isReadable());
    }

    // ---- transfers

    /** One container of the native build's handler. */
    private static final class Store implements ISidedStrictEnergyHandler {
        long in;
        final long max;

        Store(long in, long max) {
            this.in = in;
            this.max = max;
        }

        @Override
        public int getEnergyContainerCount(Direction side) {
            return 1;
        }

        @Override
        public long getEnergy(int container, Direction side) {
            return in;
        }

        @Override
        public void setEnergy(int container, long energy, Direction side) {
            in = energy;
        }

        @Override
        public long getMaxEnergy(int container, Direction side) {
            return max;
        }

        @Override
        public long getNeededEnergy(int container, Direction side) {
            return max - in;
        }

        @Override
        public long insertEnergy(int container, long amount, Direction side, Action action) {
            long taken = Math.min(amount, max - in);
            if (action.execute()) in += taken;
            return amount - taken;
        }

        @Override
        public long extractEnergy(int container, long amount, Direction side, Action action) {
            long got = Math.min(amount, in);
            if (action.execute()) in -= got;
            return got;
        }
    }

    @Test
    void theHandlersNumbersAreTheOldOnes() {
        Store s = new Store(40, 100);
        is("40", EnergyCompat.getEnergy(s, 0));
        is("100", EnergyCompat.getMaxEnergy(s, 0));
        is("60", EnergyCompat.getNeededEnergy(s, 0));
        EnergyCompat.setEnergy(s, 0, n("7.9"));
        assertEquals(7, s.in);
    }

    @Test
    void anInsertedFractionIsNotTaken() {
        Store s = new Store(0, 10);
        is("0.5000", EnergyCompat.insertEnergy(s, n("2.5"), Action.EXECUTE));
        assertEquals(2, s.in);
        is("4.2500", EnergyCompat.insertEnergy(s, n("12.25"), Direction.UP, Action.EXECUTE));
        assertEquals(10, s.in);
        FloatingLong more = n("3.5");
        assertSame(more, EnergyCompat.insertEnergy(s, 0, more, Action.EXECUTE), "full: nothing taken");
        FloatingLong little = n("0.75");
        assertSame(little, EnergyCompat.insertEnergy(new Store(0, 10), little, Action.EXECUTE));
        is("0", EnergyCompat.insertEnergy(new Store(0, 10), n("3"), Action.SIMULATE));
    }

    /** What the mod is told it got was there, and the fraction costs the store its joule. */
    @Test
    void anExtractedFractionIsPaidFor() {
        Store s = new Store(10, 10);
        is("2.5000", EnergyCompat.extractEnergy(s, n("2.5"), Action.SIMULATE));
        assertEquals(10, s.in);
        is("2.5000", EnergyCompat.extractEnergy(s, n("2.5"), Direction.UP, Action.EXECUTE));
        assertEquals(7, s.in);
        is("7", EnergyCompat.extractEnergy(s, 0, n("7.5"), Action.EXECUTE));
        assertEquals(0, s.in);
        assertTrue(EnergyCompat.extractEnergy(s, n("1"), Action.EXECUTE).isZero());
    }

    @Test
    void aTransferNeverMakesEnergy() {
        for (String amount : List.of("0", "0.0001", "0.5", "1", "2.5", "9.9999", "10", "11.5", "18446744073709551615.9999")) {
            Store s = new Store(3, 10);
            FloatingLong left = EnergyCompat.insertEnergy(s, n(amount), Action.EXECUTE);
            assertEquals(0, n(amount).subtract(left).compareTo(FloatingLong.create(s.in - 3)), "inserted " + amount);
            long before = s.in;
            FloatingLong got = EnergyCompat.extractEnergy(s, n(amount), Action.EXECUTE);
            assertTrue(got.smallerOrEqual(FloatingLong.create(before - s.in)) && got.smallerOrEqual(n(amount)), "extracted " + amount);
        }
    }

    // ---- units, configs, display, capability

    @Test
    void unitsConvertByTheirRate() {
        IEnergyConversion fe = new IEnergyConversion() {
            @Override
            public boolean isEnabled() {
                return true;
            }

            @Override
            public double getConversion() {
                return 2.5;
            }
        };
        FloatingLong three = FloatingLong.create(3);
        is("7.5000", EnergyCompat.convertFrom(fe, three));
        is("3", three);
        assertSame(three, EnergyCompat.convertInPlaceFrom(fe, three));
        is("7.5000", three);
        is("3", EnergyCompat.convertTo(fe, three));
        assertSame(three, EnergyCompat.convertInPlaceTo(fe, three));
        is("3", three);
        assertSame(three, EnergyCompat.convertFrom(EnergyUnit.JOULES, three));
        assertSame(three, EnergyCompat.convertInPlaceTo(EnergyUnit.JOULES, three));
    }

    /** A config of the native build, or of an add-on of it: the fields 10.4 had as amounts of energy. */
    public static final class Config implements IMekanismConfig {
        private final ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        public final CachedLongValue energyPerInput = CachedLongValue.wrap(this, builder.define("energyPerInput", 1000000L));
        public final CachedDoubleValue rate = CachedDoubleValue.wrap(this, builder.define("rate", 2.5));
        public final String other = "";
        private final ModConfigSpec spec = builder.build();

        @Override
        public String getFileName() {
            return "test";
        }

        @Override
        public String getTranslation() {
            return "test";
        }

        @Override
        public ModConfigSpec getConfigSpec() {
            return spec;
        }

        @Override
        public ModConfig.Type getConfigType() {
            return ModConfig.Type.SERVER;
        }

        @Override
        public void save() {}

        @Override
        public void clearCache(boolean unloading) {}

        @Override
        public void addCachedValue(CachedValue<?> value) {}
    }

    @Test
    void aConfigFieldIsReadAsTheOldValue() throws Exception {
        Config config = new Config();
        CachedFloatingLongValue rate = EnergyCompat.config(config, "rate");
        is("2.5000", rate.getOrDefault());
        is("1000000", EnergyCompat.config(config, "energyPerInput").getOrDefault());
        rate.getOrDefault().timesEqual(4);
        is("2.5000", rate.getOrDefault());
        assertThrows(NoSuchFieldError.class, () -> EnergyCompat.config(config, "gone"));
        assertThrows(NoSuchFieldError.class, () -> EnergyCompat.config(config, "other"));
        // the descriptors 1.20.1 mods were compiled against: the value's class was generic
        for (String m : List.of("get", "getOrDefault")) {
            assertTrue(java.util.Arrays.stream(CachedFloatingLongValue.class.getMethods()).anyMatch(x -> x.getName().equals(m) && x.getReturnType() == Object.class), m);
        }
        assertNotNull(CachedFloatingLongValue.class.getMethod("set", Object.class));
    }

    @Test
    void aFractionOfAJouleIsShown() {
        assertEquals(UnitDisplayUtils.getDisplayShort(7.14, EnergyUnit.JOULES), EnergyDisplay.text(n("7.14"), EnergyUnit.JOULES));
        assertNotEquals(EnergyDisplay.text(n("7"), EnergyUnit.JOULES).getString(), EnergyDisplay.text(n("7.14"), EnergyUnit.JOULES).getString());
        assertEquals(UnitDisplayUtils.getDisplayShort(EnergyUnit.FORGE_ENERGY.convertToDouble(1234567), EnergyUnit.FORGE_ENERGY),
                EnergyDisplay.text(FloatingLong.create(1234567), EnergyUnit.FORGE_ENERGY), "whole joules read as the library writes them");
        assertEquals(mekanism.common.util.text.EnergyDisplay.of(Long.MAX_VALUE).getTextComponent(), EnergyDisplay.of(FloatingLong.MAX_VALUE).getTextComponent());
    }

    @Test
    void theEnergyCapabilityIsTheLibrarysOwn() {
        var cap = new EnergyCapability().get();
        assertSame(Capabilities.STRICT_ENERGY.block(), cap.mcc$block);
        assertSame(Capabilities.STRICT_ENERGY.item(), cap.mcc$item);
        assertSame(Capabilities.STRICT_ENERGY.entity(), cap.mcc$entity);
        assertNull(cap.mcc$view);
        assertEquals("mekanism/api/energy/IStrictEnergyHandler", cap.getName());
    }

    /** A mod's block entity that has an energy handler of Mekanism's kind on one side, and asks the game for its own while it answers. */
    private static final class Battery extends BlockEntity implements ICapabilityProvider {
        final IStrictEnergyHandler handler = (IStrictEnergyHandler) Proxy.newProxyInstance(EnergyBridge1201Test.class.getClassLoader(),
                new Class<?>[] {IStrictEnergyHandler.class}, (proxy, method, args) -> null);

        Battery() {
            super(BlockEntityType.BELL, net.minecraft.core.BlockPos.ZERO, Blocks.BELL.defaultBlockState());
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            if (cap != (Object) EnergyCapability.strictEnergy() || side != Direction.NORTH) return ICapabilityProvider.super.getCapability(cap, side);
            return LazyOptional.of(() -> handler).cast();
        }
    }

    private static IStrictEnergyHandler asked(BlockEntity be, Direction side) {
        return Capabilities.STRICT_ENERGY.block().getCapability(null, be.getBlockPos(), be.getBlockState(), be, side);
    }

    @Test
    void theLibraryFindsTheHandlerOfAModsBlock() throws ReflectiveOperationException {
        Battery battery = new Battery();
        assertNull(asked(battery, Direction.NORTH));
        EnergyCapability.blocks(Allocated.of(RegisterCapabilitiesEvent.class), BlockEntityType.BELL);
        assertSame(battery.handler, asked(battery, Direction.NORTH));
        assertNull(asked(battery, Direction.SOUTH), "no handler there, and no endless asking");
        assertNull(asked(new net.minecraft.world.level.block.entity.BellBlockEntity(battery.getBlockPos(), battery.getBlockState()), Direction.NORTH));
    }

    private static LazyOptional<?> handed(Capability<?> cap, IStrictEnergyHandler handler) {
        return cap == (Object) EnergyCapability.strictEnergy() ? LazyOptional.of(() -> handler) : LazyOptional.empty();
    }

    private static IStrictEnergyHandler handler() {
        return (IStrictEnergyHandler) Proxy.newProxyInstance(EnergyBridge1201Test.class.getClassLoader(), new Class<?>[] {IStrictEnergyHandler.class}, (proxy, method, args) -> null);
    }

    /** A mod's item whose {@code initCapabilities} hands out an energy handler of Mekanism's kind. */
    private static final class Cell extends net.minecraft.world.item.Item implements legacyconnector.v1_20_1.Caps1201.InitCapabilities1201 {
        final IStrictEnergyHandler handler = handler();

        Cell() {
            super(new Properties());
        }

        @Override
        public ICapabilityProvider initCapabilities(net.minecraft.world.item.ItemStack stack, net.minecraft.nbt.CompoundTag nbt) {
            return new ICapabilityProvider() {
                @Override
                public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                    return handed(cap, handler).cast();
                }
            };
        }
    }

    @Test
    void theLibraryFindsTheHandlerOfAModsItem() throws ReflectiveOperationException {
        org.kylebeep.legacyconnector.core.data.TestComponents.bindForgeCaps();
        var open = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        try {
            Cell cell = new Cell();
            var stack = new net.minecraft.world.item.ItemStack(cell);
            assertNull(Capabilities.STRICT_ENERGY.item().getCapability(stack, null));
            EnergyCapability.items(Allocated.of(RegisterCapabilitiesEvent.class), cell);
            assertSame(cell.handler, Capabilities.STRICT_ENERGY.item().getCapability(stack, null));
        } finally {
            open.restore();
        }
    }

    /** A mod's entity (a charged cart) that answers for itself. */
    private static class Cart extends net.minecraft.world.entity.Marker implements ICapabilityProvider {
        static final IStrictEnergyHandler HANDLER = handler();

        Cart(net.minecraft.world.level.Level level) {
            super(net.minecraft.world.entity.EntityType.MARKER, level);
        }

        @Override
        public net.minecraft.world.entity.EntityType<?> getType() {
            return net.minecraft.world.entity.EntityType.MARKER;
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return handed(cap, HANDLER).cast();
        }
    }

    @Test
    void theLibraryFindsTheHandlerOfAModsEntity() throws ReflectiveOperationException {
        Cart cart = Allocated.of(Cart.class);
        assertNull(Capabilities.STRICT_ENERGY.entity().getCapability(cart, null));
        EnergyCapability.entities(Allocated.of(RegisterCapabilitiesEvent.class), net.minecraft.world.entity.EntityType.MARKER);
        assertSame(Cart.HANDLER, Capabilities.STRICT_ENERGY.entity().getCapability(cart, null));
    }

    /** The same under a type that is the game's: only an object that answers for itself is asked. */
    @Test
    void theLibraryFindsTheHandlerOfAModsBlockUnderTheGamesType() throws ReflectiveOperationException {
        class Lectern extends net.minecraft.world.level.block.entity.LecternBlockEntity implements ICapabilityProvider {
            final IStrictEnergyHandler handler = handler();

            Lectern() {
                super(net.minecraft.core.BlockPos.ZERO, Blocks.LECTERN.defaultBlockState());
            }

            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                return handed(cap, handler).cast();
            }
        }
        EnergyCapability.borrowed(Allocated.of(RegisterCapabilitiesEvent.class), BlockEntityType.LECTERN);
        Lectern own = new Lectern();
        assertSame(own.handler, asked(own, Direction.NORTH));
        assertNull(asked(new net.minecraft.world.level.block.entity.LecternBlockEntity(own.getBlockPos(), own.getBlockState()), Direction.NORTH));
    }

    @Test
    void theUnitsOfTheOldHelperAreTheLibrarysOwn() {
        assertSame(EnergyUnit.FORGE_ENERGY, EnergyCompat.feConversion());
        assertSame(EnergyUnit.JOULES, EnergyCompat.jouleConversion());
    }
}
