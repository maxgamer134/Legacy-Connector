package legacyconnector.v1_12_2.net.minecraftforge.common;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;

/**
 * Armor that decides how much damage it absorbs ({@link ArmorProperties}) and how it is damaged. The damage pipeline that asks it
 * belongs to the living-entity bridge.
 */
public interface ISpecialArmor {
    ArmorProperties getProperties(EntityLivingBase player, ItemStack armor, DamageSource source, double damage, int slot);

    int getArmorDisplay(EntityPlayer player, ItemStack armor, int slot);

    void damageArmor(EntityLivingBase entity, ItemStack stack, DamageSource source, int damage, int slot);

    default boolean handleUnblockableDamage(EntityLivingBase entity, ItemStack armor, DamageSource source, double damage, int slot) {
        return false;
    }

    class ArmorProperties implements Comparable<ArmorProperties> {
        public int Priority = 0;
        public int AbsorbMax = Integer.MAX_VALUE;
        public double AbsorbRatio = 0;
        public double Armor = 0;
        public double Toughness = 0;
        public int Slot = 0;

        public ArmorProperties(int priority, double ratio, int max) {
            this.Priority = priority;
            this.AbsorbRatio = ratio;
            this.Armor = 0;
            this.Toughness = 0;
            this.AbsorbMax = max;
        }

        @Override
        public int compareTo(ArmorProperties o) {
            if (o.Priority != Priority) return o.Priority - Priority;
            double left = (AbsorbRatio == 0 ? 0 : AbsorbMax * 100.0D / AbsorbRatio);
            double right = (o.AbsorbRatio == 0 ? 0 : o.AbsorbMax * 100.0D / o.AbsorbRatio);
            return (int) (left - right);
        }

        @Override
        public String toString() {
            return String.format("%d, %d, %f, %d", Priority, AbsorbMax, AbsorbRatio, AbsorbRatio == 0 ? 0 : (int) (AbsorbMax * 100.0D / AbsorbRatio));
        }

