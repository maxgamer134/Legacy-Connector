package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Iterator;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

/**
 * Argument and result adapters of the bridges in forward/1.20.1/mc-bridges.tsv ("B3 overrides"): a mod's 1.20.1 override is called from the
 * 1.21.1-shaped method with its old arguments, and its answer goes back in the 1.21.1 type.
 */
public final class OverrideBridges1201 {
    private OverrideBridges1201() {}

    /** {@code LivingEntity.getAttributeValue(Holder)}: the 1.20.1 override took the attribute itself. */
    public static Attribute attributeOf(Holder<Attribute> holder) {
        return holder == null ? null : holder.value();
    }

    /** {@code Entity.getTeam()}: 1.20.1 answered a {@code Team}; every team a scoreboard holds is a {@code PlayerTeam}. */
    public static PlayerTeam playerTeam(Team team) {
        return team instanceof PlayerTeam player ? player : null;
    }

    /** {@code Equipable.getEquipSound()}: 1.20.1 answered the sound event; registered sounds keep their registry holder. */
    public static Holder<SoundEvent> soundHolder(SoundEvent sound) {
        return sound == null ? null : BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
    }

    /** {@code ClientChunkCache.drop(ChunkPos)}: the 1.20.1 override took the chunk coordinates. */
    public static int chunkX(ChunkPos pos) {
        return pos.x();
    }

    public static int chunkZ(ChunkPos pos) {
        return pos.z();
    }

    /** {@code PlaceRecipe.addItemToSlot(item, ...)}: 1.20.1 handed the ingredient iterator, from which the override took the next one. */
    public static <T> Iterator<T> iteratorOf(T item) {
        return java.util.List.of(item).iterator();
    }

    /**
     * {@code ChangeOverTimeBlock.changeOverTime} of a class that overrides 1.20.1's {@code applyChangeOverTime}: 1.20.1's {@code onRandomTick}, the same
     * chance roll 1.21.1 makes, then the mod's own step (a copper door that ages both halves, a hopper that keeps its contents).
     */
    public static void changeOverTime(Object block, net.minecraft.world.level.block.state.BlockState state, net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos pos, net.minecraft.util.RandomSource random) {
        if (random.nextFloat() < 0.05688889F) ((LegacyChangeOverTime) block).applyChangeOverTime(state, level, pos, random);
    }

    /**
     * {@code IItemExtension.getFoodProperties(stack, entity)} of a class that overrides 1.20.1's {@code isEdible()} or {@code getFoodProperties()}: Forge
     * 1.20.1's default answered {@code getFoodProperties()}, and eating asked {@code isEdible()} first. 1.21.1 reads the food component only, so an item
     * that was food by its overrides alone could not be eaten (and one whose isEdible() said no still could).
     */
    public static net.minecraft.world.food.FoodProperties foodProperties(Object item, net.minecraft.world.item.ItemStack stack,
            net.minecraft.world.entity.LivingEntity entity) {
        if (item instanceof LegacyEdible edible && !edible.isEdible()) return null;
        if (item instanceof LegacyFoodSource source) {
            net.minecraft.world.food.FoodProperties food = source.getFoodProperties();
            if (food != null) return food;
        }
        return stack.get(net.minecraft.core.component.DataComponents.FOOD);
    }

    /**
     * {@code DispenserBlockEntity.insertItem(stack)} of a class that overrides 1.20.1's {@code addItem(stack)}: that put the whole stack into a free
     * slot and answered the slot, or -1 when none was free. The 1.21.1 answer is what is left: nothing once the stack went in, else the stack.
     */
    public static net.minecraft.world.item.ItemStack insertItem(Object dispenser, net.minecraft.world.item.ItemStack stack) {
        return ((LegacyDispenserAdd) dispenser).addItem(stack) < 0 ? stack : net.minecraft.world.item.ItemStack.EMPTY;
    }

    /** {@code Entity.igniteForTicks(ticks)}: the 1.20.1 override of {@code setSecondsOnFire(seconds)}, rounded up so a short fire still counts. */
    public static int secondsOfTicks(int ticks) {
        return ticks <= 0 ? ticks : (ticks + 19) / 20;
    }
}
