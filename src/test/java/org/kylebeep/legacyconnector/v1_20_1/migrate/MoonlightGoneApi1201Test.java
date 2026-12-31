package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.function.Supplier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

/** The layer's copies of Moonlight members its 1.21.1 build dropped: the shapes the rewritten calls link against, and the fuel item's burn time. */
class MoonlightGoneApi1201Test {
    private static Class<?> fuelItem() throws ClassNotFoundException {
        return Class.forName("org.kylebeep.legacyconnector.v1_20_1.migrate.MoonlightCompat$FuelItem", false, MoonlightGoneApi1201Test.class.getClassLoader());
    }

    @Test
    void theFuelItemHasTheLibrarysConstructorAndBurnTimeOverride() throws Exception {
        Class<?> c = fuelItem();
        assertEquals(Item.class, c.getSuperclass());
        c.getConstructor(Item.Properties.class, Supplier.class);
        assertEquals(int.class, c.getDeclaredMethod("getBurnTime", ItemStack.class, RecipeType.class).getReturnType());
    }

    @Test
    void theFuelItemBurnsAsLongAsItsSupplierSays() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        Class<?> c = fuelItem();
        Field f = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Object unsafe = f.get(null);
        // without the constructor: an Item made after the bootstrap would ask a frozen registry for a holder
        Object item = unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, c);
        Field burnTime = c.getDeclaredField("burnTime");
        burnTime.setAccessible(true);
        burnTime.set(item, (Supplier<Integer>) () -> 2400);
        assertEquals(2400, c.getMethod("getBurnTime", ItemStack.class, RecipeType.class).invoke(item, null, null));
    }

    @Test
    void theRayTracesHaveTheLibrarysShapes() throws Exception {
        MoonlightCompat.class.getMethod("rayTrace", LivingEntity.class, Level.class, ClipContext.Block.class, ClipContext.Fluid.class);
        MoonlightCompat.class.getMethod("rayTrace", Entity.class, Level.class, ClipContext.Block.class, ClipContext.Fluid.class, double.class);
    }
}
