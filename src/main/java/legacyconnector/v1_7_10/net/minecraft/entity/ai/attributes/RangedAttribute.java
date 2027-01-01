package legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes;

public class RangedAttribute extends BaseAttribute {
    private final double minimumValue;
    private final double maximumValue;
    private String description;

    private double mcc$carriedMin, mcc$carriedMax;

    /** Gives the modern attribute the limits a mod has written into this one since it was made. */
    public final void mcc$carryLimits() {
        if (minimumValue == mcc$carriedMin && maximumValue == mcc$carriedMax) return;
        org.kylebeep.legacyconnector.core.host.AttributeLimits.carry(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.mcc$modern(this), minimumValue != mcc$carriedMin, minimumValue,
                maximumValue != mcc$carriedMax, maximumValue);
        mcc$carriedMin = minimumValue;
        mcc$carriedMax = maximumValue;
    }

    public RangedAttribute(String name, double defaultValue, double min, double max) {
        super(name, defaultValue);
        this.minimumValue = min;
        this.maximumValue = max;
        this.mcc$carriedMin = min;
        this.mcc$carriedMax = max;
        if (min > max) throw new IllegalArgumentException("Minimum value cannot be bigger than maximum value!");
        if (defaultValue < min) throw new IllegalArgumentException("Default value cannot be lower than minimum value!");
        if (defaultValue > max) throw new IllegalArgumentException("Default value cannot be bigger than maximum value!");
    }

    public RangedAttribute setDescription(String description) {
        this.description = description;
        return this;
    }

    public String getDescription() {
        return description;
    }

    @Override
    public double clampValue(double value) {
        return value < minimumValue ? minimumValue : value > maximumValue ? maximumValue : value;
    }
}
