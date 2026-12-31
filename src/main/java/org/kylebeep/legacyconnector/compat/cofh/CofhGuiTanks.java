package org.kylebeep.legacyconnector.compat.cofh;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import net.neoforged.neoforge.fluids.FluidStack;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.FluidBridge;

/**
 * The fluid gauges of a CoFH GUI ({@code cofh.lib.gui.GuiBase} with {@code ElementFluidTank} elements: every Thermal machine, tank and cell). Legacy
 * NEI never looked inside those; JEI wants the ingredient under the mouse to answer uses and recipes, and a screen of this kind lists its
 * gauges as elements with a position, a size and a tank, which this reads by reflection (the classes belong to the mod, not to the layer).
 */
public final class CofhGuiTanks {
    private CofhGuiTanks() {}

    /** A gauge: its rectangle relative to the GUI's corner and what it holds. */
    public record Gauge(int x, int y, int width, int height, FluidStack fluid) {}

    private record Access(Class<?> gui, Class<?> tank, Field elements, Field posX, Field posY, Field sizeX, Field sizeY, Field tankField) {}

    private static final Map<ClassLoader, Object> ACCESS = new ConcurrentHashMap<>();
    private static final Object NONE = new Object();

    private static Access access(Object legacyGui) {
        ClassLoader loader = legacyGui.getClass().getClassLoader();
        if (loader == null) return null;
        Object known = ACCESS.get(loader);
        if (known == null) {
            Object built = NONE;
            // 1.7.10 CoFH Lib (cofh.lib.gui.GuiBase) and 1.12.2 CoFH Core (cofh.core.gui.GuiContainerCore) name the same classes differently
            for (String[] names : new String[][] {{"cofh.lib.gui.GuiBase", "cofh.lib.gui.element"}, {"cofh.core.gui.GuiContainerCore", "cofh.core.gui.element"}}) {
                try {
                    Class<?> gui = Class.forName(names[0], false, loader);
                    Class<?> base = Class.forName(names[1] + ".ElementBase", false, loader);
                    Class<?> tank = Class.forName(names[1] + ".ElementFluidTank", false, loader);
                    built = new Access(gui, tank, field(gui, "elements"), field(base, "posX"), field(base, "posY"), field(base, "sizeX"), field(base, "sizeY"),
                            field(tank, "tank"));
                    break;
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    // not this CoFH generation (or a version whose GUI classes are named differently)
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/JEI").debug("No CoFH GUI elements ({}) for {}: {}", names[0], loader, e.toString());
                }
            }
            ACCESS.put(loader, built);
            known = built;
        }
        return known instanceof Access a && a.gui().isInstance(legacyGui) ? a : null;
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                // look in the superclass
            }
        }
        throw new NoSuchFieldException(name);
    }

    /** A gauge as the GUI holds it: its rectangle and the tank's legacy fluid object (not converted). */
    public record RawGauge(int x, int y, int width, int height, Object legacyFluid) {}

    private static final java.util.Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /** The gauges of this screen that hold a fluid (empty ones answer nothing). */
    public static List<Gauge> gauges(GuiContainer gui) {
        List<Gauge> out = new ArrayList<>();
        for (RawGauge raw : rawGauges(gui)) {
            if (!(raw.legacyFluid() instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack legacy) || legacy.getFluid() == null) continue;
            FluidStack modern = FluidBridge.toModern(legacy);
            if (modern == null || modern.isEmpty()) continue;
            out.add(new Gauge(raw.x(), raw.y(), raw.width(), raw.height(), modern));
        }
        return out;
    }

    /** The gauges of a 1.12.2 screen that hold a fluid, as modern stacks (the tag of a potion fluid comes along). */
    public static List<Gauge> gauges1122(legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer gui) {
        List<Gauge> out = new ArrayList<>();
        for (RawGauge raw : rawGauges(gui)) {
            if (!(raw.legacyFluid() instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack legacy) || legacy.getFluid() == null) continue;
            FluidStack modern = org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.toModern(legacy);
            if (modern == null || modern.isEmpty()) continue;
            out.add(new Gauge(raw.x(), raw.y(), raw.width(), raw.height(), modern));
        }
        return out;
    }

    /** The fluid gauges of a CoFH GUI object with the fluid their tank holds now; not tied to the shim's types so that it can be tested. */
    public static List<RawGauge> rawGauges(Object gui) {
        List<RawGauge> out = new ArrayList<>();
        Access a = gui == null ? null : access(gui);
        if (a == null) return out;
        try {
            for (Object element : (Iterable<?>) a.elements().get(gui)) {
                if (!a.tank().isInstance(element)) continue;
                Object tank = a.tankField().get(element);
                if (tank == null) continue;
                var getFluid = Declared.publicMethod(tank.getClass(), "getFluid");
                getFluid.setAccessible(true); // a tank class that is not public (a mod's own inner class) still answers
                Object stack = getFluid.invoke(tank);
                if (stack == null) continue;
                out.add(new RawGauge(a.posX().getInt(element), a.posY().getInt(element), a.sizeX().getInt(element), a.sizeY().getInt(element), stack));
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            if (REPORTED.add(e.toString())) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/JEI").warn("The fluid gauges of {} cannot be read, so they answer no JEI lookups", gui.getClass().getName(), e);
            }
        }
        return out;
    }
}
