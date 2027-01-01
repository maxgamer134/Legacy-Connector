package org.kylebeep.legacyconnector.compat.forestry.machines;

import forestry.api.core.circuits.ICircuit;
import forestry.api.core.circuits.ICircuitBoard;
import forestry.api.IForestryApi;
import forestry.api.plugin.ICircuitRegistration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Forestry 4's circuits of the electrical engine, soldered from electron tubes with Forestry CE's soldering iron. Their names and the layout's are the
 * original's, which a saved board holds.
 */
enum EngineCircuit implements ICircuit {
    CHOKE("electric.choke.1", "copper", 1, -2, -10, 2),
    BOOST_1("electric.boost.1", "tin", 2, 7, 20, 2),
    BOOST_2("electric.boost.2", "bronze", 2, 15, 40, 2),
    EFFICIENCY("electric.efficiency.1", "iron", 1, -1, 0, 1);

    private static final String LAYOUT = "forestry.engine.tin";
    private static final ResourceLocation SOCKET = ResourceLocation.fromNamespaceAndPath("legacyconnector", "electric_engine");

    private final String name, tube;
    /** How many of it count on one board: Forestry 4's soldering iron made no board with more, Forestry CE's does not ask. */
    private final int limit;
    final int eu, rf;
    private final int lines;

    EngineCircuit(String name, String tube, int limit, int eu, int rf, int lines) {
        this.name = name;
        this.tube = tube;
        this.limit = limit;
        this.eu = eu;
        this.rf = rf;
        this.lines = lines;
    }

    static void register(ICircuitRegistration circuits) {
        circuits.registerLayout(LAYOUT, SOCKET);
        for (EngineCircuit c : values()) {
            var tube = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("forestry", c.tube + "_electron_tube"));
            tube.ifPresent(item -> circuits.registerCircuit(LAYOUT, new ItemStack(item), c));
        }
    }

    /** The board of an item if it fits the engine, else null. */
    static ICircuitBoard board(ItemStack stack) {
        var manager = IForestryApi.INSTANCE.getCircuitManager();
        if (stack.isEmpty() || !manager.isCircuitBoard(stack)) return null;
        ICircuitBoard board = manager.getCircuitBoard(stack);
        return board != null && SOCKET.equals(board.getSocketType()) ? board : null;
    }

    /** What the circuits of a board change: EU used and RF made a tick. */
    static int[] change(ICircuit... circuits) {
        int eu = 0, rf = 0;
        Map<EngineCircuit, Integer> seen = new EnumMap<>(EngineCircuit.class);
        for (ICircuit circuit : circuits) {
            if (!(circuit instanceof EngineCircuit c) || seen.merge(c, 1, Integer::sum) > c.limit) continue;
            eu += c.eu;
            rf += c.rf;
        }
        return new int[] {eu, rf};
    }

    @Override
    public String getId() {
        return "forestry." + name;
    }

    @Override
    public String getTranslationKey() {
        return "for.circuit." + name;
    }

    @Override
    public boolean isCircuitable(Object tile) {
        return tile instanceof ElectricalEngineTile;
    }

    // the engine adds its board's circuits up itself
    @Override
    public void onInsertion(int slot, Object tile) {}

    @Override
    public void onLoad(int slot, Object tile) {}

    @Override
    public void onRemoval(int slot, Object tile) {}

    @Override
    public void onTick(int slot, Object tile) {}

    /** Forestry CE's texts of these circuits still exist, but with other numbers than Forestry 4.2.16's engine has. */
    @Override
    public void addTooltip(List<Component> tooltip) {
        tooltip.add(Component.translatable(getTranslationKey()).withStyle(ChatFormatting.GRAY));
        for (int i = 1; i <= lines; i++) tooltip.add(Component.literal(" - ").append(Component.translatable("legacyconnector." + getId() + "." + i)).withStyle(ChatFormatting.GRAY));
    }
}
