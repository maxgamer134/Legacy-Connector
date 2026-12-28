package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * 1.19.2's registry-backed command arguments that 1.19.3 folded into {@code ResourceArgument} ({@code ItemEnchantmentArgument},
 * {@code MobEffectArgument}, {@code EntitySummonArgument}; mc-classes.tsv renames them to it). The old factories took no build context, 1.21.1's
 * {@code ResourceArgument.resource(context, registry)} needs one: it is the context of the command registration in progress (mods build their
 * arguments in {@code RegisterCommandsEvent}), else one of the running server's registries.
 */
public final class Commands1192 {
    private Commands1192() {}

    private static volatile CommandBuildContext current;

    /** Keeps the build context of each command registration, before any mod's handler runs. */
    public static void install() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RegisterCommandsEvent e) -> current = e.getBuildContext());
    }

    static CommandBuildContext context() {
        CommandBuildContext context = current;
        if (context != null) return context;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) return CommandBuildContext.simple(server.registryAccess(), server.getWorldData().enabledFeatures());
        throw new IllegalStateException("Legacy Connector: a 1.19.2 command argument was built outside a command registration, with no server running");
    }

    /** {@code ItemEnchantmentArgument.enchantment()}. */
    public static ResourceArgument<Enchantment> enchantment() {
        return ResourceArgument.resource(context(), Registries.ENCHANTMENT);
    }

    /**
     * {@code ItemEnchantmentArgument.getEnchantment(context, name)}: what legacy code holds for the named enchantment (the legacy registry's entry, a
     * mod's replacement of a vanilla one included, else the wrapper of the data-driven entry).
     */
    public static org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment getEnchantment(CommandContext<CommandSourceStack> context, String name)
            throws CommandSyntaxException {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.legacy(ResourceArgument.getEnchantment(context, name));
    }

    /** {@code MobEffectArgument.effect()}. */
    public static ResourceArgument<MobEffect> effect() {
        return ResourceArgument.resource(context(), Registries.MOB_EFFECT);
    }

    /** {@code MobEffectArgument.getEffect(context, name)}. */
    public static MobEffect getEffect(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        return ResourceArgument.getMobEffect(context, name).value();
    }

    /** {@code EntitySummonArgument.id()}. */
    public static ResourceArgument<EntityType<?>> summonableEntity() {
        return ResourceArgument.resource(context(), Registries.ENTITY_TYPE);
    }

    /** {@code EntitySummonArgument.getSummonableEntity(context, name)}: the id of a summonable entity type (1.19.2 answered the id). */
    public static Identifier getSummonableEntity(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        return ResourceArgument.getSummonableEntityType(context, name).key().identifier();
    }
}
