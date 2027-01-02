package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;

/**
 * A vanilla enchantment as a 1.12.2 object, with 1.12.2's own rarity, item type, levels, costs and exclusions. Mods ask it for them: an upgrade recipe
 * exists only while the highest level is above the lowest (#717).
 */
public final class VanillaEnchantment1122 extends Enchantment {
    /** Cost of level l: {@code base + (l - 1) * step}; the highest cost is that plus {@code span}, or {@code 51 + 10 * l} for {@link #OPEN}. */
    record Spec(Rarity rarity, EnumEnchantmentType type, int max, int base, int step, int span, boolean treasure, boolean curse) {
        Spec(Rarity rarity, EnumEnchantmentType type, int max, int base, int step, int span) {
            this(rarity, type, max, base, step, span, false, false);
        }
    }

    private static final int OPEN = -1;
    private static final Set<String> PROTECTIONS = Set.of("protection", "fire_protection", "blast_protection", "projectile_protection");
    private static final Set<String> DAMAGES = Set.of("sharpness", "smite", "bane_of_arthropods");
    private static final Set<Set<String>> PAIRS = Set.of(Set.of("silk_touch", "fortune"), Set.of("silk_touch", "looting"), Set.of("silk_touch", "luck_of_the_sea"),
            Set.of("infinity", "mending"), Set.of("depth_strider", "frost_walker"));

    static final Map<String, Spec> SPECS = Map.ofEntries(
            Map.entry("protection", new Spec(Rarity.COMMON, EnumEnchantmentType.ARMOR, 4, 1, 11, 11)),
            Map.entry("fire_protection", new Spec(Rarity.UNCOMMON, EnumEnchantmentType.ARMOR, 4, 10, 8, 8)),
            Map.entry("feather_falling", new Spec(Rarity.UNCOMMON, EnumEnchantmentType.ARMOR_FEET, 4, 5, 6, 6)),
            Map.entry("blast_protection", new Spec(Rarity.RARE, EnumEnchantmentType.ARMOR, 4, 5, 8, 8)),
            Map.entry("projectile_protection", new Spec(Rarity.UNCOMMON, EnumEnchantmentType.ARMOR, 4, 3, 6, 6)),
            Map.entry("respiration", new Spec(Rarity.RARE, EnumEnchantmentType.ARMOR_HEAD, 3, 10, 10, 30)),
            Map.entry("aqua_affinity", new Spec(Rarity.RARE, EnumEnchantmentType.ARMOR_HEAD, 1, 1, 0, 40)),
            Map.entry("thorns", new Spec(Rarity.VERY_RARE, EnumEnchantmentType.ARMOR_CHEST, 3, 10, 20, OPEN)),
            Map.entry("depth_strider", new Spec(Rarity.RARE, EnumEnchantmentType.ARMOR_FEET, 3, 10, 10, 15)),
            Map.entry("frost_walker", new Spec(Rarity.RARE, EnumEnchantmentType.ARMOR_FEET, 2, 10, 10, 15, true, false)),
            Map.entry("binding_curse", new Spec(Rarity.VERY_RARE, EnumEnchantmentType.WEARABLE, 1, 25, 0, 25, true, true)),
            Map.entry("sharpness", new Spec(Rarity.COMMON, EnumEnchantmentType.WEAPON, 5, 1, 11, 20)),
            Map.entry("smite", new Spec(Rarity.UNCOMMON, EnumEnchantmentType.WEAPON, 5, 5, 8, 20)),
            Map.entry("bane_of_arthropods", new Spec(Rarity.UNCOMMON, EnumEnchantmentType.WEAPON, 5, 5, 8, 20)),
            Map.entry("knockback", new Spec(Rarity.UNCOMMON, EnumEnchantmentType.WEAPON, 2, 5, 20, OPEN)),
            Map.entry("fire_aspect", new Spec(Rarity.RARE, EnumEnchantmentType.WEAPON, 2, 10, 20, OPEN)),
            Map.entry("looting", new Spec(Rarity.RARE, EnumEnchantmentType.WEAPON, 3, 15, 9, OPEN)),
            Map.entry("sweeping", new Spec(Rarity.RARE, EnumEnchantmentType.WEAPON, 3, 5, 9, 15)),
            Map.entry("efficiency", new Spec(Rarity.COMMON, EnumEnchantmentType.DIGGER, 5, 1, 10, OPEN)),
            Map.entry("silk_touch", new Spec(Rarity.VERY_RARE, EnumEnchantmentType.DIGGER, 1, 15, 0, OPEN)),
            Map.entry("unbreaking", new Spec(Rarity.UNCOMMON, EnumEnchantmentType.BREAKABLE, 3, 5, 8, OPEN)),
            Map.entry("fortune", new Spec(Rarity.RARE, EnumEnchantmentType.DIGGER, 3, 15, 9, OPEN)),
            Map.entry("power", new Spec(Rarity.COMMON, EnumEnchantmentType.BOW, 5, 1, 10, 15)),
            Map.entry("punch", new Spec(Rarity.RARE, EnumEnchantmentType.BOW, 2, 12, 20, 25)),
            Map.entry("flame", new Spec(Rarity.RARE, EnumEnchantmentType.BOW, 1, 20, 0, 30)),
            Map.entry("infinity", new Spec(Rarity.VERY_RARE, EnumEnchantmentType.BOW, 1, 20, 0, 30)),
            Map.entry("luck_of_the_sea", new Spec(Rarity.RARE, EnumEnchantmentType.FISHING_ROD, 3, 15, 9, OPEN)),
            Map.entry("lure", new Spec(Rarity.RARE, EnumEnchantmentType.FISHING_ROD, 3, 15, 9, OPEN)),
            Map.entry("mending", new Spec(Rarity.RARE, EnumEnchantmentType.BREAKABLE, 1, 25, 25, 50, true, false)),
            Map.entry("vanishing_curse", new Spec(Rarity.VERY_RARE, EnumEnchantmentType.ALL, 1, 25, 0, 25, true, true)));

