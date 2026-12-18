package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.20.1's {@code Advancement.deconstruct()} and {@code Advancement.Builder}'s network form, through {@link AdvancementCompat}. */
class AdvancementBuilder1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static AdvancementHolder sample() {
        return sample(true);
    }

    /** An advancement with or without a display (an icon stack needs the synced item registry of a running game to go over the network). */
    private static AdvancementHolder sample(boolean display) {
        Advancement.Builder builder = Advancement.Builder.advancement().parent(ResourceLocation.fromNamespaceAndPath("book", "root"));
        if (display) builder.display(Items.BOOK, Component.literal("Title"), Component.literal("Description"), null, AdvancementType.GOAL, true, false, false);
        return builder
                .addCriterion("tick", PlayerTrigger.TriggerInstance.tick())
                .addCriterion("other", PlayerTrigger.TriggerInstance.tick())
                .requirements(AdvancementRequirements.Strategy.OR)
                .build(ResourceLocation.fromNamespaceAndPath("book", "entry"));
    }

    @Test
    void deconstructKeepsEveryPartOfTheAdvancement() {
        Advancement original = sample().value();

        Advancement rebuilt = AdvancementCompat.deconstruct(sample()).build(ResourceLocation.fromNamespaceAndPath("book", "entry")).value();

        assertEquals(original.parent(), rebuilt.parent());
        assertEquals(original.display().map(d -> d.getTitle().getString()), rebuilt.display().map(d -> d.getTitle().getString()));
        assertEquals(original.criteria().keySet(), rebuilt.criteria().keySet());
        assertEquals(original.requirements(), rebuilt.requirements());
        assertEquals(original.rewards(), rebuilt.rewards());
        assertEquals(original.sendsTelemetryEvent(), rebuilt.sendsTelemetryEvent());
    }

    @Test
    void parentNullClearsTheParentAsIn1201() {
        Advancement.Builder builder = AdvancementCompat.deconstruct(sample(false));

        AdvancementCompat.builderParent(builder, null);

        assertEquals(Optional.empty(), builder.build(ResourceLocation.fromNamespaceAndPath("book", "entry")).value().parent());
    }

    @Test
    void builderNetworkFormRoundTrips() {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        Advancement original = sample(false).value();

        AdvancementCompat.builderToNetwork(AdvancementCompat.deconstruct(sample(false)), buf);
        Advancement read = AdvancementCompat.builderFromNetwork(buf).build(ResourceLocation.fromNamespaceAndPath("book", "entry")).value();

        assertEquals(0, buf.readableBytes(), "everything written is read back");
        assertEquals(original.parent(), read.parent());
        assertEquals(Optional.empty(), read.display());
        assertEquals(original.requirements(), read.requirements(), "the requirement lists travel (1.20.1 sent the criterion names for them)");
        assertEquals(original.sendsTelemetryEvent(), read.sendsTelemetryEvent());
    }
}
