package org.kylebeep.legacyconnector.mixin;

import java.util.Collection;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import org.kylebeep.legacyconnector.core.ModBaseValues;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The attributes an entity has, for {@link ModBaseValues}. */
@Mixin(AttributeMap.class)
public abstract class AttributeMapModBaseMixin implements ModBaseValues.Instances {
    @Shadow
    @Final
    private Map<Holder<Attribute>, AttributeInstance> attributes;

    @Override
    public Collection<AttributeInstance> legacyconnector$instances() {
        return attributes.values();
    }
}
