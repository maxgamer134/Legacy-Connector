package org.kylepitcock.legacyconnector.compat.tetra;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The layer's own Tetra effects for other mods' materials ({@link TetraTuning} decides which material carries which), and the lookup of
 * any Tetra effect level on a modular item. Tetra adds the levels of every part made of the material. Each trait is short and scales
 * with its level:
 * <ul>
 * <li>Frostbite, Irradiated: Slowness or Wither on the struck target.</li>
 * <li>Smiting: 1.5 extra damage per level to undead.</li>
 * <li>Vampiric: heals the wielder 5% of the damage dealt per level, at most a heart per level.</li>
 * <li>Stonebound and Jagged (Tinkers' material traits, Tinkers' own formula): a bonus of 2 ln(damage taken / 72 + 1) per level;
 * Stonebound adds it to mining speed and takes it from attack damage, Jagged the other way round.</li>
 * <li>Regenerating: while held and not swinging, a quarter of the ticks repair one point per level.</li>
 * <li>Prosperous: Fortune of its level (at most III) for blocks it breaks.</li>
 * </ul>
 * Tetra's classes are reached by name: this class loads with or without Tetra.
 */
public final class TetraTraits {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tetra");
    static final String FROSTBITE = "frostbite";
    static final String IRRADIATED = "irradiated";
    static final String SMITING = "smiting";
    static final String VAMPIRIC = "vampiric";
    static final String JAGGED = "jagged";
    static final String STONEBOUND = "stonebound";
    static final String REGENERATING = "regenerating";
    static final String PROSPEROUS = "prosperous";
    /** The layer's effects in tooltip order (Tetra's own screens only show the effects Tetra knows). */
    static final List<String> OWN = List.of(FROSTBITE, IRRADIATED, SMITING, VAMPIRIC, JAGGED, STONEBOUND, REGENERATING,
            PROSPEROUS, EnergizedTools.EFFECT);

    private static Class<?> modular;
    private static Method effectLevel;
    private static Method effectGet;
    private static final Map<String, Object> EFFECTS = new ConcurrentHashMap<>();
    private static boolean installed;

    private TetraTraits() {}

    /** Resolves Tetra's effect lookup; false without Tetra. */
    static synchronized boolean resolve() {
        if (effectLevel != null) return true;
        try {
            ClassLoader loader = TetraTraits.class.getClassLoader();
            Class<?> mod = Class.forName("se.mickelus.tetra.items.modular.IModularItem", false, loader);
            Class<?> itemEffect = Class.forName("se.mickelus.tetra.effect.ItemEffect", false, loader);
            effectGet = itemEffect.getMethod("get", String.class);
            effectLevel = mod.getMethod("getEffectLevel", ItemStack.class, itemEffect);
            modular = mod;
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Tetra effect lookup unavailable: {}", e.toString());
            return false;
        }
    }

    static boolean modularItem(net.minecraft.world.item.Item item) {
        return modular != null && modular.isInstance(item);
    }

    static boolean modular(ItemStack stack) {
        return modular != null && !stack.isEmpty() && modular.isInstance(stack.getItem());
    }