        /**
         * Forge's damage pipeline for armour: every special piece absorbs its share of {@code damage} and is damaged by what it took, then every
         * {@code ItemArmor} of the list, special or not, wears by a quarter of what is left, and the armour and toughness formula reduces the rest. That
         * formula counts the entity's own armour value, which holds the plain pieces' points, and what the special pieces add to it.
         */
        public static float applyArmor(EntityLivingBase entity, legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> inventory, DamageSource source,
                double damage) {
            // a hit of the game: the modern armour step takes the share of the entity's own armour, so only the special pieces' is taken here
            var hit = org.kylebeep.legacyconnector.v1_12_2.bridge.ArmorBridge1122.takeHit(entity);
            // the game's own armour step for a player whose pieces are plain armour (mods' mixins hook the formula at the end)
            boolean step = hit == null && org.kylebeep.legacyconnector.v1_12_2.entity.LivingSteps1122.takeArmour(entity) != null;
            boolean counts = step || !source.isUnblockable();
            double ownArmor = counts ? org.kylebeep.legacyconnector.v1_12_2.entity.LivingSteps1122.armour(entity) : 0;
            double ownToughness = counts ? org.kylebeep.legacyconnector.v1_12_2.entity.LivingSteps1122.toughness(entity) : 0;
            double totalArmor = 0;
            double totalToughness = 0;
            java.util.ArrayList<ArmorProperties> dmgVals = new java.util.ArrayList<>();
            for (int x = 0; x < inventory.size(); x++) {
                ItemStack stack = inventory.get(x);
                if (stack.isEmpty()) continue;
                ArmorProperties prop = null;
                if (stack.getItem() instanceof ISpecialArmor armor) {
                    // damage that armour does not stop (drowning, hunger, magic) reaches the piece only when it says it handles it; the
                    // method is 1.12's, so a jar of an older version is asked for its properties as before
                    if (!source.isUnblockable() || !org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(stack.getItem().getClass()).isEmpty()
                            || armor.handleUnblockableDamage(entity, stack, source, damage, x)) {
                        prop = armor.getProperties(entity, stack, source, damage, x).copy();
                        totalArmor += prop.Armor;
                        totalToughness += prop.Toughness;
                    }
                } else if (stack.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemArmor armor && !source.isUnblockable()) {
                    prop = new ArmorProperties(0, 0, Integer.MAX_VALUE);
                    prop.Armor = armor.damageReduceAmount;
                    prop.Toughness = armor.toughness;
                }
                if (prop != null) {
                    prop.Slot = x;
                    dmgVals.add(prop);
                }
            }
            if (!dmgVals.isEmpty()) {
                ArmorProperties[] props = dmgVals.toArray(new ArmorProperties[0]);
                standardizeList(props, damage);
                int level = props[0].Priority;
                double ratio = 0;
                for (ArmorProperties prop : props) {
                    if (level != prop.Priority) {
                        damage -= (damage * ratio);
                        ratio = 0;
                        level = prop.Priority;
                    }
                    ratio += prop.AbsorbRatio;
                    double absorb = damage * prop.AbsorbRatio;
                    if (absorb > 0) {
                        ItemStack stack = inventory.get(prop.Slot);
                        int itemDamage = (int) Math.max(1, absorb);
                        if (stack.getItem() instanceof ISpecialArmor armor) armor.damageArmor(entity, stack, source, itemDamage, prop.Slot);
                        else stack.damageItem(itemDamage, entity);
                        if (stack.isEmpty()) inventory.set(prop.Slot, ItemStack.EMPTY);
                    }
                }
                damage -= (damage * ratio);
            }
            if (damage > 0 && (ownArmor + totalArmor > 0 || ownToughness + totalToughness > 0)) {
                int wear = (int) Math.max(1.0D, damage / 4.0D);
                // what is not special armour wears after the hit, as without any
                if (hit != null) hit.wear = wear;
                if (hit == null || entity instanceof EntityPlayer) {
                    for (int i = 0; i < inventory.size(); i++) {
                        ItemStack stack = inventory.get(i);
                        if (!(stack.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemArmor)
                                || !wearsAtTheEnd(org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(stack.getItem().getClass()))) continue;
                        stack.damageItem(wear, entity);
                        if (stack.getCount() == 0) inventory.set(i, ItemStack.EMPTY);
                    }
                }
            }
            if (hit == null) {
                totalArmor += ownArmor;
                totalToughness += ownToughness;
            }
            return legacyconnector.v1_12_2.net.minecraft.util.CombatRules.getDamageAfterAbsorb((float) damage, (float) totalArmor, (float) totalToughness);
        }

        /** Forge has worn all armour at the end since 1.11; before, a piece was only damaged by the share it absorbed. {@code version} is empty for 1.12.2. */
        private static boolean wearsAtTheEnd(String version) {
            return !version.startsWith("1.8") && !version.startsWith("1.9") && !version.startsWith("1.10");
        }

        /** Sorts the pieces by priority and scales each priority group so its ratios sum to at most 1 and no piece absorbs more than its maximum. */
        private static void standardizeList(ArmorProperties[] armor, double damage) {
            java.util.Arrays.sort(armor);
            int start = 0;
            while (start < armor.length) {
                int end = start;
                while (end + 1 < armor.length && armor[end + 1].Priority == armor[start].Priority) end++;
                double total = 0;
                for (int y = start; y <= end; y++) total += armor[y].AbsorbRatio;
                for (int y = start; y <= end; y++) {
                    if (total > 1) armor[y].AbsorbRatio = armor[y].AbsorbRatio / total;
                    if (damage > 0 && damage * armor[y].AbsorbRatio > armor[y].AbsorbMax) armor[y].AbsorbRatio = armor[y].AbsorbMax / damage;
                }
                // what this group absorbs is no longer there for the next one
                double group = 0;
                for (int y = start; y <= end; y++) group += armor[y].AbsorbRatio;
                damage -= damage * group;
                start = end + 1;
            }
        }

        public ArmorProperties copy() {
            ArmorProperties copy = new ArmorProperties(Priority, AbsorbRatio, AbsorbMax);
            copy.Armor = Armor;
            copy.Toughness = Toughness;
            copy.Slot = Slot;
            return copy;
        }
    }
}
