package org.kylebeep.legacyconnector.compat.nei;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Dev machine audit fixture, RotaryCraft only (labelled, used by {@link MachineAudit} alone, easy to remove): heat and fluids the way a
 * player supplies them.
 * <ul>
 * <li>Heat: a machine that takes heat from below (blast furnace, composter, compactor: a {@code ThermalMachine}) gets the mod's Heater
 * under it, powered by a creative coil through {@link RotaryCraftPowerFixture} and fuelled with coal through its item capability, set to
 * a temperature short of the machine's maximum.</li>
 * <li>Fluids: a machine that takes fluid from pipes ({@code PipeConnector}) gets, on each free side that connects to one, the mod's pipe
 * or fuel line holding a fluid the machine accepts on that side (its own {@code fill}, simulated), each accepted fluid once, topped up
 * every call. The pipe passes it on as in play.</li>
 * </ul>
 */
final class RotaryCraftSupplyFixture {
    private static final String MACHINES = "Reika.RotaryCraft.Registry.MachineRegistry";
    private static final String THERMAL = "Reika.RotaryCraft.API.Interfaces.ThermalMachine";
    private static final String PIPE_CONNECTOR = "Reika.RotaryCraft.Auxiliary.Interfaces.PipeConnector";
    private static final String TEMPERATURE_TE = "Reika.RotaryCraft.Auxiliary.Interfaces.TemperatureTE";
    private static final String HEATER = "Reika.RotaryCraft.TileEntities.Auxiliary.TileEntityHeater";

    /** What was built for one machine. */
    static final class State {
        int heaterAttempts;
        boolean heaterFuelled, surroundings;
        List<Object[]> pipes; // {BlockPos, Fluid}
    }

    private RotaryCraftSupplyFixture() {}

    static boolean isThermal(Object te) {
        return implementsName(te.getClass(), THERMAL) && !te.getClass().getName().equals(HEATER) && !te.getClass().getName().contains(".Engine.");
    }