    /** The level of a Tetra effect on the stack (0 for anything that is no modular item). */
    static int level(ItemStack stack, String key) {
        if (!modular(stack)) return 0;
        try {
            Object effect = EFFECTS.computeIfAbsent(key, k -> {
                try {
                    return effectGet.invoke(null, k);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
            return (Integer) effectLevel.invoke(stack.getItem(), stack, effect);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    /** The trait events, once. */
    static synchronized void install() {
        if (installed || !resolve()) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(TetraTraits::incoming);
        NeoForge.EVENT_BUS.addListener(TetraTraits::dealt);
        NeoForge.EVENT_BUS.addListener(TetraTraits::breakSpeed);
        NeoForge.EVENT_BUS.addListener(TetraTraits::tick);
        NeoForge.EVENT_BUS.addListener(TetraTraits::enchantmentLevel);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) NeoForge.EVENT_BUS.addListener(TetraTraits::tooltip);
    }

    /** The weapon of a melee hit: the attacker's main hand when the attacker struck directly. */
    private static ItemStack meleeWeapon(net.minecraft.world.damagesource.DamageSource source) {
        if (!(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker) return ItemStack.EMPTY;
        ItemStack weapon = attacker.getMainHandItem();
        return modular(weapon) ? weapon : ItemStack.EMPTY;
    }

    /** Tinkers' calcStoneboundBonus: 2 ln(damage / 72 + 1) times the stonebound level (jagged counts negative). */
    private static float shoddy(ItemStack stack) {
        if (!modular(stack) || !stack.isDamageableItem()) return 0.0F;
        int level = level(stack, STONEBOUND) - level(stack, JAGGED);
        if (level == 0 || stack.getDamageValue() <= 0) return 0.0F;
        return (float) (2.0 * Math.log(stack.getDamageValue() / 72.0 + 1.0)) * level;
    }

    private static void incoming(LivingIncomingDamageEvent event) {
        ItemStack weapon = meleeWeapon(event.getSource());
        if (weapon.isEmpty()) return;
        float bonus = 0;
        int smiting = level(weapon, SMITING);
        if (smiting > 0 && event.getEntity().getType().is(EntityTypeTags.UNDEAD)) bonus += 1.5F * smiting;
        // Tinkers: attack damage minus the stonebound bonus (a jagged tool's bonus is negative, so it hits harder)
        bonus -= shoddy(weapon);
        if (bonus != 0) event.setAmount(Math.max(Math.min(1.0F, event.getAmount()), event.getAmount() + bonus));
    }

    private static void dealt(LivingDamageEvent.Post event) {
        ItemStack weapon = meleeWeapon(event.getSource());
        if (weapon.isEmpty() || event.getNewDamage() <= 0) return;
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) return;
        int lv = level(weapon, FROSTBITE);
        if (lv > 0) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40 + 20 * lv, Math.min(lv - 1, 2)));
        lv = level(weapon, IRRADIATED);
        if (lv > 0) target.addEffect(new MobEffectInstance(MobEffects.WITHER, 40 + 20 * lv, Math.min(lv - 1, 1)));
        lv = level(weapon, VAMPIRIC);
        if (lv > 0 && event.getSource().getEntity() instanceof LivingEntity attacker) {
            attacker.heal(Math.min(event.getNewDamage() * 0.05F * lv, 2.0F * lv));
        }
    }

    private static void breakSpeed(PlayerEvent.BreakSpeed event) {
        ItemStack tool = event.getEntity().getMainHandItem();
        float bonus = shoddy(tool);
        if (bonus != 0) event.setNewSpeed(Math.max(0.1F, event.getNewSpeed() + bonus));
    }

    private static void tick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || player.swinging) return;
        ItemStack held = player.getMainHandItem();
        if (!held.isDamaged() || player.getRandom().nextInt(4) != 0) return;
        int lv = level(held, REGENERATING);
        if (lv > 0) held.setDamageValue(Math.max(0, held.getDamageValue() - lv));
    }

    private static void enchantmentLevel(GetEnchantmentLevelEvent event) {
        if (!modular(event.getStack()) || !event.isTargetting(Enchantments.FORTUNE)) return;
        int lv = Math.min(3, level(event.getStack(), PROSPEROUS));
        if (lv <= 0) return;
        event.getHolder(Enchantments.FORTUNE).ifPresent(h -> {
            if (event.getEnchantments().getLevel(h) < lv) event.getEnchantments().set(h, lv);
        });
    }

    private static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!modular(stack)) return;
        for (String key : OWN) {
            if (key.equals(EnergizedTools.EFFECT)) continue; // the energy line says it
            int lv = level(stack, key);
            if (lv <= 0) continue;
            event.getToolTip().add(Component.translatable("tetra.stats." + key).append(" " + roman(lv)).withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    private static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }
}
