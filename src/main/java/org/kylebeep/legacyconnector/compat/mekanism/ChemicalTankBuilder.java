package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.chemical.BasicChemicalTank;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.attribute.ChemicalAttributeValidator;
import mekanism.api.functions.ConstantPredicates;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Mekanism 10.4's {@code ChemicalTankBuilder} (1.20.1): one builder for each kind of chemical, whose tanks take that kind only. 10.7 has one tank for all
 * of them ({@link BasicChemicalTank}), which these are. A mod also extends the four tank classes.
 */
public final class ChemicalTankBuilder {
    public static final ChemicalTankBuilder GAS = new ChemicalTankBuilder(BasicGasTank::new);
    public static final ChemicalTankBuilder INFUSION = new ChemicalTankBuilder(BasicInfusionTank::new);
    public static final ChemicalTankBuilder PIGMENT = new ChemicalTankBuilder(BasicPigmentTank::new);
    public static final ChemicalTankBuilder SLURRY = new ChemicalTankBuilder(BasicSlurryTank::new);

    public final Predicate<Chemical> alwaysTrue = ConstantPredicates.alwaysTrue();
    public final Predicate<Chemical> alwaysFalse = ConstantPredicates.alwaysFalse();
    public final BiPredicate<Chemical, AutomationType> alwaysTrueBi = ConstantPredicates.alwaysTrueBi();
    public final BiPredicate<Chemical, AutomationType> internalOnly = ConstantPredicates.internalOnly();
    public final BiPredicate<Chemical, AutomationType> notExternal = ConstantPredicates.notExternal();

    private final BasicTankCreator creator;

    private ChemicalTankBuilder(BasicTankCreator creator) {
        this.creator = creator;
    }

    public IChemicalTank createDummy(long capacity) {
        return createAllValid(capacity, null);
    }

    public IChemicalTank create(long capacity, IContentsListener listener) {
        return createWithValidator(capacity, null, listener);
    }

    public IChemicalTank createWithValidator(long capacity, ChemicalAttributeValidator attributeValidator, IContentsListener listener) {
        return make(capacity, alwaysTrueBi, alwaysTrueBi, alwaysTrue, attributeValidator, listener);
    }

    public IChemicalTank createAllValid(long capacity, IContentsListener listener) {
        return createWithValidator(capacity, ChemicalAttributeValidator.ALWAYS_ALLOW, listener);
    }

    public IChemicalTank create(long capacity, Predicate<Chemical> canExtract, Predicate<Chemical> canInsert, IContentsListener listener) {
        return create(capacity, canExtract, canInsert, alwaysTrue, listener);
    }

    public IChemicalTank create(long capacity, Predicate<Chemical> validator, IContentsListener listener) {
        return make(capacity, alwaysTrueBi, alwaysTrueBi, validator, null, listener);
    }

    public IChemicalTank input(long capacity, Predicate<Chemical> validator, IContentsListener listener) {
        return make(capacity, notExternal, alwaysTrueBi, validator, null, listener);
    }

    public IChemicalTank input(long capacity, Predicate<Chemical> canInsert, Predicate<Chemical> validator, IContentsListener listener) {
        Objects.requireNonNull(canInsert, "Insertion validity check cannot be null");
        return make(capacity, notExternal, (chemical, automation) -> canInsert.test(chemical), validator, null, listener);
    }

    public IChemicalTank output(long capacity, IContentsListener listener) {
        return make(capacity, alwaysTrueBi, internalOnly, alwaysTrue, ChemicalAttributeValidator.ALWAYS_ALLOW, listener);
    }

    public IChemicalTank create(long capacity, Predicate<Chemical> canExtract, Predicate<Chemical> canInsert, Predicate<Chemical> validator, IContentsListener listener) {
        return create(capacity, canExtract, canInsert, validator, null, listener);
    }

    public IChemicalTank create(long capacity, BiPredicate<Chemical, AutomationType> canExtract, BiPredicate<Chemical, AutomationType> canInsert,
            Predicate<Chemical> validator, IContentsListener listener) {
        return create(capacity, canExtract, canInsert, validator, null, listener);
    }

    public IChemicalTank create(long capacity, Predicate<Chemical> canExtract, Predicate<Chemical> canInsert, Predicate<Chemical> validator,
            ChemicalAttributeValidator attributeValidator, IContentsListener listener) {
        Objects.requireNonNull(canExtract, "Extraction validity check cannot be null");
        Objects.requireNonNull(canInsert, "Insertion validity check cannot be null");
        return make(capacity, (chemical, automation) -> automation == AutomationType.MANUAL || canExtract.test(chemical),
                (chemical, automation) -> canInsert.test(chemical), validator, attributeValidator, listener);
    }