    /**
     * A machine that warms from the blocks around it and works in a temperature window (its {@code MINTEMP}, the composter's 40-70 C):
     * fire on netherrack beside it (+50 C) and packed ice on another side (-15 C), as players build it; ambient plus fire alone overshoots.
     */
    static String surroundings(ServerLevel level, BlockPos at, Object te, State st) {
        if (!implementsName(te.getClass(), TEMPERATURE_TE) || isThermal(te)) return null;
        try {
            Method freezing = null;
            try {
                freezing = te.getClass().getMethod("getFreezingPoint");
            } catch (NoSuchMethodException ignored) {
                // not a freezer
            }
            if (freezing != null) {
                // a machine that freezes what it holds (the crystallizer): ice on every free side and dry ice in its coolant slot, as
                // players cool it (ice alone only reaches the freezing point of water in a temperate biome)
                var dry = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("rotarycraft", "dryice"));
                if (dry != net.minecraft.world.item.Items.AIR) {
                    for (Direction d : Direction.values()) {
                        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, at, d);
                        if (items == null) continue;
                        var stack = new net.minecraft.world.item.ItemStack(dry, 16);
                        for (int i = 0; i < items.getSlots() && !stack.isEmpty(); i++) {
                            if (items.getStackInSlot(i).isEmpty() || items.getStackInSlot(i).is(dry)) stack = items.insertItem(i, stack, false);
                        }
                        break;
                    }
                }
                if (!st.surroundings) {
                    st.surroundings = true;
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        if (level.getBlockState(at.relative(d)).isAir()) level.setBlock(at.relative(d), net.minecraft.world.level.block.Blocks.PACKED_ICE.defaultBlockState(), 3);
                    }
                }
                return "cooled by ice beside it (freezes at " + freezing.invoke(te) + " C), now " + te.getClass().getMethod("getTemperature").invoke(te) + " C";
            }
            int min = te.getClass().getField("MINTEMP").getInt(null);
            if (!st.surroundings) {
                st.surroundings = true;
                List<BlockPos> free = new ArrayList<>();
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    if (level.getBlockState(at.relative(d)).isAir()) free.add(at.relative(d));
                }
                if (free.size() < 2) return null;
                level.setBlock(free.get(0).below(), net.minecraft.world.level.block.Blocks.NETHERRACK.defaultBlockState(), 3);
                level.setBlock(free.get(0), net.minecraft.world.level.block.Blocks.FIRE.defaultBlockState(), 3);
                level.setBlock(free.get(1), net.minecraft.world.level.block.Blocks.PACKED_ICE.defaultBlockState(), 3);
            }
            Object own = te.getClass().getMethod("getTemperature").invoke(te);
            return "warmed by fire and cooled by ice beside it (works from " + min + " C), now " + own + " C";
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Heater below a thermal machine, powered and fuelled. Returns a note once the heater runs. */
    static String heat(ServerLevel level, BlockPos at, Object te, State st) {
        if (!isThermal(te)) return surroundings(level, at, te, st);
        try {
            BlockPos hp = at.below();
            Object heater = tileAt(te, hp);
            if (heater == null || !heater.getClass().getName().equals(HEATER)) {
                if (st.heaterAttempts++ > 0) return null;
                Class<?> registry = Class.forName(MACHINES, true, te.getClass().getClassLoader());
                Object heaters = registry.getMethod("valueOf", String.class).invoke(null, "HEATER");
                place(te, hp, registry.getMethod("getBlock").invoke(heaters), (Integer) registry.getMethod("getBlockMetadata").invoke(heaters));
                heater = tileAt(te, hp);
                if (heater == null) return null;
            }
            int max = ((Number) te.getClass().getMethod("getMaxTemperature").invoke(te)).intValue();
            int target = Math.max(50, Math.min(1500, max * 4 / 5));
            field(heater, "setTemperature").setInt(heater, target);
            if (!st.heaterFuelled) {
                IItemHandler items = null;
                for (Direction d : Direction.values()) {
                    items = level.getCapability(Capabilities.ItemHandler.BLOCK, hp, d);
                    if (items != null) break;
                }
                if (items != null) {
                    for (int i = 0; i < items.getSlots(); i++) {
                        var fuel = new net.minecraft.world.item.ItemStack(i % 2 == 0 ? net.minecraft.world.item.Items.COAL : net.minecraft.world.item.Items.BLAZE_ROD, 64);
                        items.insertItem(i, fuel, false);
                    }
                    st.heaterFuelled = true;
                }
            }
            if (RotaryCraftPowerFixture.speed(heater) <= 0 && st.heaterAttempts < 9) {
                RotaryCraftPowerFixture.supply(level, hp, heater, st.heaterAttempts++, 4096, 4096);
                return null;
            }
            Object temp = fieldValue(heater, "temperature");
            Object own = te.getClass().getMethod("getTemperature").invoke(te);
            return "heated from below by a Heater set to " + target + " C, heater " + temp + " C, machine " + own + " C";
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Pipes holding fluids the machine accepts, built once and topped up every call. Returns a note naming the fluids. */
    static String fluids(ServerLevel level, BlockPos at, Object te, State st) {
        if (!implementsName(te.getClass(), PIPE_CONNECTOR)) return null;
        try {
            if (st.pipes == null) {
                st.pipes = new ArrayList<>();
                Class<?> registry = Class.forName(MACHINES, true, te.getClass().getClassLoader());
                Class<?> connector = Class.forName(PIPE_CONNECTOR, true, te.getClass().getClassLoader());
                Method connects = connector.getMethod("canConnectToPipeOnSide", registry, ForgeDirection.class);
                Method fill = connector.getMethod("fill", ForgeDirection.class, FluidStack.class, boolean.class);
                Set<Fluid> given = new HashSet<>();
                for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
                    BlockPos p = at.offset(dir.offsetX, dir.offsetY, dir.offsetZ);
                    if (!level.getBlockState(p).isAir()) continue; // the coil, a bevel gear, a heater
                    pipes:
                    for (String kind : new String[] {"FUELLINE", "PIPE"}) {
                        Object machine = registry.getMethod("valueOf", String.class).invoke(null, kind);
                        if (!(Boolean) connects.invoke(te, machine, dir)) continue;
                        for (Fluid f : FluidRegistry.getRegisteredFluids().values()) {
                            if (given.contains(f) || (Integer) fill.invoke(te, dir, new FluidStack(f, 1000), false) <= 0) continue;
                            // pipes and fuel lines are one block with different metadata: clear the spot, or the old line's tile stays
                            level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                            place(te, p, registry.getMethod("getBlock").invoke(machine), (Integer) registry.getMethod("getBlockMetadata").invoke(machine));
                            Object pipe = tileAt(te, p);
                            if (pipe == null || !(Boolean) pipe.getClass().getMethod("isValidFluid", Fluid.class).invoke(pipe, f)) {
                                level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                                continue;
                            }
                            given.add(f);
                            st.pipes.add(new Object[] {p, f});
                            break pipes;
                        }
                    }
                }
            }
            StringBuilder names = new StringBuilder();
            for (Object[] e : st.pipes) {
                Object pipe = tileAt(te, (BlockPos) e[0]);
                if (pipe == null) continue;
                int lvl = ((Number) pipe.getClass().getMethod("getFluidLevel").invoke(pipe)).intValue();
                if (lvl < 500) pipe.getClass().getMethod("addFluid", Fluid.class, int.class).invoke(pipe, e[1], 1000);
                names.append(names.length() == 0 ? "" : ", ").append(((Fluid) e[1]).getName());
            }
            return names.length() == 0 ? null : "fluid by pipe: " + names;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static boolean implementsName(Class<?> c, String name) {
        for (; c != null; c = c.getSuperclass()) {
            for (Class<?> i : c.getInterfaces()) {
                if (i.getName().equals(name) || implementsName(i, name)) return true;
            }
        }
        return false;
    }

    private static Object world(Object te) throws ReflectiveOperationException {
        return te.getClass().getMethod("getWorldObj").invoke(te);
    }

    private static Object tileAt(Object te, BlockPos p) throws ReflectiveOperationException {
        Object world = world(te);
        return world.getClass().getMethod("getTileEntity", int.class, int.class, int.class).invoke(world, p.getX(), p.getY(), p.getZ());
    }

    private static void place(Object te, BlockPos p, Object block, int meta) throws ReflectiveOperationException {
        Object world = world(te);
        for (Method mm : world.getClass().getMethods()) {
            if (mm.getName().equals("setBlock") && mm.getParameterCount() == 6 && mm.getParameterTypes()[3].isInstance(block)) {
                mm.invoke(world, p.getX(), p.getY(), p.getZ(), block, meta, 3);
                return;
            }
        }
    }

    private static Field field(Object o, String name) throws NoSuchFieldException {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // superclass
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Object fieldValue(Object o, String name) {
        try {
            return field(o, name).get(o);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
