package org.kylebeep.legacyconnector.compat.fabric;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The {@code reach-entity-attributes} library, which many Fabric mods nest. Its two attributes are blocks added to how far a player reaches, applied by
 * mixins into distances 1.21.1 no longer has: 1.21.1 asks its own two interaction range attributes, so their values are added to those. The server's
 * modifier reaches the client with the attribute.
 */
public final class ReachAttributes {
    private static final String LIBRARY = "reach-entity-attributes";
    private static final ResourceLocation MODIFIER = ResourceLocation.fromNamespaceAndPath("legacyconnector", "reach_entity_attributes");

    /** Looked up at the first tick: the registries are filled by then. Both null without the library. */
    private static final class Own {
        static final Holder<Attribute> REACH = of("reach");
        static final Holder<Attribute> ATTACK_RANGE = of("attack_range");

        private static Holder<Attribute> of(String path) {
            return BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.fromNamespaceAndPath(LIBRARY, path)).map(h -> (Holder<Attribute>) h).orElse(null);
        }
    }

    private ReachAttributes() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            Player player = event.getEntity();
            if (player.level().isClientSide()) return;
            follow(player, Own.REACH, Attributes.BLOCK_INTERACTION_RANGE);
            follow(player, Own.ATTACK_RANGE, Attributes.ENTITY_INTERACTION_RANGE);
        });
    }

    private static void follow(Player player, Holder<Attribute> library, Holder<Attribute> game) {
        if (library == null) return;
        AttributeInstance from = player.getAttribute(library);
        AttributeInstance to = player.getAttribute(game);
        if (from != null && to != null) add(to, from.getValue());
    }

    /** {@code extra} blocks on top of the game's range; the attribute is only written when they change (every write is sent to the client). */
    static void add(AttributeInstance range, double extra) {
        AttributeModifier now = range.getModifier(MODIFIER);
        if (extra == 0) {
            if (now != null) range.removeModifier(MODIFIER);
        } else if (now == null || now.amount() != extra) {
            range.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER, extra, AttributeModifier.Operation.ADD_VALUE));
        }
    }
}
