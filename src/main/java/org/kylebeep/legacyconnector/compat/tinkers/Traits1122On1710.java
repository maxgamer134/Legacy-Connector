package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.CustomData;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct}: runs the 1.12.2 trait code of an add-on's materials on the tools of Tinkers' Construct 1.7.10.
 * The trait gets the real tool as a live 1.12.2 stack ({@link ToolStandIns1122}), so what it does to the tool happens to the tool.
 *
 * <p>Each trait hook has one source, so that no trait runs twice:
 * <ul>
 * <li>inventory tick, critical hit, knockback, after a block break: an {@code ActiveToolMod}, the extension point of the 1.7.10 mod
 *     ({@link #tick}, {@link #critical}, {@link #knockback}, {@link #afterBlockBreak});</li>
 * <li>damage, before and after the hit, and damage to the tool: calls the loader puts into the 1.7.10 mod's {@code AbilityHelper}
 *     ({@link #attack}, {@link #toolDamage}), because its own hooks only know whole numbers and never the hit itself;</li>
 * <li>a repair at a station: a call the loader puts into {@code ModToolRepair} ({@link #repaired}), which fires the original {@code OnRepair} event;</li>
 * <li>mining speed, before a block break, drops, blocking and being hurt: the original {@code TraitEvents} on the 1.12.2 event bus, which the
 *     1.12.2 mod registers when it runs itself.</li>
 * </ul>
 * All of it does nothing until {@link #install}, which only happens while the 1.7.10 mod stands in for the 1.12.2 one.
 */
public final class Traits1122On1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tinkers1122On1710");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    private static volatile boolean installed;
    private static Method traitsOrdered, toolEffective, repairEvent;

    private Traits1122On1710() {}

    static void install(ClassLoader loader) {
        if (installed) return;
        try {
            Tools1122On1710.find(loader);
            int tools = ToolStandIns1122.install(loader);
            if (tools == 0) return;
            var stack = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
            traitsOrdered = Class.forName(API + "library.utils.TinkerUtil", true, loader).getMethod("getTraitsOrdered", stack);
            toolEffective = Class.forName(API + "library.utils.ToolHelper", true, loader)
                    .getMethod("isToolEffective2", stack, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class);
            repairEvent = Class.forName(API + "library.events.TinkerToolEvent$OnRepair", true, loader).getMethod("fireEvent", stack, int.class);
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS
                    .register(Class.forName(API + "tools.TraitEvents", true, loader).getConstructor().newInstance());
            particles(loader);
            Class<?> mod = Class.forName("tconstruct.library.ActiveToolMod", true, loader);
            Class<?> registry = Class.forName("tconstruct.library.TConstructRegistry", true, loader);
            registry.getMethod("registerActiveToolMod", mod).invoke(null, ToolModClasses1710.create("TraitsToolMod1122", mod, Traits1122On1710.class,
                    Map.of("updateTool", "tick", "afterBlockBreak", "afterBlockBreak", "doesCriticalHit", "critical", "knockback", "knockback"), null));
            Modifiers1122On1710.install(loader);
            Projectiles1122On1710.install(loader);
            Overlays1122On1710.install(loader);
            installed = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) -> {
                for (String line : tooltip(event.getItemStack())) event.getToolTip().add(text(line));
            });
            Tools1122On1710.install(loader);
            LOG.info("Traits of Tinkers' Construct 1.12.2 add-ons run on the tools of Tinkers 1.7.10 ({} tools)", tools);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Traits of Tinkers' Construct 1.12.2 add-ons do not run on the tools of Tinkers 1.7.10", e);
        }
    }

    /**
     * What the original traits draw their particles with: the side proxies, which FML sets in a mod that runs itself, and the original's channel, over which a
     * dedicated server sends them. As an API library nobody does either.
     */
    private static void particles(ClassLoader loader) throws ReflectiveOperationException {
        boolean client = net.neoforged.fml.loading.FMLEnvironment.getDist().isClient();
        for (var e : Map.of("tools.TinkerTools", "tools.ToolClientProxy", "tools.ranged.TinkerRangedWeapons", "tools.ranged.RangedClientProxy").entrySet()) {
            var proxy = Class.forName(API + e.getKey(), true, loader).getField("proxy");
            if (proxy.get(null) == null)
                proxy.set(null, Class.forName(API + (client ? e.getValue() : "common.CommonProxy"), true, loader).getConstructor().newInstance());
        }
        try {
            Class<?> network = Class.forName(API + "common.TinkerNetwork", true, loader);
            network.getMethod("setup").invoke(network.getField("instance").get(null));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warn("The network channel of Tinkers' Construct 1.12.2 could not be opened: a dedicated server shows no particles of its traits", e.getCause() == null ? e : e.getCause());
        }
    }

    // ------------------------------------------------------------------ the tool

    /** The tool as 1.12.2 code sees it, and its traits in their order. */
    record Held(legacyconnector.v1_12_2.net.minecraft.item.ItemStack tool, List<?> traits) {}

    /** Null for anything but an unbroken 1.7.10 tool with 1.12.2 traits. */
    static Held held(net.minecraft.world.item.ItemStack modern) {
        CompoundTag tag = tag(modern);
        if (tag == null || tag.getCompoundOrEmpty(ToolStats1710.INFI).getBooleanOr("Broken", false) || !listed(modern, tag, "Traits", Tag.TAG_STRING)) return null;
        try {
            var view = Stacks1122.view(modern);
            List<?> traits = (List<?>) traitsOrdered.invoke(null, view);
            return traits.isEmpty() ? null : new Held(view, traits);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail("traits", e);
            return null;
        }
    }

    /** The tag of a 1.7.10 tool, only to be read; null for anything else. */
    private static CompoundTag tag(net.minecraft.world.item.ItemStack modern) {
        if (!installed || modern == null || modern.isEmpty()) return null;
        CustomData data = modern.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        @SuppressWarnings("deprecation") CompoundTag tag = data.tag;
        return org.kylebeep.legacyconnector.core.OldNbt.contains(tag, ToolStats1710.INFI, Tag.TAG_COMPOUND) ? tag : null;
    }

    /** Whether the tool's 1.12.2 list {@code name} has entries. A tool of a carried material that has no lists yet gets them. */
    private static boolean listed(net.minecraft.world.item.ItemStack modern, CompoundTag tag, String name, int type) {
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "Traits", Tag.TAG_LIST)) return !org.kylebeep.legacyconnector.core.OldNbt.list(tag, name, type).isEmpty();
        // made before this layer carried traits, by a command, or found in a chest
        if (!ToolStandIns1122.carried(tag.getCompoundOrEmpty(ToolStats1710.INFI),
                org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.legacyItemOf(modern))) return false;
        var view = Stacks1122.fromModern(modern);
        if (view.getItem().mcc$stackView == null || view.getTagCompound() == null) return false;
        modern.set(DataComponents.CUSTOM_DATA, CustomData.of(view.getTagCompound().mcc$modern()));
        return true;
    }

    static Held held(ItemStack stack) {
        return installed && stack != null ? held(stack.mcc$modern()) : null;
    }

    private static Object call(Object trait, String method, int arity, Object... args) {
        return LegacyTraits1122.call(trait, trait.getClass().getName(), method, arity, args);
    }

    static legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living(Entity e) {
        return e != null && e.mcc$entity() instanceof LivingEntity l
                && EntityBridge1122.wrap(l) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase legacy ? legacy : null;
    }

    // ------------------------------------------------------------------ ActiveToolMod

    /** {@code ActiveToolMod.updateTool}: {@code ITrait.onUpdate}. */
    public static void tick(Object tool, ItemStack stack, World world, Entity holder) {
        Held held = held(stack);
        if (held == null || holder == null || holder.mcc$entity() == null) return;
        var modern = stack.mcc$modern();
        var entity = holder.mcc$entity();
        int slot = 0;
        if (entity instanceof Player player) {
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) if (inventory.getItem(i) == modern) slot = i;
        }
        boolean selected = entity instanceof LivingEntity l && l.getMainHandItem() == modern;
        for (Object trait : held.traits())
            call(trait, "onUpdate", 5, held.tool(), WorldBridge1122.wrap(entity.level()), EntityBridge1122.wrap(entity), slot, selected);
        Stacks1122.flushViews();
    }

    /** {@code ActiveToolMod.afterBlockBreak}: {@code ITrait.afterBlockBreak}. */
    public static void afterBlockBreak(Object tool, ItemStack stack, legacyconnector.v1_7_10.net.minecraft.block.Block block, int x, int y, int z,
            EntityLivingBase breaker) {
        Held held = held(stack);
        var player = living(breaker);
        if (held == null || player == null) return;
        var level = breaker.mcc$entity().level();
        BlockPos pos = new BlockPos(x, y, z);
        var there = level.getBlockState(pos);
        var state = StatesBridge1122.toLegacy(there.isAir() && block != null ? BlockBridge.toModern(block, 0) : there);
        boolean effective = false;
        try {
            effective = (boolean) toolEffective.invoke(null, held.tool(), state);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail("effective", e);
        }
        for (Object trait : held.traits())
            call(trait, "afterBlockBreak", 6, held.tool(), WorldBridge1122.wrap(level), state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), player, effective);
        Stacks1122.flushViews();
    }

    /** {@code ActiveToolMod.doesCriticalHit}: {@code ITrait.isCriticalHit}. */
    public static boolean critical(Object tool, NBTTagCompound tags, NBTTagCompound toolTags, ItemStack stack, EntityLivingBase attacker, Entity target) {
        Held held = held(stack);
        var by = living(attacker);
        var to = living(target);
        if (held == null || by == null || to == null) return false;
        for (Object trait : held.traits()) if (Boolean.TRUE.equals(call(trait, "isCriticalHit", 3, held.tool(), by, to))) return true;
        return false;
    }

    /** {@code ActiveToolMod.knockback}: {@code ITrait.knockBack}. @return the knockback the tool mods add so far, with the traits' part */
    public static float knockback(float added, float base, Object tool, NBTTagCompound tags, NBTTagCompound toolTags, ItemStack stack,
            EntityLivingBase attacker, Entity target) {
        Held held = held(stack);
        var by = living(attacker);
        var to = living(target);
        if (held == null || by == null || to == null) return added;
        float before = base + added, now = before;
        for (Object trait : held.traits()) {
            Object out = call(trait, "knockBack", 7, held.tool(), by, to, (float) toolTags.getInteger("Attack"), before, now, false);
            if (out instanceof Float f && Float.isFinite(f)) now = f;
        }
        return added + now - before;
    }

    // ------------------------------------------------------------------ calls in AbilityHelper

    /**
     * The hit itself, in the order of 1.12.2's {@code ToolHelper.attackEntity}: the traits change the damage, see the hit coming, the target is hit, and
     * they see what it did. Without traits it is the plain call that stood here.
     */
    public static boolean attack(Entity target, DamageSource source, float amount, ItemStack stack, EntityLivingBase attacker, boolean critical) {
        return attack(target, amount, held(stack), attacker, critical, damage -> target.attackEntityFrom(source, damage));
    }

    /** How a hit is dealt: by hand, or by a projectile's own code. */
    interface Hit {
        boolean deal(float damage);
    }

    static boolean attack(Entity target, float amount, Held held, EntityLivingBase attacker, boolean critical, Hit plain) {
        var by = living(attacker);
        var to = living(target);
        if (held == null || by == null || to == null) return plain.deal(amount);
        LivingEntity victim = (LivingEntity) target.mcc$entity();
        float damage = amount;
        for (Object trait : held.traits()) {
            Object out = call(trait, "damage", 6, held.tool(), by, to, amount, damage, critical);
            if (out instanceof Float f && Float.isFinite(f)) damage = f;
        }
        float health = victim.getHealth();
        for (Object trait : held.traits()) {
            int invulnerable = victim.invulnerableTime;
            call(trait, "onHit", 5, held.tool(), by, to, damage, critical);
            victim.invulnerableTime = invulnerable; // a trait's own damage does not use up the hit
        }
        Stacks1122.flushViews();
        boolean hit = plain.deal(damage);
        if (hit) {
            float dealt = health - victim.getHealth();
            for (Object trait : held.traits()) call(trait, "afterHit", 6, held.tool(), by, to, dealt, critical, true);
            Stacks1122.flushViews();
        }
        return hit;
    }

    /** What the tool is damaged by (healed by, below 0) after {@code ITrait.onToolDamage} or {@code onToolHeal}. */
    public static int toolDamage(ItemStack stack, int amount, EntityLivingBase holder) {
        if (!installed || amount == 0 || holder != null && holder.mcc$entity() instanceof Player p && p.getAbilities().instabuild) return amount;
        Held held = held(stack);
        if (held == null) return amount;
        boolean heal = amount < 0;
        int asked = Math.abs(amount), now = asked;
        var by = living(holder);
        for (Object trait : held.traits())
            if (call(trait, heal ? "onToolHeal" : "onToolDamage", 4, held.tool(), asked, now, by) instanceof Integer i) now = Math.max(0, i);
        Stacks1122.flushViews();
        return heal ? -now : now;
    }

    /** A repair with parts takes {@code amount} off the damage: 1.12.2's event for it, then {@code ITrait.onToolHeal}, in the order of its {@code repairTool}. */
    public static int repaired(int amount, ItemStack stack) {
        Held held = amount <= 0 ? null : held(stack);
        if (held == null) return amount;
        try {
            repairEvent.invoke(null, held.tool(), amount);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail("repair", e);
        }
        Stacks1122.flushViews();
        return -toolDamage(stack, -amount, null);
    }

    /** The tool's {@code InfiTool} tag as it is now, see {@link #tags}. */
    public static NBTTagCompound toolTagsOf(ItemStack stack, NBTTagCompound before) {
        return !installed || stack == null ? before : toolTags(stack.getTagCompound(), before);
    }

    /** The tool's tag as it is now; {@code AbilityHelper} goes on with the one it read before the traits ran. */
    public static NBTTagCompound tags(ItemStack stack, NBTTagCompound before) {
        if (!installed || before == null || stack == null) return before;
        NBTTagCompound now = stack.getTagCompound();
        return now == null ? before : now;
    }

    /** The {@code InfiTool} tag of {@link #tags}. */
    public static NBTTagCompound toolTags(NBTTagCompound tags, NBTTagCompound before) {
        return installed && tags != null && tags.hasKey(ToolStats1710.INFI) ? tags.getCompoundTag(ToolStats1710.INFI) : before;
    }

    // ------------------------------------------------------------------ tooltip

    /** The lines 1.12.2 shows for the tool's traits and modifiers. */
    static List<String> tooltip(net.minecraft.world.item.ItemStack modern) {
        CompoundTag tag = tag(modern);
        if (tag == null || !listed(modern, tag, "Modifiers", Tag.TAG_COMPOUND)) return List.of();
        List<String> lines = new ArrayList<>();
        try {
            var view = Stacks1122.view(modern);
            Class.forName(API + "library.utils.TooltipBuilder", true, traitsOrdered.getDeclaringClass().getClassLoader())
                    .getMethod("addModifierTooltips", view.getClass(), List.class).invoke(null, view, lines);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail("tooltip", e);
        }
        return lines;
    }

    /** A 1.12.2 Tinkers line: three characters from U+E700 are a colour, which its own font renderer read. */
    static net.minecraft.network.chat.Component text(String line) {
        var out = net.minecraft.network.chat.Component.empty();
        var style = net.minecraft.network.chat.Style.EMPTY;
        int from = 0;
        for (int i = 0; i + 2 < line.length(); i++) {
            int r = line.charAt(i) - 0xE700, g = line.charAt(i + 1) - 0xE700, b = line.charAt(i + 2) - 0xE700;
            if (r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) continue;
            if (i > from) out.append(net.minecraft.network.chat.Component.literal(line.substring(from, i)).withStyle(style));
            style = net.minecraft.network.chat.Style.EMPTY.withColor(r << 16 | g << 8 | b);
            from = i + 3;
            i += 2;
        }
        if (from < line.length()) out.append(net.minecraft.network.chat.Component.literal(line.substring(from)).withStyle(style));
        return out;
    }

    private static void fail(String what, Exception e) {
        Throwable cause = e.getCause() == null ? e : e.getCause();
        if (FAILED.add(what)) LOG.warn("1.12.2 traits on a 1.7.10 tool: {} failed (logged once)", what, cause);
    }
}
