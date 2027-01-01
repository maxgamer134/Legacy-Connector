package org.kylebeep.legacyconnector.compat.forestry.machines;

/** Forestry 4's electrical engine: 5 EU make 20 RF a tick, with a redstone signal. */
final class ElectricCore extends EngineCore {
    static final int EU = 5, RF = 20;

    private final EuStore store;
    /** RF made in the last tick. */
    int output;

    ElectricCore(EuStore store) {
        super(3000);
        this.store = store;
    }

    boolean burning() {
        return mayBurn() && store != null && store.canUse(EU);
    }

    private boolean mayBurn() {
        return !forceCooldown;
    }

    @Override
    void dissipate(boolean redstone) {
        if (heat <= 0) return;
        int loss = 0;
        if (!burning() || !redstone) loss++;
        Temperature now = temperature();
        if (now == Temperature.OVERHEATING || now == Temperature.OPERATING_TEMPERATURE) loss++;
        heat -= loss;
    }

    @Override
    void generate(boolean redstone) {
        if (!redstone || !burning()) return;
        addHeat(energy.getEnergyStored() / (double) energy.getMaxEnergyStored() > 0.5 ? 2 : 1);
    }

    @Override
    void burn(boolean redstone) {
        output = 0;
        if (!redstone || store == null || !store.use(EU)) return;
        output = RF;
        energy.modifyEnergyStored(RF);
    }
}
