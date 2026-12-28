package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.extensions.IPlayerExtension;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;

/**
 * Forge's {@code IForgePlayer}: how far a player reaches, and whether something is in reach (bodies read in Forge 47.4 and 40.3). 1.21.1 has the ranges as
 * attributes and asks them in {@code Player}. {@code PlayerReach1201Mixin} gives every player this interface, mods' mixins into Forge's methods apply here
 * ({@code mixin-targets.tsv}), and the game's own questions come here: a scaling mod multiplies the range, one with moving blocks measures to where they are.
 */
public interface ForgeReach1201 extends IPlayerExtension {
    Identifier CREATIVE_BLOCK = Identifier.withDefaultNamespace("creative_mode_block_range"), CREATIVE_ENTITY = Identifier.withDefaultNamespace("creative_mode_entity_range");

    private Player self() {
        return (Player) (Object) this;
    }

    /** 1.18.2 and 1.19.2's name of {@link #getBlockReach()}. */
    default double getReachDistance() {
        return self().getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
    }

    /** 1.18.2 and 1.19.2's name of {@link #getEntityReach()}. */
    default double getAttackRange() {
        return self().getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
    }

    default double getBlockReach() {
        return getReachDistance();
    }

    default double getEntityReach() {
        return getAttackRange();
    }

    default boolean canReach(Vec3 pos, double padding) {
        return self().getEyePosition().closerThan(pos, getEntityReach() + padding);
    }

    default boolean canReach(Entity entity, double padding) {
        return isCloseEnough(entity, getEntityReach() + padding);
    }

    default boolean canReachRaw(Entity entity, double padding) {
        return isCloseEnough(entity, valueWithoutCreative(self(), Attributes.ENTITY_INTERACTION_RANGE) + padding);
    }

    default boolean canReach(BlockPos pos, double padding) {
        double reach = getBlockReach() + padding;
        return self().getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= reach * reach;
    }

    default boolean canReachRaw(BlockPos pos, double padding) {
        double reach = valueWithoutCreative(self(), Attributes.BLOCK_INTERACTION_RANGE) + padding;
        return self().getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= reach * reach;
    }

    @Override
    default boolean isCloseEnough(Entity entity, double distance) {
        return IPlayerExtension.super.isCloseEnough(entity, distance);
    }

    static ForgeReach1201 of(Player player) {
        return (ForgeReach1201) (Object) player;
    }

    /** {@code range}, the game's answer (and a modern mod's hook there), with what Forge's method answers beyond it. */
    static double blockRange(Player player, double range) {
        return with(range, player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), of(player).getBlockReach());
    }

    static double entityRange(Player player, double range) {
        return with(range, player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), of(player).getEntityReach());
    }

    static double with(double range, double plain, double forge) {
        return forge == plain ? range : range == plain ? forge : range + (forge - plain);
    }

    /** Whether the server lets the player use or dig that block: Forge asked {@code canReach(pos, 1.5)}. The game's answer stays when no old mod hooks the question. */
    static boolean blockInReach(Player player, BlockPos pos, boolean game) {
        return LegacyHookTargets.hooksAny(HOOKED, Set.of("canReach")) ? of(player).canReach(pos, 1.5D) : game;
    }

    /** The same for an entity: Forge asked {@code canReach(entity, 3)}. */
    static boolean entityInReach(Player player, Entity entity, boolean game) {
        return LegacyHookTargets.hooksAny(HOOKED, Set.of("canReach", "isCloseEnough")) ? of(player).canReach(entity, 3.0D) : game;
    }

    /**
     * Whether an open menu's block is near enough: 1.20.1's menus asked {@code player.distanceToSqr(centre) <= 64}, which mods hook for blocks that are seen elsewhere
     * than they lie; 1.21.1 measures from the eyes to the block's box. Asked beside the game's own question, only when an old mod hooks the distance.
     */
    static boolean menuInReach(Player player, BlockPos pos) {
        return LegacyHookTargets.hooksAny("net/minecraft/world/entity/Entity", Set.of("distanceToSqr"))
                && player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    /** This interface as {@code LegacyHookTargets} names it. */
    String HOOKED = "org/kylebeep/legacyconnector/v1_20_1/migrate/ForgeReach1201";

    /**
     * What an old mod reads from a reach attribute: 1.21.1 puts a creative player's longer reach into the attribute, up to 1.20.4 the game or Forge's methods added it
     * to the value, so a mod that does that itself counted it twice.
     */
    static double valueWithoutCreative(LivingEntity entity, Holder<Attribute> attribute) {
        Identifier creative = attribute.is(Attributes.BLOCK_INTERACTION_RANGE.unwrapKey().orElseThrow()) ? CREATIVE_BLOCK
                : attribute.is(Attributes.ENTITY_INTERACTION_RANGE.unwrapKey().orElseThrow()) ? CREATIVE_ENTITY : null;
        AttributeInstance held = creative == null || !(entity instanceof Player) ? null : entity.getAttribute(attribute);
        return held == null || held.getModifier(creative) == null ? entity.getAttributeValue(attribute) : without(held, creative);
    }

    /** {@code AttributeInstance.calculateValue} without one modifier. */
    static double without(AttributeInstance held, Identifier left) {
        double base = held.getBaseValue(), value, total = 1.0D, share = 0.0D;
        for (AttributeModifier m : held.getModifiers()) {
            if (m.id().equals(left)) continue;
            switch (m.operation()) {
                case ADD_VALUE -> base += m.amount();
                case ADD_MULTIPLIED_BASE -> share += m.amount();
                case ADD_MULTIPLIED_TOTAL -> total *= 1.0D + m.amount();
            }
        }
        value = base * (1.0D + share) * total;
        return held.getAttribute().value().sanitizeValue(value);
    }
}
