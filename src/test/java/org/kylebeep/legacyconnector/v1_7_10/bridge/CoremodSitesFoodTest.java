package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The hunger places against FoodStats as AppleCore's transformer patched it in 1.7.10 (read off the transformed class): the hook list's keys land on
 * the places, and the patched tick over 1.21.1's food data does what the patched 1.7.10 onUpdate did, for every combination of answers and state.
 */
class CoremodSitesFoodTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final String TICK = "net/minecraft/util/FoodStats.func_75118_a(Lnet/minecraft/entity/player/EntityPlayer;)V#";
    private static final String P = "(Lnet/minecraft/entity/player/EntityPlayer;)";
    private static final String RESULT = "Lcpw/mods/fml/common/eventhandler/Event$Result;";
    private static final String EAT = "net/minecraft/util/FoodStats.func_151686_a(Lnet/minecraft/item/ItemFood;Lnet/minecraft/item/ItemStack;)V#";

    /** The lines AppleCore 3.1.1 (1.7.10) gets in the loader's hook list: key, hook, descriptor. */
    private static final String[][] APPLECORE = {
        {TICK + "after:putfield net/minecraft/util/FoodStats.field_75124_e I", "fireAllowExhaustionEvent", P + RESULT},
        {TICK + "const:4.0", "fireExhaustionTickEvent", "(Lnet/minecraft/entity/player/EntityPlayer;F)F"},
        {TICK + "after:fcmpl", "fireExhaustionMaxEvent", "(Lnet/minecraft/entity/player/EntityPlayer;FF)Lsqueek/applecore/api/hunger/ExhaustionEvent$Exhausted;"},
        {TICK + "after:putfield net/minecraft/util/FoodStats.field_75127_a I", "fireAllowRegenEvent", P + RESULT},
        {TICK + "replace:func_70691_i(F)V", "fireRegenEvent", P + "Lsqueek/applecore/api/hunger/HealthRegenEvent$Regen;"},
        {TICK + "after:goto", "fireAllowStarvation", P + RESULT},
        {TICK + "const:80@2", "fireStarvationTickEvent", P + "I"},
        {TICK + "replace:func_110143_aJ()F", "fireStarveEvent", P + "Lsqueek/applecore/api/hunger/StarvationEvent$Starve;"},
        {"net/minecraft/util/FoodStats.func_75122_a(IF)V#after:iload 1", "fireFoodStatsAdditionEvent",
            "(Lnet/minecraft/entity/player/EntityPlayer;Lsqueek/applecore/api/food/FoodValues;)Z"},
        {EAT + "replace:func_150905_g(Lnet/minecraft/item/ItemStack;)I", "onFoodStatsAdded",
            "(Lnet/minecraft/util/FoodStats;Lnet/minecraft/item/ItemFood;Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/EntityPlayer;)Lsqueek/applecore/api/food/FoodValues;"},
        {EAT + "replace:func_150906_h(Lnet/minecraft/item/ItemStack;)F", "onPostFoodStatsAdded",
            "(Lnet/minecraft/util/FoodStats;Lnet/minecraft/item/ItemFood;Lnet/minecraft/item/ItemStack;Lsqueek/applecore/api/food/FoodValues;IFLnet/minecraft/entity/player/EntityPlayer;)V"},
        {"net/minecraft/block/BlockCake.func_150036_b(Lnet/minecraft/world/World;IIILnet/minecraft/entity/player/EntityPlayer;)V#replace:func_71024_bL()Lnet/minecraft/util/FoodStats;",
            "onBlockFoodEaten", "(Lnet/minecraft/block/Block;Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;)V"},
        {"net/minecraft/entity/player/EntityPlayer.func_70636_d()V#const:1", "firePeacefulRegenEvent", P + "Lsqueek/applecore/api/hunger/HealthRegenEvent$PeacefulRegen;"},
        {"net/minecraft/entity/player/EntityPlayer.func_71057_bx()I#replace:func_77988_m()I", "getItemInUseMaxDuration", "(Lnet/minecraft/entity/player/EntityPlayer;I)I"},
    };

    @Test
    void appleCoresFoodHooksLandOnThePlaces() throws Exception {
        CoremodHookIndex index = new CoremodHookIndex();
        for (String[] l : APPLECORE) index.add(l[0] + "\tsqueek/applecore/asm/Hooks\t" + l[1] + "\t" + l[2]);
        String[] places = {"EXHAUSTION_ALLOWED", "EXHAUSTION_LIMIT", "EXHAUSTED", "REGEN_ALLOWED", "REGEN", "STARVATION_ALLOWED", "STARVATION_RATE", "STARVE",
            "FOOD_ADDED", "FOOD_VALUES", "FOOD_EATEN", "CAKE", "PEACEFUL_REGEN", "USE_LENGTH"};
        for (int i = 0; i < places.length; i++) {
            Set<CoremodSites.Listed> earlier = Collections.newSetFromMap(new IdentityHashMap<>());
            // the starvation rate asks for the second 80 only ("=": that occurrence)
            String key = places[i].equals("STARVATION_RATE") ? "^=" + APPLECORE[i][0] : APPLECORE[i][0];
            List<String> taken = index.take(new String[] {key}, earlier).stream().map(CoremodSites.Listed::name).toList();
            assertEquals(List.of(APPLECORE[i][1]), taken, places[i]);
            // the place itself was built with that key
            var site = CoremodSitesFood.class.getField(places[i]);
            assertEquals(CoremodSites.Site.class, site.getType(), places[i]);
        }
    }

    @Test
    void eachEightyOfTheTickHasItsOwnPlace() {
        // a coremod that patches both 80s of onUpdate (heal rate, starvation rate) has one hook at each; the heal rate place took both before
        CoremodHookIndex index = new CoremodHookIndex();
        index.add(TICK + "const:80\tmod/Hooks\thealRate\t(Lnet/minecraft/entity/player/EntityPlayer;I)I");
        index.add(TICK + "const:80@2\tmod/Hooks\tstarveRate\t(Lnet/minecraft/entity/player/EntityPlayer;I)I");
        Set<CoremodSites.Listed> earlier = Collections.newSetFromMap(new IdentityHashMap<>());
        assertEquals(List.of("healRate"), index.take(new String[] {"=" + TICK + "const:80"}, earlier).stream().map(CoremodSites.Listed::name).toList());
        assertEquals(List.of("starveRate"), index.take(new String[] {"=" + TICK + "const:80@2"}, earlier).stream().map(CoremodSites.Listed::name).toList());
    }

    /**
     * The superhero coremods' two lines: the heal rate for the first 80, and once more in {@code 3.0F / (80.0F / rate)} behind the heal's exhaustion. The
     * earlier key of the second is the starvation hit's 80: starvation then ran at the heal rate, and the heals cost the full price.
     */
    @Test
    void aHealRateAskedForTheExhaustionIsNotTheStarvationRate() throws Exception {
        CoremodHookIndex index = new CoremodHookIndex();
        index.add(TICK + "const:80\tmod/Hooks\thealRate\t(Lnet/minecraft/entity/player/EntityPlayer;I)I");
        index.add(TICK + "after:ldc 3.0\tmod/Hooks\thealRate\t(Lnet/minecraft/entity/player/EntityPlayer;I)I\t\t\t" + TICK + "const:80@2");
        var keys = CoremodSites.Site.class.getDeclaredField("keys");
        keys.setAccessible(true);
        Map<String, Integer> taken = new java.util.TreeMap<>();
        for (var place : Map.of("heal rate", CoremodSites.HEAL_RATE, "starvation rate", CoremodSitesFood.STARVATION_RATE, "heal cost", CoremodSitesFood.HEAL_COST).entrySet()) {
            Set<CoremodSites.Listed> earlier = Collections.newSetFromMap(new IdentityHashMap<>());
            taken.put(place.getKey(), index.take((String[]) keys.get(place.getValue()), earlier).size());
        }
        assertEquals(Map.of("heal rate", 1, "starvation rate", 0, "heal cost", 1), taken);
    }

    @Test
    void theSaturatedHealOfThePatchedTickCostsByTheRateToo() {
        World w = new World();
        w.food = 20;
        w.saturation = 6.0F;
        w.natural = w.hurt = true;
        w.timer = 9;
        w.costScale = 0.25F;
        CoremodSitesFood.run(w, w);
        assertEquals(1.0F, w.healed);
        assertEquals(1.5F, w.exhaustionAdded);
    }

    /** A food value object of a hunger mod's own API: made from food and modifier, read back by field. */
    public static final class Values {
        public int hunger;
        public float saturationModifier;

        public Values(int hunger, float saturationModifier) {
            this.hunger = hunger;
            this.saturationModifier = saturationModifier;
        }
    }

    @Test
    void foodValuesAreMadeAndReadAsThePatchedCodeDid() {
        Object v = CoremodSitesFood.values(Values.class, 4, 0.3F);
        assertEquals(4, CoremodSitesFood.intOf(v, "hunger", -1));
        assertEquals(0.3F, CoremodSitesFood.floatOf(v, "saturationModifier", -1));
        assertEquals(7, CoremodSitesFood.intOf(v, "nothing", 7));
        assertNull(CoremodSitesFood.values(String.class, 1, 1.0F));
        // a vanilla food's saturation as a 1.7.10 modifier, and back the way the game makes it (food x modifier x 2)
        assertEquals(0.3F, CoremodSitesFood.modifier(4, 2.4F));
        assertEquals(2.4F, net.minecraft.world.food.FoodConstants.saturationByModifier(4, CoremodSitesFood.modifier(4, 2.4F)));
    }

    // ---- the tick

    /** One state of the food data and the player, and the answers of the hooks. */
    private static final class World implements CoremodSitesFood.Food, CoremodSitesFood.Player {
        int food, timer, starveTimer, lastFood = -1;
        float saturation, exhaustion;
        boolean natural, hurt;
        int allowE, allowR, allowS;
        float limit = 4.0F;
        boolean exCancelled, regenCancelled, starveCancelled;
        int regenTicks = 80, starveTicks = 80;
        float costScale = 1.0F;
        float healed;
        float hit = -1;
        float exhaustionAdded;
        int asked;

        @Override public int lc$food() { return food; }
        @Override public void lc$food(int v) { food = v; }
        @Override public float lc$saturation() { return saturation; }
        @Override public void lc$saturation(float v) { saturation = v; }
        @Override public float lc$exhaustion() { return exhaustion; }
        @Override public void lc$exhaustion(float v) { exhaustion = v; }
        @Override public int lc$timer() { return timer; }
        @Override public void lc$timer(int v) { timer = v; }
        @Override public void lc$lastFood(int v) { lastFood = v; }
        @Override public void lc$addExhaustion(float v) { exhaustionAdded += v; }
        @Override public int allowExhaustion() { asked++; return allowE; }
        @Override public float exhaustionLimit(float e) { return limit; }
        @Override public boolean exhaustedAtLimit() { return true; }
        // the hunger mod's default answer: -limit exhaustion, then saturation first, else food (not on peaceful)
        @Override public CoremodSitesFood.Exhausted exhausted(float l, float e, float s) { return new CoremodSitesFood.Exhausted(-l, s > 0 ? -1 : 0, s > 0 ? 0 : -1, exCancelled); }
        @Override public boolean naturalRegeneration() { return natural; }
        @Override public boolean hurt() { return hurt; }
        @Override public int fastRegenTicks() { return 10; }
        @Override public void heal(float a) { healed += a; }
        @Override public int allowRegen() { asked++; return allowR; }
        @Override public int regenTicks() { return regenTicks; }
        @Override public float healCost(float e) { return e * costScale; }
        @Override public CoremodSitesFood.Regen regen() { return new CoremodSitesFood.Regen(1.0F, 3.0F, regenCancelled); }
        @Override public int allowStarvation() { asked++; return allowS; }
        @Override public int starvationTicks() { return starveTicks; }
        @Override public CoremodSitesFood.Starve starve() { return new CoremodSitesFood.Starve(1.0F, starveCancelled); }
        @Override public void starveHit(float d) { hit = d; }
        @Override public int starveTimer() { return starveTimer; }
        @Override public void starveTimer(int v) { starveTimer = v; }

        World copy() {
            World w = new World();
            w.food = food; w.timer = timer; w.starveTimer = starveTimer; w.saturation = saturation; w.exhaustion = exhaustion; w.natural = natural; w.hurt = hurt;
            w.allowE = allowE; w.allowR = allowR; w.allowS = allowS; w.exCancelled = exCancelled; w.regenCancelled = regenCancelled; w.starveCancelled = starveCancelled;
            w.regenTicks = regenTicks; w.starveTicks = starveTicks;
            return w;
        }

        String state() {
            return "food " + food + " sat " + saturation + " exh " + exhaustion + " timer " + timer + " starve " + starveTimer + " last " + lastFood + " healed " + healed
                    + " hit " + hit + " exhAdded " + exhaustionAdded + " asked " + asked;
        }
    }

    private static final int A = CoremodSitesFood.ALLOW, D = CoremodSitesFood.DEFAULT, N = CoremodSitesFood.DENY;

    /** FoodStats.onUpdate of 1.7.10 as the hunger coremod's transformer left it, instruction by instruction (the 1.21.1 tick's saturated heal aside). */
    private static void patched1710(World w) {
        w.lastFood = w.food;
        int allowE = w.allowExhaustion();
        float limit = w.exhaustionLimit(w.exhaustion);
        if (allowE == A || allowE == D && w.exhaustion >= limit) {
            CoremodSitesFood.Exhausted e = w.exhausted(limit, w.exhaustion, w.saturation);
            w.exhaustion += e.exhaustion();
            if (!e.cancelled()) {
                w.saturation = Math.max(w.saturation + e.saturation(), 0.0F);
                w.food = Math.max(w.food + e.hunger(), 0);
            }
        }
        int allowR = w.allowRegen();
        if (allowR == A || allowR == D && w.natural && w.food >= 18 && w.hurt) {
            w.timer++;
            if (w.timer >= w.regenTicks()) {
                CoremodSitesFood.Regen r = w.regen();
                if (!r.cancelled()) {
                    w.heal(r.health());
                    w.lc$addExhaustion(r.exhaustion());
                }
                w.timer = 0;
            }
        } else {
            w.timer = 0;
        }
        int allowS = w.allowStarvation();
        if (allowS == A || allowS == D && w.food <= 0) {
            w.starveTimer++;
            if (w.starveTimer >= w.starvationTicks()) {
                CoremodSitesFood.Starve s = w.starve();
                if (!s.cancelled()) w.starveHit(s.damage());
                w.starveTimer = 0;
            }
        } else {
            w.starveTimer = 0;
        }
    }

    @Test
    void thePatchedTickOver1211FoodDataIsThePatched1710One() {
        int cases = 0;
        int[] answers = {N, D, A};
        for (int food : new int[] {0, 1, 17, 18, 20}) for (float sat : new float[] {0.0F, 0.5F, 3.0F}) for (float exh : new float[] {0.0F, 3.9F, 4.0F, 4.5F})
            for (int timer : new int[] {0, 79}) for (int starve : new int[] {0, 79}) for (boolean natural : new boolean[] {false, true})
                for (boolean hurt : new boolean[] {false, true}) for (int e : answers) for (int r : answers) for (int s : answers)
                    for (int cancel = 0; cancel < 8; cancel++) {
                        World w = new World();
                        w.food = food; w.saturation = sat; w.exhaustion = exh; w.timer = timer; w.starveTimer = starve; w.natural = natural; w.hurt = hurt;
                        w.allowE = e; w.allowR = r; w.allowS = s;
                        w.exCancelled = (cancel & 1) != 0; w.regenCancelled = (cancel & 2) != 0; w.starveCancelled = (cancel & 4) != 0;
                        World expected = w.copy();
                        World actual = w.copy();
                        patched1710(expected);
                        CoremodSitesFood.run(actual, actual);
                        // the exhaustion step may leave the food data where 1.21.1 heals on saturation, a branch 1.7.10 did not have (checked below)
                        boolean fast = expected.natural && expected.saturation > 0.0F && expected.hurt && expected.food >= 20;
                        if (fast) continue;
                        assertEquals(expected.state(), actual.state(), w.state() + " answers " + e + " " + r + " " + s + " cancel " + cancel);
                        cases++;
                    }
        assertEquals(true, cases > 10000, "cases " + cases);
    }

    @Test
    void theSaturatedHealOf1211StaysTheGames() {
        World w = new World();
        w.food = 20; w.saturation = 4.0F; w.natural = true; w.hurt = true; w.timer = 9; w.allowR = N;
        CoremodSitesFood.run(w, w);
        // 1.21.1: every 10 ticks, health = spent / 6 for spent = min(saturation, 6) exhaustion; the hook still was asked (as 1.7.10 asked every tick)
        assertEquals(4.0F / 6.0F, w.healed, 1e-6);
        assertEquals(4.0F, w.exhaustionAdded, 1e-6);
        assertEquals(0, w.timer);
        assertEquals(3, w.asked);
    }
}
