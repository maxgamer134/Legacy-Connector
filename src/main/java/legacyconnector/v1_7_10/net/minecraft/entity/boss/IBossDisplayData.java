package legacyconnector.v1_7_10.net.minecraft.entity.boss;

import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;

/** An entity whose health the boss bar shows. */
public interface IBossDisplayData {
    float getMaxHealth();

    float getHealth();

    /** The health the bar shows. Up to 1.5.2 a boss had a method of its own for it (getBossHealth, 1.4.7's getDragonHealth), which a mod's boss answers here. */
    default float mcc$bossHealth() {
        return getHealth();
    }

    /** The boss bar's title (every entity has it). */
    IChatComponent getFormattedCommandSenderName();

    /** The SRG name of {@link #getFormattedCommandSenderName}. */
    default IChatComponent func_145748_c_() {
        return getFormattedCommandSenderName();
    }
}
