package org.kylepitcock.legacyconnector.mixin;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.16.5–1.20.1 mods subclassed {@link SpawnEggItem} passing {@code null} as the {@link EntityType} to {@code super(null, ...)} and supplied the real
 * type lazily by overriding {@code getType(CompoundTag)}. In 1.21.1, {@code SpawnEggItem.getType(ItemStack)} replaced {@code getType(CompoundTag)} and
 * {@code requiredFeatures()} dereferences {@code getDefaultType()} unconditionally. This mixin bridges legacy {@code getType(CompoundTag)} overrides to
 * both {@code getType(ItemStack)} and {@code getDefaultType()}, and guards {@code requiredFeatures()} if the type is still null.
 */
@Mixin(SpawnEggItem.class)
public abstract class SpawnEggRequiredFeaturesMixin {
    @Unique
    private static final Map<Class<?>, Optional<Method>> LEGACY_GET_TYPE = new ConcurrentHashMap<>();

    @Shadow
    public abstract EntityType<?> getDefaultType();

    @Unique
    private static Method legacyconnector$legacyGetTypeMethod(Class<?> cls) {
        return LEGACY_GET_TYPE.computeIfAbsent(cls, c -> {
            for (Class<?> k = c; k != null && k != SpawnEggItem.class && k != Object.class; k = k.getSuperclass()) {
                try {
                    Method m = k.getDeclaredMethod("getType", CompoundTag.class);
                    if (EntityType.class.isAssignableFrom(m.getReturnType())) {
                        m.setAccessible(true);
                        return Optional.of(m);
                    }
                } catch (NoSuchMethodException | RuntimeException ignored) {
                }
            }
            return Optional.empty();
        }).orElse(null);
    }

    @Unique
    private EntityType<?> legacyconnector$invokeLegacyGetType(CompoundTag tag) {
        Method m = legacyconnector$legacyGetTypeMethod(this.getClass());
        if (m == null) return null;
        try {
            return (EntityType<?>) m.invoke(this, tag);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Inject(method = "getDefaultType", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$legacyDefaultType(CallbackInfoReturnable<EntityType<?>> cir) {
        if (cir.getReturnValue() == null) {
            EntityType<?> legacy = legacyconnector$invokeLegacyGetType(null);
            if (legacy != null) cir.setReturnValue(legacy);
        }
    }

    @Inject(method = "getType", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$legacyGetType(ItemStack stack, CallbackInfoReturnable<EntityType<?>> cir) {
        Method m = legacyconnector$legacyGetTypeMethod(this.getClass());
        if (m == null) return;
        CompoundTag tag = null;
        if (stack != null) {
            CustomData entityData = stack.getOrDefault(DataComponents.ENTITY_DATA, CustomData.EMPTY);
            if (!entityData.isEmpty()) {
                CompoundTag wrapper = new CompoundTag();
                wrapper.put("EntityTag", entityData.copyTag());
                tag = wrapper;
            }
        }
        EntityType<?> legacy = legacyconnector$invokeLegacyGetType(tag);
        if (legacy != null) cir.setReturnValue(legacy);
    }

    @Inject(method = "requiredFeatures", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$nullDefaultTypeSafe(CallbackInfoReturnable<FeatureFlagSet> cir) {
        if (this.getDefaultType() == null) {
            cir.setReturnValue(FeatureFlagSet.of());
        }
    }
}
