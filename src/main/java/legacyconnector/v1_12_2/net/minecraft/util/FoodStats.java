package legacyconnector.v1_12_2.net.minecraft.util;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;

/**
 * A player's hunger: a view over the modern player's food data (the same rules), or plain values for a standalone instance.
 * The fields mods read directly are phantom fields answered from the modern data.
 */
public class FoodStats {
    private net.minecraft.world.food.FoodData modern;

    /** Phantom fields: accesses are redirected to the {@code mcc$get$}/{@code mcc$set$} accessors below. */
    @Deprecated
    public int foodLevel;
    @Deprecated
    public float foodSaturationLevel;
    @Deprecated
    public float foodExhaustionLevel;
    @Deprecated
    public int foodTimer;
    @Deprecated
    public int prevFoodLevel;

    /** A mod's own food stats: its modern food data passes eating and the tick to the mod's overrides. */
    public FoodStats() {
        this.modern = new org.kylebeep.legacyconnector.v1_12_2.entity.LegacyFoodData1122(this);
    }

    protected FoodStats(net.minecraft.world.food.FoodData modern) {
        this.modern = modern;
    }

    /** The legacy view of a modern player's food data. */
    public static FoodStats mcc$of(net.minecraft.world.food.FoodData modern) {
        if (modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.LegacyFoodData1122 own) return own.owner();
        return new FoodStats(modern);
    }

    /** The player's world was left: the numbers stay as they are, the player's own food data (which knows the player) goes. A mod's own food data stays. */
    public final void mcc$left() {
        if (modern.getClass() != net.minecraft.world.food.FoodData.class) return;
        net.minecraft.nbt.CompoundTag now = new net.minecraft.nbt.CompoundTag();
        modern.addAdditionalSaveData(now);
        net.minecraft.world.food.FoodData last = new net.minecraft.world.food.FoodData();
        last.readAdditionalSaveData(now);
        modern = last;
    }

    /** Another player of the game stands behind the object again: its food data takes the numbers. A mod's own food data stays. */
    public final void mcc$entered(net.minecraft.world.food.FoodData game) {
        if (modern.getClass() != net.minecraft.world.food.FoodData.class) return;
        net.minecraft.nbt.CompoundTag now = new net.minecraft.nbt.CompoundTag();
        modern.addAdditionalSaveData(now);
        game.readAdditionalSaveData(now);
        modern = game;
    }

    public net.minecraft.world.food.FoodData mcc$modern() {
        return modern;
    }

    public static int mcc$get$foodLevel(FoodStats s) {
        return s.modern.getFoodLevel();
    }

    public static void mcc$set$foodLevel(FoodStats s, int v) {
        s.modern.setFoodLevel(v);
    }

    public static float mcc$get$foodSaturationLevel(FoodStats s) {
        return s.modern.getSaturationLevel();
    }

    public static void mcc$set$foodSaturationLevel(FoodStats s, float v) {
        s.modern.setSaturation(v);
    }

    public static float mcc$get$foodExhaustionLevel(FoodStats s) {
        return s.modern.getExhaustionLevel();
    }

    public static void mcc$set$foodExhaustionLevel(FoodStats s, float v) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        s.modern.addAdditionalSaveData(tag);
        tag.putFloat("foodExhaustionLevel", v);
        s.modern.readAdditionalSaveData(tag);
    }

    public static int mcc$get$foodTimer(FoodStats s) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        s.modern.addAdditionalSaveData(tag);
        return tag.getInt("foodTickTimer");
    }

    public static void mcc$set$foodTimer(FoodStats s, int v) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        s.modern.addAdditionalSaveData(tag);
        tag.putInt("foodTickTimer", v);
        s.modern.readAdditionalSaveData(tag);
    }

    public static int mcc$get$prevFoodLevel(FoodStats s) {
        return s.modern.getLastFoodLevel();
    }

    /** The modern game records the previous level itself at the start of each tick. */
    public static void mcc$set$prevFoodLevel(FoodStats s, int v) {
    }

    public void addStats(int foodLevelIn, float foodSaturationModifier) {
        // coremod hook site (no-op unless listed): FoodData.eat is the place (FoodDataGame1122Mixin, CoremodSitesGame1122.FOOD_ADDITION)
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.feed(this, modern, foodLevelIn, foodSaturationModifier);
    }

    public void addStats(legacyconnector.v1_12_2.net.minecraft.item.ItemFood foodItem, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        // coremod hook site (no-op unless listed)
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.foodListed() && org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.foodStatsAdded(this, foodItem, stack)) return;
        addStats(foodItem.getHealAmount(stack), foodItem.getSaturationModifier(stack));
    }

    public void onUpdate(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        if (player != null && player.mcc$player() != null) modern.tick(player.mcc$player());
    }

    public void readNBT(NBTTagCompound compound) {
        if (compound.hasKey("foodLevel", 99)) modern.readAdditionalSaveData(compound.mcc$modern());
    }

    public void writeNBT(NBTTagCompound compound) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        modern.addAdditionalSaveData(tag);
        for (String key : tag.getAllKeys()) compound.setTag(key, legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase.mcc$wrap(tag.get(key), null));
    }

    public int getFoodLevel() {
        return modern.getFoodLevel();
    }

    public boolean needFood() {
        return modern.needsFood();
    }

    public void addExhaustion(float exhaustion) {
        modern.addExhaustion(exhaustion);
    }

    public float getSaturationLevel() {
        return modern.getSaturationLevel();
    }

    public void setFoodLevel(int foodLevelIn) {
        modern.setFoodLevel(foodLevelIn);
    }

    public void setFoodSaturationLevel(float foodSaturationLevelIn) {
        modern.setSaturation(foodSaturationLevelIn);
    }
}
