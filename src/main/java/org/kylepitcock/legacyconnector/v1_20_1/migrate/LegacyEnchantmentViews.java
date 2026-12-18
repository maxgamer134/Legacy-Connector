package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The legacy view of an enchantment that became data in 1.21.1 ({@link LegacyEnchantment#of}), and the questions the 1.21.1 engine asks it.
 *
 * <p>1.20.1 mods mixed into {@code Enchantment} and its subclasses ({@code DamageEnchantment.canEnchant}, {@code ArrowPiercingEnchantment.checkCompatibility},
 * {@code Enchantment.canApplyAtEnchantingTable}): those mixins now apply to the stand-ins. A view has the stand-in class 1.20.1 had for its entry and
 * answers from the entry's data, so it says what 1.21.1 says until a mixin changes a method. The engine's own work points
 * ({@code EnchantmentViews1201Mixin}: anvil, enchanting table, compatibility, level and cost range) ask the view only when its class carries a mixin;
 * otherwise nothing changes.
 *
 * <p>Not carried (1.21.1 decides them from tags and effect components, which no legacy method feeds): {@code isTreasureOnly}, {@code isDiscoverable},
 * {@code isTradeable}, {@code isCurse}, {@code isAllowedOnBooks}, {@code getDamageBonus}, {@code getDamageProtection}, {@code doPostAttack},
 * {@code doPostHurt}. A mixin changing one of these on a vanilla enchantment applies to the view, and legacy callers see it; the game does not.
 * Writes to a view's {@code rarity}, {@code category} or {@code slots} are likewise seen by legacy callers only.
 */
public final class LegacyEnchantmentViews {
    private LegacyEnchantmentViews() {}

    /** Whether the current thread is inside a view's method (its base answers ask the entry, whose work points must answer directly). */
    private static final ThreadLocal<Boolean> ASKING = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<Class<?>, Boolean> MIXED = new ConcurrentHashMap<>();

    /** The stand-in 1.20.1 had for a vanilla enchantment id, or null (any other id: the plain base class). */
    static LegacyEnchantment create(ResourceLocation id) {
        if (id == null || !"minecraft".equals(id.getNamespace())) return null;
        LegacyEnchantment.Rarity r = LegacyEnchantment.Rarity.COMMON;
        EquipmentSlot[] none = new EquipmentSlot[0];
        return switch (id.getPath()) {
            case "protection" -> new LegacyProtectionEnchantment(r, LegacyProtectionEnchantment.Type.ALL, none);
            case "fire_protection" -> new LegacyProtectionEnchantment(r, LegacyProtectionEnchantment.Type.FIRE, none);
            case "feather_falling" -> new LegacyProtectionEnchantment(r, LegacyProtectionEnchantment.Type.FALL, none);
            case "blast_protection" -> new LegacyProtectionEnchantment(r, LegacyProtectionEnchantment.Type.EXPLOSION, none);
            case "projectile_protection" -> new LegacyProtectionEnchantment(r, LegacyProtectionEnchantment.Type.PROJECTILE, none);
            case "respiration" -> new LegacyOxygenEnchantment(r, none);
            case "aqua_affinity" -> new LegacyWaterWorkerEnchantment(r, none);
            case "depth_strider" -> new LegacyWaterWalkerEnchantment(r, none);
            case "binding_curse" -> new LegacyBindingCurseEnchantment(r, none);
            case "vanishing_curse" -> new LegacyVanishingCurseEnchantment(r, none);
            case "soul_speed" -> new LegacySoulSpeedEnchantment(r, none);
            case "swift_sneak" -> new LegacySwiftSneakEnchantment(r, none);
            case "sharpness" -> new LegacyDamageEnchantment(r, 0, none);
            case "smite" -> new LegacyDamageEnchantment(r, 1, none);
            case "bane_of_arthropods" -> new LegacyDamageEnchantment(r, 2, none);
            case "knockback" -> new LegacyKnockbackEnchantment(r, none);
            case "fire_aspect" -> new LegacyFireAspectEnchantment(r, none);
            case "looting" -> new LegacyLootBonusEnchantment(r, LegacyEnchantmentCategory.WEAPON, none);
            case "sweeping_edge", "sweeping" -> new LegacySweepingEdgeEnchantment(r, none);
            case "efficiency" -> new LegacyDiggingEnchantment(r, none);
            case "silk_touch" -> new LegacyUntouchingEnchantment(r, none);
            case "unbreaking" -> new LegacyDigDurabilityEnchantment(r, none);
            case "fortune" -> new LegacyLootBonusEnchantment(r, LegacyEnchantmentCategory.DIGGER, none);
            case "power" -> new LegacyArrowDamageEnchantment(r, none);
            case "punch" -> new LegacyArrowKnockbackEnchantment(r, none);
            case "flame" -> new LegacyArrowFireEnchantment(r, none);
            case "infinity" -> new LegacyArrowInfiniteEnchantment(r, none);
            case "luck_of_the_sea" -> new LegacyLootBonusEnchantment(r, LegacyEnchantmentCategory.FISHING_ROD, none);
            case "lure" -> new LegacyFishingSpeedEnchantment(r, LegacyEnchantmentCategory.FISHING_ROD, none);
            case "loyalty" -> new LegacyTridentLoyaltyEnchantment(r, none);
            case "impaling" -> new LegacyTridentImpalerEnchantment(r, none);
            case "riptide" -> new LegacyTridentRiptideEnchantment(r, none);
            case "channeling" -> new LegacyTridentChannelingEnchantment(r, none);
            case "multishot" -> new LegacyMultiShotEnchantment(r, none);
            case "quick_charge" -> new LegacyQuickChargeEnchantment(r, none);
            case "piercing" -> new LegacyArrowPiercingEnchantment(r, none);
            case "mending" -> new LegacyMendingEnchantment(r, none);
            default -> null;
        };
    }

    /** The vanilla ids {@link #create} has a stand-in class for. */
    static final java.util.List<String> VANILLA_IDS = java.util.List.of("protection", "fire_protection", "feather_falling", "blast_protection",
            "projectile_protection", "respiration", "aqua_affinity", "depth_strider", "binding_curse", "vanishing_curse", "soul_speed", "swift_sneak", "sharpness",
            "smite", "bane_of_arthropods", "knockback", "fire_aspect", "looting", "sweeping_edge", "efficiency", "silk_touch", "unbreaking", "fortune", "power",
            "punch", "flame", "infinity", "luck_of_the_sea", "lure", "loyalty", "impaling", "riptide", "channeling", "multishot", "quick_charge", "piercing",
            "mending");

    /**
     * The tag changes legacy mixins make to vanilla enchantments, as the generated pack writes them: for each vanilla id whose stand-in class carries a
     * mixin, the view is built on vanilla's own entry and asked {@code isTreasureOnly}, {@code isCurse}, {@code isTradeable} and {@code isDiscoverable}
     * against vanilla's tag files (1.21.1 answers these from {@code #minecraft:treasure}, {@code #curse}, {@code #tradeable}, {@code #on_random_loot} and
     * {@code #in_enchanting_table}, which the anvil, villagers, loot and the enchanting table read). Adds and removals by tag name.
     */
    static void tagChanges(Map<String, java.util.List<String>> add, Map<String, java.util.List<String>> remove) {
        java.util.List<String> mixedIds = new java.util.ArrayList<>();
        for (String path : VANILLA_IDS) {
            try {
                LegacyEnchantment probe = create(ResourceLocation.withDefaultNamespace(path));
                if (probe != null && mixed(probe.getClass())) mixedIds.add(path);
            } catch (RuntimeException | LinkageError e) {
                // a stand-in that cannot load carries no mixin
            }
        }
        if (mixedIds.isEmpty()) return;
        LegacyEnchantment.PACK_BUILD.set(Boolean.TRUE);
        try {
            var lookup = LegacyEnchantment.builtInEnchantments();
            for (String path : mixedIds) {
                ResourceLocation id = ResourceLocation.withDefaultNamespace(path);
                var holder = lookup.get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, id));
                if (holder.isEmpty()) continue;
                LegacyEnchantment view = LegacyEnchantment.of(holder.get());
                try {
                    boolean treasure = view.isTreasureOnly();
                    boolean discoverable = view.isDiscoverable();
                    change("treasure", id, treasure, add, remove);
                    change("curse", id, view.isCurse(), add, remove);
                    change("tradeable", id, view.isTradeable(), add, remove);
                    change("on_random_loot", id, discoverable, add, remove);
                    change("in_enchanting_table", id, discoverable && !treasure, add, remove);
                    change("non_treasure", id, !treasure, add, remove);
                } catch (RuntimeException | LinkageError e) {
                    // the mod's handler failed without a world: the vanilla tags stay
                }
            }
        } finally {
            LegacyEnchantment.PACK_BUILD.set(Boolean.FALSE);
        }
    }

    private static void change(String tag, ResourceLocation id, boolean want, Map<String, java.util.List<String>> add, Map<String, java.util.List<String>> remove) {
        boolean has = VanillaEnchantmentTags.contains(tag, id.toString());
        if (want && !has) add.computeIfAbsent(tag, t -> new java.util.ArrayList<>()).add(id.toString());
        if (!want && has) remove.computeIfAbsent(tag, t -> new java.util.ArrayList<>()).add(id.toString());
    }

    /** The 1.20.1 rarity of an entry's weight (10, 5, 2, 1). */
    static LegacyEnchantment.Rarity rarityOf(int weight) {
        if (weight >= 10) return LegacyEnchantment.Rarity.COMMON;
        if (weight >= 5) return LegacyEnchantment.Rarity.UNCOMMON;
        return weight >= 2 ? LegacyEnchantment.Rarity.RARE : LegacyEnchantment.Rarity.VERY_RARE;
    }

    /** The view of an entry, when a mixin changed its class (or a class above it, up to the base); null otherwise, and while a view itself asks. */
    static LegacyEnchantment mixedView(Holder<Enchantment> holder) {
        if (ASKING.get()) return null;
        LegacyEnchantment view;
        try {
            view = LegacyEnchantment.of(holder);
        } catch (RuntimeException e) {
            return null;
        }
        return mixed(view.getClass()) ? view : null;
    }

    /** {@link #mixedView} by the entry's value (the 1.21.1 work points that have no holder). */
    static LegacyEnchantment mixedView(Enchantment value) {
        if (ASKING.get()) return null;
        LegacyEnchantment view = LegacyEnchantment.viewOf(value);
        return view != null && mixed(view.getClass()) ? view : null;
    }

    /** Whether a mixin merged anything into the class or its stand-in super classes. */
    static boolean mixed(Class<?> c) {
        return MIXED.computeIfAbsent(c, LegacyEnchantmentViews::scan);
    }

    private static boolean scan(Class<?> c) {
        for (Class<?> k = c; k != null && LegacyEnchantment.class.isAssignableFrom(k); k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                for (var a : m.getDeclaredAnnotations()) if (a.annotationType().getName().endsWith(".MixinMerged")) return true;
                if (handlerName(m.getName())) return true;
            }
        }
        return false;
    }

    /** Mixin's names of merged handlers ({@code handler$zza000$mod$name}, {@code modify$...}, MixinExtras' {@code modifyReturnValue$...}). */
    static boolean handlerName(String name) {
        int d = name.indexOf('$');
        if (d <= 0) return false;
        return switch (name.substring(0, d)) {
            case "handler", "modify", "redirect", "localvar", "constant", "args", "wrapOperation", "modifyReturnValue", "modifyExpressionValue",
                 "wrapWithCondition", "modifyReceiver" -> true;
            default -> false;
        };
    }

    // ------------------------------------------------------------------ the work points

    /** Anvil and item checks ({@code ItemStack.supportsEnchantment}): 1.20.1 asked {@code canEnchant}. */
    public static boolean supports(ItemStack stack, Holder<Enchantment> holder, boolean original) {
        LegacyEnchantment view = mixedView(holder);
        if (view == null) return original;
        ASKING.set(Boolean.TRUE);
        try {
            return view.canEnchant(stack);
        } catch (RuntimeException e) {
            return original;
        } finally {
            ASKING.set(Boolean.FALSE);
        }
    }

    /** The enchanting table's candidates ({@code ItemStack.isPrimaryItemFor}): Forge 1.20.1 asked {@code canApplyAtEnchantingTable}, and {@code isAllowedOnBooks} for a book. */
    public static boolean primary(ItemStack stack, Holder<Enchantment> holder, boolean original) {
        boolean book = stack.getItem() == net.minecraft.world.item.Items.BOOK;
        LegacyEnchantment view = mixedView(holder);
        if (view == null) return original;
        ASKING.set(Boolean.TRUE);
        try {
            // Forge 1.20.1: canApplyAtEnchantingTable(stack) || (isBook && isAllowedOnBooks())
            if (book) return original && view.isAllowedOnBooks();
            return view.canApplyAtEnchantingTable(stack);
        } catch (RuntimeException e) {
            return original;
        } finally {
            ASKING.set(Boolean.FALSE);
        }
    }

    /**
     * {@code Enchantment.modifyDamage}: 1.20.1 added {@code getDamageBonus(level, mobType, stack)} per enchantment. For an entry a mixin changed, the
     * view's answer replaces what the entry's own effects added. 1.21.1's value effects see no target, so no data route can ask the mob type.
     */
    public static void damage(Enchantment value, int level, ItemStack tool, net.minecraft.world.entity.Entity target, org.apache.commons.lang3.mutable.MutableFloat damage, float before) {
        LegacyEnchantment view = mixedView(value);
        if (view == null) return;
        ASKING.set(Boolean.TRUE);
        try {
            LegacyMobType type = target instanceof net.minecraft.world.entity.LivingEntity living ? MiscCompat.getMobType(living) : LegacyMobType.UNDEFINED;
            damage.setValue(before + view.getDamageBonus(level, type, tool));
        } catch (RuntimeException e) {
            // the entry's own effects stay
        } finally {
            ASKING.set(Boolean.FALSE);
        }
    }

    /** {@code Enchantment.modifyDamageProtection}: 1.20.1 added {@code getDamageProtection(level, source)}; as {@link #damage}. */
    public static void protection(Enchantment value, int level, net.minecraft.world.damagesource.DamageSource source, org.apache.commons.lang3.mutable.MutableFloat protection, float before) {
        LegacyEnchantment view = mixedView(value);
        if (view == null) return;
        ASKING.set(Boolean.TRUE);
        try {
            protection.setValue(before + view.getDamageProtection(level, source));
        } catch (RuntimeException e) {
            // the entry's own effects stay
        } finally {
            ASKING.set(Boolean.FALSE);
        }
    }

    /**
     * {@code Enchantment.doPostAttack}: 1.20.1 called {@code doPostAttack(attacker, target, level)} for the attacker's enchantments and
     * {@code doPostHurt(victim, attacker, level)} for the victim's. The stand-in classes do nothing there, so only what a mixin added runs, after the
     * entry's own effects.
     */
    public static void postAttack(Enchantment value, int level, net.minecraft.world.entity.LivingEntity owner, boolean victimSide, net.minecraft.world.entity.Entity entity,
            net.minecraft.world.damagesource.DamageSource source) {
        LegacyEnchantment view = mixedView(value);
        if (view == null || owner == null) return;
        ASKING.set(Boolean.TRUE);
        try {
            if (victimSide) view.doPostHurt(owner, source.getEntity(), level);
            else view.doPostAttack(owner, entity, level);
        } catch (RuntimeException e) {
            LOG_ONCE.warn("a legacy enchantment hook failed after an attack: {}", e.toString());
        } finally {
            ASKING.set(Boolean.FALSE);
        }
    }

    private static final org.slf4j.Logger LOG_ONCE = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Enchantments");

    /** {@code Enchantment.areCompatible}: 1.20.1 asked both enchantments' {@code checkCompatibility}. */
    public static boolean compatible(Holder<Enchantment> first, Holder<Enchantment> second, boolean original) {
        LegacyEnchantment a = mixedView(first);
        LegacyEnchantment b = mixedView(second);
        if (a == null && b == null) return original;
        ASKING.set(Boolean.TRUE);
        try {
            LegacyEnchantment va = a != null ? a : LegacyEnchantment.of(first);
            LegacyEnchantment vb = b != null ? b : LegacyEnchantment.of(second);
            return va.isCompatibleWith(vb);
        } catch (RuntimeException e) {
            return original;
        } finally {
            ASKING.set(Boolean.FALSE);
        }
    }

    /** {@code Enchantment.getMaxLevel}, {@code getMinCost}, {@code getMaxCost}: kind 0, 1, 2. */
    public static int number(Enchantment value, int kind, int level, int original) {
        LegacyEnchantment view = mixedView(value);
        if (view == null) return original;
        ASKING.set(Boolean.TRUE);
        try {
            return switch (kind) {
                case 0 -> view.getMaxLevel();
                case 1 -> view.getMinCost(level);
                default -> view.getMaxCost(level);
            };
        } catch (RuntimeException e) {
            return original;
        } finally {
            ASKING.set(Boolean.FALSE);
        }
    }
}
