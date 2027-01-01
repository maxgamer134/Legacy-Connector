package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import org.kylebeep.legacyconnector.v1_20_1.client.EarlyClientExtensions1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Two registrations of client extensions for one object throw, which fails the whole mod loading. Legacy Connector registers extensions
 * for the legacy items it hosts (their Forge item renderers); a modern mod that registers for every item of a kind (vehicle items, ...)
 * then meets a legacy item it also matched, and whichever of the two comes second fails. When one side of such a duplicate is Legacy
 * Connector's, its extension stays (it is only used where the legacy item's model asks for a custom renderer) and nothing throws, so the
 * other mod's listener goes on with its own items. When both are Legacy Connector's (two hosted versions of one mod share a name: the item is the
 * first registration's), the first stays and a warning is logged. Duplicates between other mods still throw as before.
 *
 * <p>During {@code earlyInit} (each block's, item's, effect's and fluid type's own {@code initializeClient} is called once there) a second
 * registration for the same object replaces the first: Forge's consumer only set the object's render properties, so the last {@code accept} won.
 * An item whose {@code initializeClient} calls its superclass's and then accepts its own extensions (a staff subclassing a wand) failed the whole
 * mod loading on NeoForge.
 */
@Mixin(targets = "net.neoforged.neoforge.client.extensions.common.ClientExtensionsManager")
public abstract class ClientExtensionsDuplicateMixin {
    private static boolean legacyconnector$early;

    @Inject(method = "earlyInit", at = @At("HEAD"), require = 0)
    private static void legacyconnector$earlyStart(CallbackInfo ci) {
        legacyconnector$early = true;
    }

    @Inject(method = "earlyInit", at = @At("RETURN"), require = 0)
    private static void legacyconnector$earlyEnd(CallbackInfo ci) {
        legacyconnector$early = false;
    }

    /** A hosted object that already answered while it was built ({@link EarlyClientExtensions1201}) is registered with that answer. */
    @WrapOperation(method = "earlyInit", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/DefaultedRegistry;forEach(Ljava/util/function/Consumer;)V"))
    private static void legacyconnector$blocksAndItems(DefaultedRegistry<?> registry, Consumer<Object> asked, Operation<Void> original) {
        original.call(registry, legacyconnector$unlessAnswered(asked));
    }

    @WrapOperation(method = "earlyInit", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Registry;forEach(Ljava/util/function/Consumer;)V"))
    private static void legacyconnector$effectsAndFluids(Registry<?> registry, Consumer<Object> asked, Operation<Void> original) {
        original.call(registry, legacyconnector$unlessAnswered(asked));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Consumer<Object> legacyconnector$unlessAnswered(Consumer<Object> asked) {
        return object -> {
            Object answer = EarlyClientExtensions1201.taken(object);
            if (answer == null) {
                asked.accept(object);
                return;
            }
            Map map = object instanceof Block ? ClientExtensionsManagerAccess.legacyconnector$blockExtensions()
                    : object instanceof Item ? ClientExtensionsManagerAccess.legacyconnector$itemExtensions()
                    : object instanceof MobEffect ? ClientExtensionsManagerAccess.legacyconnector$mobEffectExtensions()
                    : ClientExtensionsManagerAccess.legacyconnector$fluidTypeExtensions();
            map.put(object, answer);
        };
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(method = "register", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"), require = 0)
    private static Object legacyconnector$keepLegacy(Map target, Object object, Object extensions, Operation<Object> original) {
        Object old = original.call(target, object, extensions);
        if (old == null || old == extensions) return null;
        if (legacyconnector$early) return null; // one object's own initializeClient accepted twice: the last wins, as on Forge
        boolean oldOurs = legacyconnector$ours(old), newOurs = legacyconnector$ours(extensions);
        if (!oldOurs && !newOurs) return old; // not ours: as before
        if (oldOurs && newOurs) {
            target.put(object, old);
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client").warn("Client extensions for {} registered twice by hosted legacy content; the first ({}) kept",
                    object, old.getClass().getName());
            return null;
        }
        if (oldOurs) target.put(object, old);
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client").info("Client extensions for {}: Legacy Connector's legacy renderer kept, {} not used",
                object, (oldOurs ? extensions : old).getClass().getName());
        return null;
    }

    private static boolean legacyconnector$ours(Object extensions) {
        String n = extensions.getClass().getName();
        return n.startsWith("org.kylebeep.legacyconnector.") || n.startsWith("legacyconnector.");
    }
}
