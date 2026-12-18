package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AbstractAttributeMap;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;

/** Test potions of a "mod": one applies its attribute changes itself, one removes them itself, one only registers them. */
public final class HookPotions {
    private HookPotions() {}

    public abstract static class OwnChanges extends Potion {
        protected OwnChanges() {
            super(false, 0);
        }

        @Override
        public void applyAttributesModifiersToEntity(EntityLivingBase entity, AbstractAttributeMap map, int amplifier) {
        }
    }

    public abstract static class OwnRemoval extends Potion {
        protected OwnRemoval() {
            super(false, 0);
        }

        @Override
        public void removeAttributesModifiersFromEntity(EntityLivingBase entity, AbstractAttributeMap map, int amplifier) {
        }
    }

    public abstract static class Registered extends Potion {
        protected Registered() {
            super(false, 0);
        }
    }
}
