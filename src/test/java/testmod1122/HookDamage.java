package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EntityDamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;

/** Damage sources of a "mod": one names deaths itself, one inherits that, one only names its type. */
public final class HookDamage {
    private HookDamage() {}

    public static class OwnWords extends DamageSource {
        public OwnWords() {
            super("ownWords");
        }

        @Override
        public ITextComponent getDeathMessage(EntityLivingBase victim) {
            return new TextComponentString("was unmade");
        }
    }

    public static class InheritedWords extends OwnWords {
    }

    public static class TypeOnly extends EntityDamageSource {
        public TypeOnly() {
            super("typeOnly", null);
        }
    }
}