    /** 1.12.2's own names ({@code getName} puts "enchantment." in front): mods look enchantments up by them and translate them. */
    static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("protection", "protect.all"), Map.entry("fire_protection", "protect.fire"),
            Map.entry("feather_falling", "protect.fall"), Map.entry("blast_protection", "protect.explosion"),
            Map.entry("projectile_protection", "protect.projectile"), Map.entry("respiration", "oxygen"),
            Map.entry("aqua_affinity", "waterWorker"), Map.entry("thorns", "thorns"), Map.entry("depth_strider", "waterWalker"),
            Map.entry("frost_walker", "frostWalker"), Map.entry("binding_curse", "binding_curse"), Map.entry("sharpness", "damage.all"),
            Map.entry("smite", "damage.undead"), Map.entry("bane_of_arthropods", "damage.arthropods"),
            Map.entry("knockback", "knockback"), Map.entry("fire_aspect", "fire"), Map.entry("looting", "lootBonus"),
            Map.entry("sweeping", "sweeping"), Map.entry("efficiency", "digging"), Map.entry("silk_touch", "untouching"),
            Map.entry("unbreaking", "durability"), Map.entry("fortune", "lootBonusDigger"), Map.entry("power", "arrowDamage"),
            Map.entry("punch", "arrowKnockback"), Map.entry("flame", "arrowFire"), Map.entry("infinity", "arrowInfinite"),
            Map.entry("luck_of_the_sea", "lootBonusFishing"), Map.entry("lure", "fishingSpeed"), Map.entry("mending", "mending"),
            Map.entry("vanishing_curse", "vanishing_curse"));

    private final String path;
    private final Spec spec;

    VanillaEnchantment1122(String field) {
        this(field.toLowerCase(java.util.Locale.ROOT), SPECS.getOrDefault(field.toLowerCase(java.util.Locale.ROOT),
                new Spec(Rarity.COMMON, EnumEnchantmentType.ALL, 1, 11, 10, 5)));
    }

    private VanillaEnchantment1122(String path, Spec spec) {
        super(spec.rarity(), spec.type(), slots(path, spec.type()));
        this.path = path;
        this.spec = spec;
        setName(NAMES.getOrDefault(path, path));
    }

    /** Where 1.12.2 looks for the enchantment ({@code getEntityEquipment}): without slots every level asked of an entity is 0. */
    static EntityEquipmentSlot[] slots(String path, EnumEnchantmentType type) {
        if (path.equals("frost_walker")) return new EntityEquipmentSlot[] {EntityEquipmentSlot.FEET};
        if (path.equals("mending") || type == EnumEnchantmentType.ALL) return EntityEquipmentSlot.values();
        if (type == EnumEnchantmentType.WEARABLE || type.name().startsWith("ARMOR")) {
            return new EntityEquipmentSlot[] {EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET};
        }
        return new EntityEquipmentSlot[] {EntityEquipmentSlot.MAINHAND};
    }

    @Override
    public int getMaxLevel() {
        return spec.max();
    }

    @Override
    public int getMinEnchantability(int level) {
        return spec.base() + (level - 1) * spec.step();
    }

    @Override
    public int getMaxEnchantability(int level) {
        return spec.span() == OPEN ? 51 + 10 * level : getMinEnchantability(level) + spec.span();
    }

    @Override
    public boolean isTreasureEnchantment() {
        return spec.treasure();
    }

    @Override
    public boolean isCurse() {
        return spec.curse();
    }

    /** Thorns, when a mod's own attack code asks the enchantments; for the game's own hits 1.21.1's thorns answer. */
    @Override
    public void onUserHurt(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase user, legacyconnector.v1_12_2.net.minecraft.entity.Entity attacker, int level) {
        if (path.equals("thorns")) legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentThorns.mcc$answer(user, attacker, level);
    }

    /** Bane of arthropods slows, when a mod's own attack code asks the enchantments. */
    @Override
    public void onEntityDamaged(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase user, legacyconnector.v1_12_2.net.minecraft.entity.Entity target, int level) {
        if (!path.equals("bane_of_arthropods") || !(target instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase hit)
                || hit.getCreatureAttribute() != legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.ARTHROPOD) return;
        hit.addPotionEffect(new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.SLOWNESS,
                20 + user.getRNG().nextInt(10 * level), 3));
    }

    /** The protection points of a level ({@code EnchantmentProtection}); the game's own damage does not ask a vanilla enchantment here. */
    @Override
    public int calcModifierDamage(int level, DamageSource source) {
        if (source == null || source.canHarmInCreative()) return 0;
        return switch (path) {
            case "protection" -> level;
            case "fire_protection" -> source.isFireDamage() ? level * 2 : 0;
            case "feather_falling" -> source == DamageSource.FALL ? level * 3 : 0;
            case "blast_protection" -> source.isExplosion() ? level * 2 : 0;
            case "projectile_protection" -> source.isProjectile() ? level * 2 : 0;
            default -> 0;
        };
    }

    @Override
    protected boolean canApplyTogether(Enchantment other) {
        if (this == other) return false;
        var name = other.getRegistryName(); // the game's own may be of another class (silk touch, mending)
        return name == null || !"minecraft".equals(name.getNamespace()) || !excludes(path, name.getPath());
    }

    /** 1.12.2's rules among its own enchantments. */
    static boolean excludes(String a, String b) {
        if (a.equals(b)) return true;
        return PROTECTIONS.contains(a) && PROTECTIONS.contains(b) || DAMAGES.contains(a) && DAMAGES.contains(b) || PAIRS.contains(Set.of(a, b));
    }

    @Override
    public boolean canApply(ItemStack stack) {
        var item = stack.getItem();
        if (path.equals("thorns") && item instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemArmor) return true;
        if (DAMAGES.contains(path) && item instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemAxe) return true;
        if (path.equals("efficiency") && item == legacyconnector.v1_12_2.net.minecraft.init.Items.SHEARS) return true;
        return super.canApply(stack);
    }
}
