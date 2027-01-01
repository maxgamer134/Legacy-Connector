package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.cofh.api.energy.EnergyStorage;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/** Forestry 4's engine ({@code TileEngine}) without its block: heat, piston and energy store, one {@link #tick} a game tick. */
abstract class EngineCore {
    static final int CAPACITY = 100000, MOST_A_TICK = 2000;

    /** Forestry 4's {@code TemperatureState}: below which share of the most heat each ends, and how fast the piston goes in it. */
    enum Temperature {
        COOL(0.2, 0.03f), WARMED_UP(0.45, 0.04f), OPERATING_TEMPERATURE(0.65, 0.05f), RUNNING_HOT(0.85, 0.06f), OVERHEATING(1.0, 0.07f), MELTING(Double.MAX_VALUE, 0f);

        final double below;
        final float speed;

        Temperature(double below, float speed) {
            this.below = below;
            this.speed = speed;
        }

        static Temperature of(double heat, double most) {
            double share = heat / most;
            for (Temperature t : values()) if (share < t.below) return t;
            return MELTING;
        }
    }

    /** What stands in front of the engine and takes energy. */
    interface Target {
        int take(int energy, boolean simulate);
    }

    final int maxHeat;
    final EnergyStorage energy = new EnergyStorage(CAPACITY, MOST_A_TICK, MOST_A_TICK);
    int heat;
    float progress;
    boolean forceCooldown;
    /** 0: still, 1 and 2: the two halves of a stroke. */
    int stage;
    float speed;
    boolean active;
    private int idleIn;

    EngineCore(int maxHeat) {
        this.maxHeat = maxHeat;
    }

    /** Loses heat. */
    abstract void dissipate(boolean redstone);

    /** Gains heat. */
    abstract void generate(boolean redstone);

    abstract void burn(boolean redstone);

    final Temperature temperature() {
        return Temperature.of(heat, maxHeat);
    }

    final void addHeat(int more) {
        heat = Math.min(heat + more, maxHeat);
    }

    /** A tick on the server; {@code target} is null without a receiver in front. Says whether players have to be told. */
    final boolean tick(boolean redstone, Target target) {
        boolean wasActive = active;
        boolean tell = false;
        if (temperature() == Temperature.MELTING && heat > 0) forceCooldown = true;
        else if (forceCooldown && heat <= 0) forceCooldown = false;
        float now = temperature().speed;
        if (now != speed) {
            speed = now;
            tell = true;
        }
        if (stage != 0) {
            progress += speed;
            send(target, false);
            if (progress > 0.25 && stage == 1) {
                stage = 2;
            } else if (progress >= 0.5) {
                progress = 0;
                stage = 0;
            }
        } else if (redstone && target != null) {
            if (send(target, true) > 0) {
                stage = 1;
                active = true;
                idleIn = 20;
            } else if (active && --idleIn <= 0) {
                active = false;
            }
        } else {
            active = false;
        }
        dissipate(redstone);
        generate(redstone);
        if (forceCooldown) energy.modifyEnergyStored(-20);
        else burn(redstone);
        return tell || active != wasActive;
    }

    private int send(Target target, boolean simulate) {
        if (target == null) return 0;
        int most = energy.extractEnergy(Integer.MAX_VALUE, true);
        if (most <= 0) return 0;
        int sent = target.take(most, simulate);
        if (!simulate && sent > 0) energy.extractEnergy(sent, false);
        return sent;
    }

    /** A tick on the client, which knows only whether the engine is active and how fast it goes. */
    final void clientTick() {
        if (stage != 0) {
            progress += speed;
            if (progress > 1) {
                stage = 0;
                progress = 0;
            }
        } else if (active) {
            stage = 1;
        }
    }

    void read(NBTTagCompound tag) {
        energy.readFromNBT(tag.getCompoundTag("EnergyManager").getCompoundTag("EnergyStorage"));
        heat = tag.getInteger("EngineHeat");
        progress = tag.getFloat("EngineProgress");
        forceCooldown = tag.getBoolean("ForceCooldown");
    }

    void write(NBTTagCompound tag) {
        NBTTagCompound manager = new NBTTagCompound();
        manager.setTag("EnergyStorage", energy.writeToNBT(new NBTTagCompound()));
        tag.setTag("EnergyManager", manager);
        tag.setInteger("EngineHeat", heat);
        tag.setFloat("EngineProgress", progress);
        tag.setBoolean("ForceCooldown", forceCooldown);
    }
}
