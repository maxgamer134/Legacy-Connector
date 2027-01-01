package org.kylebeep.legacyconnector.compat.applecore;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.EnumAction;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemFood;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.FoodStats;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * AppleCore's hooks for builds that change Minecraft with mixins (3.3 and later, GTNH's line). Its API (events, {@code AppleCoreAPI}) is a library other mods
 * listen to (Nutrition, Serene Seasons, Hunger Overhaul). The older builds patched the game with a coremod whose class of hooks the layer's places call;
 * the newer ones replace whole methods instead (the hunger tick, a plant's random tick), and the modern game does not run those methods. These are the older
 * hooks, over the same API: the loader lists them for a jar that has the API's implementation and no hook class of its own (its AppleCoreHooks1710).
 *
 * <p>No umbrella way: the mixins replace whole methods, and running replaced hunger, cake and plant methods in general would undo the modern game's own rules.
 *
 * <p>{@code FoodStats.addStats(food, saturation)} is not among them: the mixin's handler at the start of that method has a place of its own. The API's
 * classes are only known by name here; every call goes through a handle looked up once. A failure goes to the place, which then does what the game does.
 */
public final class AppleCoreEvents {
    private static final String API = "squeek.applecore.api.";
    private static final ConcurrentHashMap<String, MethodHandle> HANDLES = new ConcurrentHashMap<>();

    private AppleCoreEvents() {}

    // ---- the hunger tick

    public static Event.Result fireAllowExhaustionEvent(EntityPlayer player) throws Throwable {
        return post("hunger.ExhaustionEvent$AllowExhaustion", player).getResult();
    }

    public static float fireExhaustionTickEvent(EntityPlayer player, float exhaustion) throws Throwable {
        return (float) api("accessor", "getMaxExhaustion", player);
    }

    public static Event fireExhaustionMaxEvent(EntityPlayer player, float limit, float exhaustion) throws Throwable {
        return post("hunger.ExhaustionEvent$Exhausted", player, limit, exhaustion);
    }

    public static Event.Result fireAllowRegenEvent(EntityPlayer player) throws Throwable {
        return post("hunger.HealthRegenEvent$AllowRegen", player).getResult();
    }

    public static int fireRegenTickEvent(EntityPlayer player) throws Throwable {
        return (int) api("accessor", "getHealthRegenTickPeriod", player);
    }

    public static Event fireRegenEvent(EntityPlayer player) throws Throwable {
        return post("hunger.HealthRegenEvent$Regen", player);
    }

    public static Event.Result fireAllowStarvation(EntityPlayer player) throws Throwable {
        return post("hunger.StarvationEvent$AllowStarvation", player).getResult();
    }

    public static int fireStarvationTickEvent(EntityPlayer player) throws Throwable {
        return (int) api("accessor", "getStarveDamageTickPeriod", player);
    }

    public static Event fireStarveEvent(EntityPlayer player) throws Throwable {
        return post("hunger.StarvationEvent$Starve", player);
    }

    public static Event firePeacefulRegenEvent(EntityPlayer player) throws Throwable {
        return post("hunger.HealthRegenEvent$PeacefulRegen", player);
    }

    // ---- eating

    public static Object onFoodStatsAdded(FoodStats stats, ItemFood item, ItemStack stack, EntityPlayer player) throws Throwable {
        return api("accessor", "getFoodValuesForPlayer", stack, player);
    }

    public static void onPostFoodStatsAdded(FoodStats stats, ItemFood item, ItemStack stack, Object values, int food, float saturation, EntityPlayer player) throws Throwable {
        post("food.FoodEvent$FoodEaten", player, stack, values, food, saturation);
    }

    public static void onBlockFoodEaten(Block block, World world, EntityPlayer player) throws Throwable {
        Item item = (Item) api("registry", "getItemFromEdibleBlock", block);
        ItemFood proxy = (ItemFood) make("food.ItemFoodProxy", block); // fails on a block that is not one of the API's edible ones, as the original's cast
        handle(API + "food.ItemFoodProxy.onEaten", () -> only(proxy.getClass(), "onEaten", 2)).invoke(proxy, new ItemStack(item), player);
    }

    public static int getItemInUseMaxDuration(EntityPlayer player, int started) {
        EnumAction action = player.getItemInUse().getItemUseAction();
        return action == EnumAction.eat || action == EnumAction.drink ? started : player.getItemInUse().getMaxItemUseDuration();
    }

    // ---- plants

    public static Event.Result fireAllowPlantGrowthEvent(Block block, World world, int x, int y, int z, java.util.Random random) throws Throwable {
        return (Event.Result) api("dispatcher", "validatePlantGrowth", block, world, x, y, z, random);
    }

    public static void fireOnGrowthEvent(Block block, World world, int x, int y, int z, int previousMeta) throws Throwable {
        api("dispatcher", "announcePlantGrowth", block, world, x, y, z, previousMeta);
    }

    public static void fireOnGrowthWithoutMetadataChangeEvent(Block block, World world, int x, int y, int z) throws Throwable {
        api("dispatcher", "announcePlantGrowthWithoutMetadataChange", block, world, x, y, z);
    }

    // ---- the API by name

    private interface Lookup {
        MethodHandle find() throws ReflectiveOperationException;
    }

    private static MethodHandle handle(String key, Lookup lookup) throws ReflectiveOperationException {
        MethodHandle h = HANDLES.get(key);
        if (h == null) HANDLES.put(key, h = lookup.find());
        return h;
    }

    /** {@code AppleCoreAPI.<part>.<method>(values)}. */
    private static Object api(String part, String method, Object... values) throws Throwable {
        Object target = handle(part, () -> MethodHandles.lookup().unreflectGetter(Declared.publicField(type("AppleCoreAPI"), part))).invoke();
        return handle(part + "." + method + "/" + values.length,
                () -> only(type("IAppleCore" + Character.toUpperCase(part.charAt(0)) + part.substring(1)), method, values.length))
                .bindTo(target).invokeWithArguments(values);
    }

    private static Object make(String type, Object... values) throws Throwable {
        return handle("new " + type, () -> {
            for (var c : Declared.publicConstructors(type(type))) if (c.getParameterCount() == values.length) return MethodHandles.lookup().unreflectConstructor(c);
            throw new NoSuchMethodException(API + type + " with " + values.length + " values");
        }).invokeWithArguments(values);
    }

    private static Event post(String type, Object... values) throws Throwable {
        Event event = (Event) make(type, values);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    /** The one public method of that name and number of parameters. */
    private static MethodHandle only(Class<?> owner, String name, int count) throws ReflectiveOperationException {
        for (Method m : Declared.publicMethods(owner)) {
            if (m.getName().equals(name) && m.getParameterCount() == count && !m.isBridge()) return MethodHandles.lookup().unreflect(m);
        }
        throw new NoSuchMethodException(owner.getName() + "." + name + " with " + count + " values");
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        String full = API + name;
        for (var rec : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            if (rec.mainClass == null) continue;
            try {
                return Class.forName(full, true, rec.mainClass.getClassLoader());
            } catch (ClassNotFoundException e) {
                // another mod's loader
            }
        }
        return Class.forName(full);
    }
}
