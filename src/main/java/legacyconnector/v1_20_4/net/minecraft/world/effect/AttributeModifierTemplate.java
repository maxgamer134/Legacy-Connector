package legacyconnector.v1_20_4.net.minecraft.world.effect;

import java.util.UUID;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/** 1.20.2 to 1.20.4's template of a mob effect's modifier, built for an amplifier. */
public interface AttributeModifierTemplate {
    UUID getAttributeModifierId();

    AttributeModifier create(int amplifier);
}
