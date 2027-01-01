package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.List;
import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;

/** 10.7's handler of all chemicals seen as 10.4's handler of one kind, and a 1.20.1 mod's handlers of single kinds seen as 10.7's. */
final class KindViews {
    private KindViews() {}

    /** The {@code kind} side of a handler 10.7 answered: a mod's own handler of that kind itself, null when a mod's object has none. */
    static KindHandler of(ChemicalKind kind, IChemicalHandler all) {
        if (all instanceof Combined c) return c.parts[kind.ordinal()];
        return switch (kind) {
            case GAS -> new Gas(all);
            case INFUSION -> new Infusion(all);
            case PIGMENT -> new Pigment(all);
            case SLURRY -> new Slurry(all);
        };
    }

    /** One handler for 10.7 over the handlers a 1.20.1 object has, by {@link ChemicalKind#ordinal}; null when it has none. */
    static IChemicalHandler combine(KindHandler[] parts) {
        for (KindHandler p : parts) if (p != null) return new Combined(parts);
        return null;
    }

    /**
     * The tanks keep their numbers. One that holds another kind is empty here and takes nothing; an empty tank takes what the machine takes of this kind.
     */
    private abstract static class View implements KindHandler {
        private final ChemicalKind kind;
        private final IChemicalHandler all;

        View(ChemicalKind kind, IChemicalHandler all) {
            this.kind = kind;
            this.all = all;
        }

        private boolean foreign(int tank) {
            return !kind.matches(all.getChemicalInTank(tank));
        }

        @Override
        public int getTanks() {
            return all.getChemicalTanks();
        }

        @Override
        public ChemicalStack getChemicalInTank(int tank) {
            ChemicalStack in = all.getChemicalInTank(tank);
            return kind.matches(in) ? in : ChemicalStack.EMPTY;
        }

        @Override
        public void setChemicalInTank(int tank, ChemicalStack stack) {
            if (kind.matches(stack) && !foreign(tank)) all.setChemicalInTank(tank, stack);
        }

        @Override
        public long getTankCapacity(int tank) {
            return all.getChemicalTankCapacity(tank);
        }

        @Override
        public boolean isValid(int tank, ChemicalStack stack) {
            return kind.matches(stack) && all.isValid(tank, stack);
        }

        @Override
        public ChemicalStack insertChemical(int tank, ChemicalStack stack, Action action) {
            return kind.matches(stack) ? all.insertChemical(tank, stack, action) : stack;
        }

        @Override
        public ChemicalStack insertChemical(ChemicalStack stack, Action action) {
            return kind.matches(stack) ? all.insertChemical(stack, action) : stack;
        }

        @Override
        public ChemicalStack extractChemical(int tank, long amount, Action action) {
            return foreign(tank) ? ChemicalStack.EMPTY : all.extractChemical(tank, amount, action);
        }

        @Override
        public ChemicalStack extractChemical(ChemicalStack stack, Action action) {
            return kind.matches(stack) ? all.extractChemical(stack, action) : ChemicalStack.EMPTY;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof View v && v.kind == kind && v.all.equals(all);
        }

        @Override
        public int hashCode() {
            return 31 * all.hashCode() + kind.ordinal();
        }
    }

    private static final class Gas extends View implements IGasHandler {
        Gas(IChemicalHandler all) {
            super(ChemicalKind.GAS, all);
        }
    }

    private static final class Infusion extends View implements IInfusionHandler {
        Infusion(IChemicalHandler all) {
            super(ChemicalKind.INFUSION, all);
        }
    }

    private static final class Pigment extends View implements IPigmentHandler {
        Pigment(IChemicalHandler all) {
            super(ChemicalKind.PIGMENT, all);
        }
    }

    private static final class Slurry extends View implements ISlurryHandler {
        Slurry(IChemicalHandler all) {
            super(ChemicalKind.SLURRY, all);
        }
    }

    /** The tanks of the parts one after the other; each part only ever sees its own kind. */
    private static final class Combined implements IChemicalHandler {
        final KindHandler[] parts;

        Combined(KindHandler[] parts) {
            this.parts = parts.clone();
        }

        private interface OnTank<R> {
            R run(KindHandler part, int tank, ChemicalKind kind);
        }

        private <R> R at(int tank, R none, OnTank<R> run) {
            int left = tank;
            for (ChemicalKind kind : ChemicalKind.values()) {
                KindHandler part = parts[kind.ordinal()];
                if (part == null || left < 0) continue;
                int tanks = part.getTanks();
                if (left < tanks) return run.run(part, left, kind);
                left -= tanks;
            }
            return none;
        }

        private KindHandler partFor(ChemicalStack stack) {
            return stack.isEmpty() ? null : parts[ChemicalKind.of(stack.getChemical()).ordinal()];
        }

        @Override
        public int getChemicalTanks() {
            int n = 0;
            for (KindHandler p : parts) if (p != null) n += p.getTanks();
            return n;
        }

        @Override
        public ChemicalStack getChemicalInTank(int tank) {
            return at(tank, ChemicalStack.EMPTY, (p, t, k) -> p.getChemicalInTank(t));
        }

        @Override
        public void setChemicalInTank(int tank, ChemicalStack stack) {
            at(tank, null, (p, t, k) -> {
                if (k.matches(stack)) p.setChemicalInTank(t, stack);
                return null;
            });
        }

        @Override
        public long getChemicalTankCapacity(int tank) {
            return at(tank, 0L, (p, t, k) -> p.getTankCapacity(t));
        }

        @Override
        public boolean isValid(int tank, ChemicalStack stack) {
            return at(tank, false, (p, t, k) -> k.matches(stack) && p.isValid(t, stack));
        }

        @Override
        public ChemicalStack insertChemical(int tank, ChemicalStack stack, Action action) {
            return at(tank, stack, (p, t, k) -> k.matches(stack) ? p.insertChemical(t, stack, action) : stack);
        }

        @Override
        public ChemicalStack extractChemical(int tank, long amount, Action action) {
            return at(tank, ChemicalStack.EMPTY, (p, t, k) -> p.extractChemical(t, amount, action));
        }

        // the forms without a tank go to the mod's own ones: it may answer them its own way
        @Override
        public ChemicalStack insertChemical(ChemicalStack stack, Action action) {
            KindHandler part = partFor(stack);
            return part == null ? stack : part.insertChemical(stack, action);
        }

        @Override
        public ChemicalStack extractChemical(long amount, Action action) {
            for (KindHandler p : parts) {
                ChemicalStack out = p == null ? ChemicalStack.EMPTY : p.extractChemical(amount, action);
                if (!out.isEmpty()) return out;
            }
            return ChemicalStack.EMPTY;
        }

        @Override
        public ChemicalStack extractChemical(ChemicalStack stack, Action action) {
            KindHandler part = partFor(stack);
            return part == null ? ChemicalStack.EMPTY : part.extractChemical(stack, action);
        }
    }
}
