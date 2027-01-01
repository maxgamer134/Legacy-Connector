package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.kylebeep.legacyconnector.core.degraded.FailedCalls;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod places of hunger (1.7.10): the hooks a coremod that reworks hunger puts into {@code FoodStats.onUpdate}, {@code FoodStats.addStats}, the cake, the
 * peaceful heal and the item use time (AppleCore's events). In {@code onUpdate} such a coremod rewrites the tick around its hooks: each hook answers with
 * an object whose fields the patched code reads (the exhaustion, saturation and hunger it takes, the health it gives, the starvation damage) or with
 * ALLOW/DEFAULT/DENY in front of a vanilla condition, and starvation counts on a timer of its own. {@link #run} is that patched tick over the 1.21.1 food
 * data; it runs in place of the game's tick only while such a hook is listed. The 1.21.1 tick's saturated heal, which 1.7.10 did not have, stays as the
 * game has it. A place without a hook behaves like the instruction its hook replaced.
 */
public final class CoremodSitesFood {
    private CoremodSitesFood() {}

    public static final int DENY = CoremodSitesPlants.DENY, DEFAULT = CoremodSitesPlants.DEFAULT, ALLOW = CoremodSitesPlants.ALLOW;

    private static final Class<?> PLAYER = legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> FOOD_STATS = legacyconnector.v1_7_10.net.minecraft.util.FoodStats.class;
    private static final Class<?> ITEM_FOOD = legacyconnector.v1_7_10.net.minecraft.item.ItemFood.class;
    private static final Class<?> ITEM_STACK = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class;
    private static final String FOOD = "net/minecraft/util/FoodStats.";
    private static final String TICK = FOOD + "func_75118_a(Lnet/minecraft/entity/player/EntityPlayer;)V#";
    private static final String EAT = FOOD + "func_151686_a(Lnet/minecraft/item/ItemFood;Lnet/minecraft/item/ItemStack;)V#";

    /** onUpdate, after the previous food level was kept: whether exhaustion may take food now (ALLOW: whatever the exhaustion). Value: player. */
    public static final Site EXHAUSTION_ALLOWED = CoremodSites.site("food exhaustion allowed", new Class<?>[] {PLAYER},
            TICK + "after:putfield net/minecraft/util/FoodStats.field_75124_e I").returns(Object.class);
    /** onUpdate, in place of the 4.0 the exhaustion is compared with: the exhaustion that takes food. Values: player, the exhaustion now. */
    public static final Site EXHAUSTION_LIMIT = CoremodSites.site("food exhaustion limit", new Class<?>[] {PLAYER, float.class}, TICK + "const:4.0")
            .returns(float.class).plain();
    /** onUpdate, where exhaustion takes food: what it takes (fields deltaExhaustion, deltaSaturation, deltaHunger; cancelled: only the exhaustion). Values: player, limit, exhaustion. */
    public static final Site EXHAUSTED = CoremodSites.site("food exhausted", new Class<?>[] {PLAYER, float.class, float.class}, TICK + "after:fcmpl")
            .returns(Object.class).plain();
    /** onUpdate, after exhaustion: whether the player heals now (ALLOW: whatever the food level and health). Value: player. */
    public static final Site REGEN_ALLOWED = CoremodSites.site("natural healing allowed", new Class<?>[] {PLAYER},
            TICK + "after:putfield net/minecraft/util/FoodStats.field_75127_a I").returns(Object.class);
    /** onUpdate, in place of the heal: the health given and the exhaustion it costs (fields deltaHealth, deltaExhaustion; cancelled: none). Value: player. */
    public static final Site REGEN = CoremodSites.site("natural healing", new Class<?>[] {PLAYER}, TICK + "replace:func_70691_i(F)V").returns(Object.class);
    /** onUpdate, after healing: whether the player starves now (ALLOW: whatever the food level). Value: player. */
    public static final Site STARVATION_ALLOWED = CoremodSites.site("starvation allowed", new Class<?>[] {PLAYER}, TICK + "after:goto").returns(Object.class);
    /**
     * onUpdate: the ticks between two starvation hits (80). Values: player, ticks. By the real key only: the earlier key of a second heal rate call, the
     * one behind the heal's 3.0 exhaustion ({@link #HEAL_COST}), is this very 80.
     */
    public static final Site STARVATION_RATE = CoremodSites.site("starvation rate", new Class<?>[] {PLAYER, int.class}, "^=" + TICK + "const:80@2");
    /**
     * onUpdate, at the exhaustion a natural heal costs (3.0): a coremod that changed the ticks between heals asked its heal rate once more here and wrote
     * {@code 3.0F / (80.0F / rate)}, so that healing faster does not burn food faster. Values: player, 80; returns the ticks.
     */
    public static final Site HEAL_COST = CoremodSites.site("exhaustion of natural healing", new Class<?>[] {PLAYER, int.class}, "^" + TICK + "after:ldc 3.0")
            .returns(int.class).plain();
    /** onUpdate, in place of the starvation hit's health checks: the damage (field starveDamage; cancelled: no hit). Value: player. */
    public static final Site STARVE = CoremodSites.site("starvation damage", new Class<?>[] {PLAYER}, TICK + "replace:func_110143_aJ()F").returns(Object.class);

    /** addStats(food, saturation modifier), first thing: true leaves the food out. Values: player, the food values (an object of the hook's own type made from the two numbers). */
    public static final Site FOOD_ADDED = CoremodSites.site("food added", new Class<?>[] {PLAYER, Object.class}, FOOD + "func_75122_a(IF)V#after:iload 1")
            .returns(boolean.class);
    /** addStats(food item, stack): the food values the player gets from it (fields hunger, saturationModifier). Values: food stats, item, stack, player. */
    public static final Site FOOD_VALUES = CoremodSites.site("food values eaten", new Class<?>[] {FOOD_STATS, ITEM_FOOD, ITEM_STACK, PLAYER},
            EAT + "replace:func_150905_g(Lnet/minecraft/item/ItemStack;)I").returns(Object.class);
    /** addStats(food item, stack), after the food was added. Values: food stats, item, stack, food values, food and saturation gained, player. */
    public static final Site FOOD_EATEN = CoremodSites.site("food eaten", new Class<?>[] {FOOD_STATS, ITEM_FOOD, ITEM_STACK, Object.class, int.class, float.class, PLAYER},
            EAT + "replace:func_150906_h(Lnet/minecraft/item/ItemStack;)F");
    /** BlockCake.eatCake, in place of the food stats' addStats(2, 0.1): the hook feeds the player. Values: the cake, world, player. */
    public static final Site CAKE = CoremodSites.site("cake eaten",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.block.Block.class, legacyconnector.v1_7_10.net.minecraft.world.World.class, PLAYER},
            "net/minecraft/block/BlockCake.func_150036_b(Lnet/minecraft/world/World;IIILnet/minecraft/entity/player/EntityPlayer;)V#replace:func_71024_bL()Lnet/minecraft/util/FoodStats;");
    /** EntityPlayer.onLivingUpdate, in place of the 1 health of the peaceful heal: the health given (field deltaHealth; cancelled: none). Value: player. */
    public static final Site PEACEFUL_REGEN = CoremodSites.site("peaceful healing", new Class<?>[] {PLAYER},
            "net/minecraft/entity/player/EntityPlayer.func_70636_d()V#const:1").returns(Object.class);
    /** EntityPlayer.getItemInUseDuration, in place of the item's use length: the length the ticks in use count from. Values: player, the length the use started with. */
    public static final Site USE_LENGTH = CoremodSites.site("item use length", new Class<?>[] {PLAYER, int.class},
            "net/minecraft/entity/player/EntityPlayer.func_71057_bx()I#replace:func_77988_m()I").returns(int.class).plain();

    /** The state key of the starvation timer the coremod added to FoodStats (as CoremodFields keys an added field: class name, field name). */
    static final String STARVE_TIMER = "FoodStats.starveTimer";

    /** Whether a hook was listed in the food tick: the game's tick then gives way to {@link #run}. */
    public static final boolean TICK_LISTED = EXHAUSTION_ALLOWED.listed() || EXHAUSTION_LIMIT.listed() || EXHAUSTED.listed() || REGEN_ALLOWED.listed()
            || REGEN.listed() || STARVATION_ALLOWED.listed() || STARVATION_RATE.listed() || STARVE.listed();

    static void touch() {
        // loads the places (CoremodSites.report)
    }

    // ---- the patched tick

    /** The food data being ticked (the mixin on the game's class). */
    public interface Food {
        int lc$food();

        void lc$food(int value);

        float lc$saturation();

        void lc$saturation(float value);

        float lc$exhaustion();

        void lc$exhaustion(float value);

        int lc$timer();

        void lc$timer(int value);

        void lc$lastFood(int value);

        void lc$addExhaustion(float value);
    }

    /** What exhaustion takes: exhaustion, saturation and food added (negative), and whether only the exhaustion is taken. */
    public record Exhausted(float exhaustion, float saturation, int hunger, boolean cancelled) {}

    /** A heal: the health given, the exhaustion it costs, and whether it is called off. */
    public record Regen(float health, float exhaustion, boolean cancelled) {}

    /** A starvation hit: the damage, and whether it is called off. */
    public record Starve(float damage, boolean cancelled) {}

    /** The player's side of the tick: the hooks (answers with the unpatched values where there is none) and the player's own state. */
    public interface Player {
        int allowExhaustion();

        float exhaustionLimit(float exhaustion);

        /** Whether the patched comparison is "at least" (the coremod's) rather than the game's "more than". */
        boolean exhaustedAtLimit();

        Exhausted exhausted(float limit, float exhaustion, float saturation);

        boolean naturalRegeneration();

        boolean hurt();

        int fastRegenTicks();

        void heal(float amount);

        int allowRegen();

        int regenTicks();

        /** What a natural heal costs, of the exhaustion the game takes for it ({@code HEAL_COST}). */
        default float healCost(float exhaustion) {
            return exhaustion;
        }

        Regen regen();

        int allowStarvation();

        int starvationTicks();

        Starve starve();

        void starveHit(float damage);

        int starveTimer();

        void starveTimer(int value);
    }

    /** One tick of hunger as the coremod patched it, over the 1.21.1 food data (which also heals fast on saturation, as the game does). */
    public static void run(Food food, Player p) {
        food.lc$lastFood(food.lc$food());
        int allowExhaustion = p.allowExhaustion();
        float limit = p.exhaustionLimit(food.lc$exhaustion());
        float exhaustion = food.lc$exhaustion();
        if (allowExhaustion == ALLOW || allowExhaustion == DEFAULT && (p.exhaustedAtLimit() ? exhaustion >= limit : exhaustion > limit)) {
            Exhausted e = p.exhausted(limit, exhaustion, food.lc$saturation());
            food.lc$exhaustion(food.lc$exhaustion() + e.exhaustion());
            if (!e.cancelled()) {
                food.lc$saturation(Math.max(food.lc$saturation() + e.saturation(), 0.0F));
                food.lc$food(Math.max(food.lc$food() + e.hunger(), 0));
            }
        }
        int allowRegen = p.allowRegen();
        boolean natural = p.naturalRegeneration();
        if (natural && food.lc$saturation() > 0.0F && p.hurt() && food.lc$food() >= 20) {
            // the game's saturated heal (no 1.7.10 counterpart, so no hook)
            food.lc$timer(food.lc$timer() + 1);
            if (food.lc$timer() >= p.fastRegenTicks()) {
                float spent = Math.min(food.lc$saturation(), 6.0F);
                p.heal(spent / 6.0F);
                food.lc$addExhaustion(p.healCost(spent));
                food.lc$timer(0);
            }
        } else if (allowRegen == ALLOW || allowRegen == DEFAULT && natural && food.lc$food() >= 18 && p.hurt()) {
            food.lc$timer(food.lc$timer() + 1);
            if (food.lc$timer() >= p.regenTicks()) {
                Regen r = p.regen();
                if (!r.cancelled()) {
                    p.heal(r.health());
                    food.lc$addExhaustion(r.exhaustion());
                }
                food.lc$timer(0);
            }
        } else {
            food.lc$timer(0);
        }
        int allowStarvation = p.allowStarvation();
        if (allowStarvation == ALLOW || allowStarvation == DEFAULT && food.lc$food() <= 0) {
            p.starveTimer(p.starveTimer() + 1);
            if (p.starveTimer() >= p.starvationTicks()) {
                Starve s = p.starve();
                if (!s.cancelled()) p.starveHit(s.damage());
                p.starveTimer(0);
            }
        } else {
            p.starveTimer(0);
        }
    }

    /** Runs the patched tick for {@code player} when a tick hook can be called; false leaves the tick to the game. */
    public static boolean tick(Food food, net.minecraft.world.entity.player.Player player) {
        if (!(EXHAUSTION_ALLOWED.active() || EXHAUSTION_LIMIT.active() || EXHAUSTED.active() || REGEN_ALLOWED.active() || REGEN.active()
                || STARVATION_ALLOWED.active() || STARVATION_RATE.active() || STARVE.active())) return false;
        if (!(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return false;
        run(food, new Live(player, legacy, food));
        return true;
    }

    /** The hooks of the places, for a real player. */
    private record Live(net.minecraft.world.entity.player.Player player, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy, Object data)
            implements Player {
        @Override
        public int allowExhaustion() {
            return result(EXHAUSTION_ALLOWED, legacy);
        }

        @Override
        public float exhaustionLimit(float exhaustion) {
            Object r = answer(EXHAUSTION_LIMIT, legacy, exhaustion);
            return r instanceof Number n ? n.floatValue() : 4.0F;
        }

        @Override
        public boolean exhaustedAtLimit() {
            return EXHAUSTED.active();
        }

        @Override
        public Exhausted exhausted(float limit, float exhaustion, float saturation) {
            Object r = answer(EXHAUSTED, legacy, limit, exhaustion);
            if (r == null) {
                boolean peaceful = player.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL;
                return new Exhausted(-limit, saturation > 0.0F ? -1.0F : 0.0F, saturation > 0.0F || peaceful ? 0 : -1, false);
            }
            return new Exhausted(floatOf(r, "deltaExhaustion", -limit), floatOf(r, "deltaSaturation", 0.0F), intOf(r, "deltaHunger", 0), cancelled(r));
        }

        @Override
        public boolean naturalRegeneration() {
            return player.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_NATURAL_REGENERATION);
        }

        @Override
        public boolean hurt() {
            return player.isHurt();
        }

        @Override
        public int fastRegenTicks() {
            // as the game's tick does it under a changed heal rate: the saturated heal runs 8 times as often as the 80-tick one
            int scaled = regenTicks();
            return scaled == 80 ? 10 : scaled == Integer.MAX_VALUE ? scaled : Math.max(1, scaled / 8);
        }

        @Override
        public void heal(float amount) {
            player.heal(amount);
        }

        @Override
        public int allowRegen() {
            return result(REGEN_ALLOWED, legacy);
        }

        @Override
        public int regenTicks() {
            return CoremodSites.HEAL_RATE.listed() ? CoremodSites.healRate(player, 80) : 80;
        }

        @Override
        public float healCost(float exhaustion) {
            return CoremodSitesFood.healCost(player, exhaustion);
        }

        @Override
        public Regen regen() {
            Object r = answer(REGEN, legacy);
            // the game's own heal: 1 health for 6 exhaustion
            return r == null ? new Regen(1.0F, healCost(6.0F), false) : new Regen(floatOf(r, "deltaHealth", 1.0F), floatOf(r, "deltaExhaustion", 6.0F), cancelled(r));
        }

        @Override
        public int allowStarvation() {
            return result(STARVATION_ALLOWED, legacy);
        }

        @Override
        public int starvationTicks() {
            return starvationRate(player, 80);
        }

        @Override
        public Starve starve() {
            Object r = answer(STARVE, legacy);
            if (r != null) return new Starve(floatOf(r, "starveDamage", 1.0F), cancelled(r));
            net.minecraft.world.Difficulty d = player.level().getDifficulty();
            boolean hits = player.getHealth() > 10.0F || d == net.minecraft.world.Difficulty.HARD || player.getHealth() > 1.0F && d == net.minecraft.world.Difficulty.NORMAL;
            return new Starve(1.0F, !hits);
        }

        @Override
        public void starveHit(float damage) {
            player.hurt(player.damageSources().starve(), damage);
        }

        @Override
        public int starveTimer() {
            // the field the coremod added (FoodStats.starveTimer): its own API reads and writes it by reflection, which lands in the same state (CoremodFields)
            return CoremodFields.getInt(data, STARVE_TIMER);
        }

        @Override
        public void starveTimer(int value) {
            CoremodFields.putInt(data, value, STARVE_TIMER);
        }
    }

    /** {@link #STARVATION_RATE}: the ticks between two starvation hits (the game's tick asks it too, FoodDataHealRateMixin). */
    public static int starvationRate(net.minecraft.world.entity.player.Player player, int ticks) {
        if (player.level().isClientSide || !STARVATION_RATE.active()) return ticks;
        return ((Number) STARVATION_RATE.modify(1, EntityBridge.wrap(player), ticks)).intValue();
    }

    /** {@link #HEAL_COST}: the exhaustion a natural heal costs, as the patched {@code 3.0F / (80.0F / rate)} scaled the game's own. */
    public static float healCost(net.minecraft.world.entity.player.Player player, float exhaustion) {
        if (player.level().isClientSide || !HEAL_COST.active()) return exhaustion;
        return exhaustion / (80.0F / ((Number) HEAL_COST.modify(1, EntityBridge.wrap(player), 80)).intValue());
    }

    // ---- eating

    /** The game's FoodData.eat (both forms), first thing: true leaves the food out. {@code modifier}: the 1.7.10 saturation modifier. */
    public static boolean added(Object foodData, int food, float modifier) {
        if (!FOOD_ADDED.active()) return false;
        if (!(CoremodState.ownerOf(foodData) instanceof net.minecraft.world.entity.player.Player player)) return false;
        if (!(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return false;
        Object values = values(FOOD_ADDED.typeOf(1), food, modifier);
        return values != null && FOOD_ADDED.cancels(legacy, values);
    }

    /** The 1.7.10 saturation modifier of a 1.21.1 food (the saturation it gives is food x modifier x 2), as the legacy view of a vanilla food has it. */
    public static float modifier(int nutrition, float saturation) {
        return nutrition <= 0 ? 0.0F : saturation / (2.0F * nutrition);
    }

    /**
     * FoodStats.addStats(food item, stack) as the coremod patched it: the hook picks the food values, they are added (through {@link #added}), and the hook
     * is told what was gained. False when no such hook is listed (the caller adds the item's own values).
     */
    public static boolean eaten(legacyconnector.v1_7_10.net.minecraft.util.FoodStats stats, legacyconnector.v1_7_10.net.minecraft.item.ItemFood item,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, Runnable unchanged) {
        if (!FOOD_VALUES.active() && !FOOD_EATEN.active()) return false;
        if (!(CoremodState.ownerOf(stats.mcc$modern()) instanceof net.minecraft.world.entity.player.Player player)) return false;
        if (!(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return false;
        int hunger = item.getHealAmount(stack);
        float modifier = item.getSaturationModifier(stack);
        Object values = FOOD_VALUES.active() ? answer(FOOD_VALUES, stats, item, stack, legacy) : null;
        boolean same = true;
        if (values != null) {
            int h = intOf(values, "hunger", hunger);
            float m = floatOf(values, "saturationModifier", modifier);
            same = h == hunger && Float.floatToIntBits(m) == Float.floatToIntBits(modifier);
            hunger = h;
            modifier = m;
        } else if (FOOD_EATEN.active()) {
            values = values(FOOD_EATEN.typeOf(3), hunger, modifier);
        }
        int food = stats.getFoodLevel();
        float saturation = stats.getSaturationLevel();
        // the item's own values go the game's way (a vanilla food's exact saturation), changed ones as food and modifier
        if (same && unchanged != null) unchanged.run();
        else stats.addStats(hunger, modifier);
        if (FOOD_EATEN.active()) FOOD_EATEN.fire(stats, item, stack, values, stats.getFoodLevel() - food, stats.getSaturationLevel() - saturation, legacy);
        return true;
    }

    /** Player.eat of a 1.21.1 food: the patched addStats(food item, stack) when the item's legacy view is a food. False: the game adds it. */
    public static boolean eatenModern(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack stack, Runnable original) {
        if (!FOOD_VALUES.active() && !FOOD_EATEN.active()) return false;
        if (!(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return false;
        if (!(ItemBridge.legacyItemOf(stack) instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemFood item)) return false;
        return eaten(legacy.getFoodStats(), item, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack), original);
    }

    /** CakeBlock.eat, in place of feeding the player: true when a hook fed them. */
    public static boolean cake(net.minecraft.world.level.LevelAccessor level, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.entity.player.Player player) {
        if (!CAKE.active() || !(level instanceof net.minecraft.world.level.Level)) return false;
        if (!(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return false;
        return CAKE.stands(BlockBridge.legacyBlock(state), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), legacy);
    }

    /** The peaceful heal: the health to give, or null when a hook called it off. */
    public static Float peacefulHeal(net.minecraft.world.entity.player.Player player, float amount) {
        if (!PEACEFUL_REGEN.active() || !(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return amount;
        Object r = answer(PEACEFUL_REGEN, legacy);
        if (r == null) return amount;
        return cancelled(r) ? null : floatOf(r, "deltaHealth", amount);
    }

    /** LivingEntity.getTicksUsingItem: the length the ticks in use count from ({@code started}: what the use began with, 0 when unknown). */
    public static int useLength(net.minecraft.world.entity.player.Player player, int started, int length) {
        if (started <= 0 || !USE_LENGTH.active() || !(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return length;
        Object r = answer(USE_LENGTH, legacy, started);
        return r instanceof Number n ? n.intValue() : length;
    }

    // ---- helpers

    private static Object answer(Site site, Object... values) {
        if (!site.active()) return null;
        Object[] a = site.answer(values);
        return a == null ? null : a[0];
    }

    private static int result(Site site, Object player) {
        return site.active() ? CoremodSitesPlants.code(answer(site, player)) : DEFAULT;
    }

    static boolean cancelled(Object event) {
        return event instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event e && e.isCanceled();
    }

    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Constructor<?>> MAKERS = new ConcurrentHashMap<>();
    private static final Field NONE;

    static {
        try {
            NONE = CoremodSitesFood.class.getDeclaredField("FIELDS");
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** The public field {@code name} the patched code reads off a hook's answer (null when the answer has none). */
    private static Field field(Object o, String name) {
        Field f = FIELDS.computeIfAbsent(o.getClass().getName() + '.' + name, k -> {
            try {
                return Declared.publicField(o.getClass(), name);
            } catch (NoSuchFieldException e) {
                return NONE;
            }
        });
        return f == NONE ? null : f;
    }

    static float floatOf(Object o, String name, float fallback) {
        Field f = field(o, name);
        try {
            return f == null ? fallback : f.getFloat(o);
        } catch (IllegalAccessException | IllegalArgumentException e) {
            FailedCalls.report(o.getClass(), "a food value could not be read, the game's own is used", e);
            return fallback;
        }
    }

    static int intOf(Object o, String name, int fallback) {
        Field f = field(o, name);
        try {
            return f == null ? fallback : f.getInt(o);
        } catch (IllegalAccessException | IllegalArgumentException e) {
            FailedCalls.report(o.getClass(), "a food value could not be read, the game's own is used", e);
            return fallback;
        }
    }

    /** An object of the hook's parameter type made from food and modifier, as the patched code made it ({@code new T(food, modifier)}), or null. */
    static Object values(Class<?> type, int food, float modifier) {
        if (type == null) return null;
        Constructor<?> c = MAKERS.computeIfAbsent(type, t -> {
            try {
                return Declared.publicConstructor(t, int.class, float.class);
            } catch (NoSuchMethodException e) {
                return CoremodSitesFood.class.getDeclaredConstructors()[0];
            }
        });
        if (c.getDeclaringClass() != type) return null;
        try {
            return c.newInstance(food, modifier);
        } catch (ReflectiveOperationException | RuntimeException e) {
            FailedCalls.report(type, "the food values could not be made, the hook is not asked", e);
            return null;
        }
    }
}