    public IChemicalTank create(long capacity, BiPredicate<Chemical, AutomationType> canExtract, BiPredicate<Chemical, AutomationType> canInsert,
            Predicate<Chemical> validator, ChemicalAttributeValidator attributeValidator, IContentsListener listener) {
        return make(capacity, canExtract, canInsert, validator, attributeValidator, listener);
    }

    private IChemicalTank make(long capacity, BiPredicate<Chemical, AutomationType> canExtract, BiPredicate<Chemical, AutomationType> canInsert,
            Predicate<Chemical> validator, ChemicalAttributeValidator attributeValidator, IContentsListener listener) {
        if (capacity < 0) throw new IllegalArgumentException("Capacity must be at least zero");
        Objects.requireNonNull(canExtract, "Extraction validity check cannot be null");
        Objects.requireNonNull(canInsert, "Insertion validity check cannot be null");
        Objects.requireNonNull(validator, "Chemical validity check cannot be null");
        return creator.create(capacity, canExtract, canInsert, validator, attributeValidator, listener);
    }

    @FunctionalInterface
    private interface BasicTankCreator {
        IChemicalTank create(long capacity, BiPredicate<Chemical, AutomationType> canExtract, BiPredicate<Chemical, AutomationType> canInsert,
                Predicate<Chemical> validator, ChemicalAttributeValidator attributeValidator, IContentsListener listener);
    }

    /** A tank of one kind, saved as 10.4's was: {@code stored} with the chemical under the kind's name and the amount. */
    abstract static class KindTank extends BasicChemicalTank {
        KindTank(ChemicalKind kind, long capacity, BiPredicate<Chemical, AutomationType> canExtract, BiPredicate<Chemical, AutomationType> canInsert,
                Predicate<Chemical> validator, ChemicalAttributeValidator attributeValidator, IContentsListener listener) {
            super(capacity, canExtract, canInsert, chemical -> ChemicalKind.of(chemical) == kind && validator.test(chemical),
                    attributeValidator == null ? ChemicalAttributeValidator.DEFAULT : attributeValidator, listener);
        }

        public int getTanks() {
            return 1;
        }

        public long getTankCapacity(int tank) {
            return tank == 0 ? getCapacity() : 0;
        }

        public CompoundTag serializeNBT() {
            return TankNbt.write(this);
        }

        public void deserializeNBT(CompoundTag nbt) {
            TankNbt.read(this, nbt);
        }

        public void deserializeNBT(Tag nbt) {
            deserializeNBT((CompoundTag) nbt);
        }
    }

    public static class BasicGasTank extends KindTank implements IGasHandler {
        protected BasicGasTank(long capacity, BiPredicate<Chemical, AutomationType> canExtract, BiPredicate<Chemical, AutomationType> canInsert,
                Predicate<Chemical> validator, ChemicalAttributeValidator attributeValidator, IContentsListener listener) {
            super(ChemicalKind.GAS, capacity, canExtract, canInsert, validator, attributeValidator, listener);
        }
    }

    public static class BasicInfusionTank extends KindTank implements IInfusionHandler {
        protected BasicInfusionTank(long capacity, BiPredicate<Chemical, AutomationType> canExtract, BiPredicate<Chemical, AutomationType> canInsert,
                Predicate<Chemical> validator, ChemicalAttributeValidator attributeValidator, IContentsListener listener) {
            super(ChemicalKind.INFUSION, capacity, canExtract, canInsert, validator, attributeValidator, listener);
        }
    }

    public static class BasicPigmentTank extends KindTank implements IPigmentHandler {
        protected BasicPigmentTank(long capacity, BiPredicate<Chemical, AutomationType> canExtract, BiPredicate<Chemical, AutomationType> canInsert,
                Predicate<Chemical> validator, ChemicalAttributeValidator attributeValidator, IContentsListener listener) {
            super(ChemicalKind.PIGMENT, capacity, canExtract, canInsert, validator, attributeValidator, listener);
        }
    }

    public static class BasicSlurryTank extends KindTank implements ISlurryHandler {
        protected BasicSlurryTank(long capacity, BiPredicate<Chemical, AutomationType> canExtract, BiPredicate<Chemical, AutomationType> canInsert,
                Predicate<Chemical> validator, ChemicalAttributeValidator attributeValidator, IContentsListener listener) {
            super(ChemicalKind.SLURRY, capacity, canExtract, canInsert, validator, attributeValidator, listener);
        }
    }
}
