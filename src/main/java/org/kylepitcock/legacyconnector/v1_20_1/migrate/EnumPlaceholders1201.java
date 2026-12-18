package org.kylepitcock.legacyconnector.v1_20_1.migrate;

/**
 * Placeholder constructor arguments for enum constants the loader declares to NeoForge's enum extender ({@code EnumExtensions1201}) where a constant
 * in the declaration file cannot stand: the enum's constructor refuses null. The declaration names one of these methods
 * ({@code {"class": ..., "method": ...}}); NeoForge calls it with the parameter index and type while the enum class initialises. The mod's own values
 * replace the placeholders when its {@code create} call runs ({@link EnumBind}).
 */
public final class EnumPlaceholders1201 {
    private EnumPlaceholders1201() {}

    /**
     * {@code HumanoidModel.ArmPose(boolean twoHanded, IArmPoseTransformer transformer)}: NeoForge's constructor requires a transformer, so the placeholder
     * one does nothing (the arm keeps the pose the model gave it).
     */
    public static Object armPose(int index, Class<?> type) {
        if (index == 0) return Boolean.FALSE;
        if (index == 1) return noArmPose();
        throw new IllegalArgumentException("ArmPose has no constructor parameter " + index + " (" + type + ")");
    }

    private static net.neoforged.neoforge.client.IArmPoseTransformer noArmPose() {
        return (model, entity, arm) -> {};
    }
}
