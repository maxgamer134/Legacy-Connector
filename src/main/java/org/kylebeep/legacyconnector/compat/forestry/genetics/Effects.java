package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.api.apiculture.genetics.IBeeEffect;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeEffect;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeGenome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousing;
import legacyconnector.v1_7_10.forestry.api.genetics.IEffectData;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleBeeEffectBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IEffectDataBase;
import org.kylebeep.legacyconnector.compat.forestry.housing.Housings;

/** Bee effects across the two APIs: legacy aliases of modern effects, modern effects running a legacy mod's effect, and effect storage. */
public final class Effects {
    private Effects() {}

    /** The legacy face of a modern effect ({@code forestry.effectAggressive}): runs the modern effect on a modern view of the housing. */
    public static final class Alias extends IAlleleBeeEffectBase {
        final String uid;
        final Identifier modern;

        Alias(String uid, Identifier modern) {
            this.uid = uid;
            this.modern = modern;
        }

        IBeeEffect effect() {
            var t = ModernGenomes.type();
            try {
                return t == null ? null : t.getBeeEffect(modern);
            } catch (RuntimeException e) {
                return null;
            }
        }

        public Identifier modernId() {
            return modern;
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { IBeeEffect e = effect(); return e == null || e.isDominant(); }
        @Override public String getUnlocalizedName() { return "for.effect." + modern.getPath().replace("bee_effect_", ""); }

        @Override
        public String getName() {
            String n = modern.getPath().replace("bee_effect_", "");
            return LegacyAlleles.name(getUnlocalizedName(), LegacyAlleles.capitalize(n.replace('_', ' ')));
        }

        @Override public boolean isCombinable() { IBeeEffect e = effect(); return e != null && e.isCombinable(); }

        @Override
        public IEffectData validateStorage(IEffectData data) {
            return data instanceof Data ? data : new Data(2, 2, 0);
        }

        @Override
        public IEffectData doEffect(IBeeGenome genome, IEffectData data, IBeeHousing housing) {
            IBeeEffect e = effect();
            if (e == null || housing == null) return data;
            Data d = data instanceof Data x ? x : new Data(2, 2, 0);
            e.doEffect(ModernGenomes.toModernGenome(genome), d.modern(), Housings.modern(housing));
            return d;
        }

        @Override
        public IEffectData doFX(IBeeGenome genome, IEffectData data, IBeeHousing housing) {
            IBeeEffect e = effect();
            if (e == null || housing == null) return data;
            Data d = data instanceof Data x ? x : new Data(2, 2, 0);
            e.doFX(ModernGenomes.toModernGenome(genome), d.modern(), Housings.modern(housing));
            return d;
        }

        @Override public String toString() { return uid; }
    }

    /** A legacy mod's effect allele as a modern effect: modern Forestry's logic calls the legacy mod's own doEffect/doFX. */
    public static final class Modern implements IBeeEffect {
        final IAlleleBeeEffect legacy;

        public Modern(IAlleleBeeEffect legacy) {
            this.legacy = legacy;
        }

        @Override public boolean isDominant() { return legacy.isDominant(); }
        @Override public boolean isCombinable() { return legacy.isCombinable(); }

        @Override
        public forestry.api.core.genetics.IEffectData validateStorage(forestry.api.core.genetics.IEffectData storage) {
            IEffectData mine = storage instanceof ModernView v ? v.data : null;
            IEffectData valid = legacy.validateStorage(mine);
            return valid == null ? storage : view(valid);
        }

        @Override
        public forestry.api.core.genetics.IEffectData doEffect(forestry.api.core.genetics.IGenome genome, forestry.api.core.genetics.IEffectData storage,
                forestry.api.apiculture.IBeeHousing housing) {
            IEffectData mine = legacy.validateStorage(storage instanceof ModernView v ? v.data : null);
            IEffectData out = legacy.doEffect(ModernGenomes.toLegacyGenome(genome), mine, Housings.legacy(housing));
            return out == null ? storage : view(out);
        }

        @Override
        public forestry.api.core.genetics.IEffectData doFX(forestry.api.core.genetics.IGenome genome, forestry.api.core.genetics.IEffectData storage,
                forestry.api.apiculture.IBeeHousing housing) {
            IEffectData mine = legacy.validateStorage(storage instanceof ModernView v ? v.data : null);
            IEffectData out = legacy.doFX(ModernGenomes.toLegacyGenome(genome), mine, Housings.legacy(housing));
            return out == null ? storage : view(out);
        }
    }

    static forestry.api.core.genetics.IEffectData view(IEffectData d) {
        return d instanceof Data x ? x.modern() : new ModernView(d);
    }

    /** Forestry 4.x's EffectData: int, float and boolean slots, kept between calls by the housing. */
    public static final class Data extends IEffectDataBase {
        final int[] ints;
        final float[] floats;
        final boolean[] bools;
        private ModernView modern;

        public Data(int intCount, int boolCount, int floatCount) {
            ints = new int[Math.max(intCount, 0)];
            bools = new boolean[Math.max(boolCount, 0)];
            floats = new float[Math.max(floatCount, 0)];
        }

        ModernView modern() {
            if (modern == null) modern = new ModernView(this);
            return modern;
        }

        @Override public void setInteger(int i, int v) { if (i >= 0 && i < ints.length) ints[i] = v; }
        @Override public void setFloat(int i, float v) { if (i >= 0 && i < floats.length) floats[i] = v; }
        @Override public void setBoolean(int i, boolean v) { if (i >= 0 && i < bools.length) bools[i] = v; }
        @Override public int getInteger(int i) { return i >= 0 && i < ints.length ? ints[i] : 0; }
        @Override public float getFloat(int i) { return i >= 0 && i < floats.length ? floats[i] : 0; }
        @Override public boolean getBoolean(int i) { return i >= 0 && i < bools.length && bools[i]; }

        @Override
        public void writeToNBT(NBTTagCompound nbt) {
            for (int i = 0; i < ints.length; i++) nbt.setInteger("I" + i, ints[i]);
            for (int i = 0; i < floats.length; i++) nbt.setFloat("F" + i, floats[i]);
            for (int i = 0; i < bools.length; i++) nbt.setBoolean("B" + i, bools[i]);
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            for (int i = 0; i < ints.length; i++) ints[i] = nbt.getInteger("I" + i);
            for (int i = 0; i < floats.length; i++) floats[i] = nbt.getFloat("F" + i);
            for (int i = 0; i < bools.length; i++) bools[i] = nbt.getBoolean("B" + i);
        }
    }

    /** Modern effect storage backed by a legacy one. */
    static final class ModernView implements forestry.api.core.genetics.IEffectData {
        final IEffectData data;

        ModernView(IEffectData data) {
            this.data = data;
        }

        @Override public void setInteger(int i, int v) { data.setInteger(i, v); }
        @Override public void setBoolean(int i, boolean v) { data.setBoolean(i, v); }
        @Override public int getInteger(int i) { return data.getInteger(i); }
        @Override public boolean getBoolean(int i) { return data.getBoolean(i); }

        @Override
        public CompoundTag write(CompoundTag tag, HolderLookup.Provider registries) {
            NBTTagCompound legacy = new NBTTagCompound(tag);
            data.writeToNBT(legacy);
            return tag;
        }

        @Override
        public void read(CompoundTag tag, HolderLookup.Provider registries) {
            data.readFromNBT(new NBTTagCompound(tag));
        }
    }
}
