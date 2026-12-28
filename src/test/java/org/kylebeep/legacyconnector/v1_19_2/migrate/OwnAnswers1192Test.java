package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.Generators1182;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEffectModifierMap;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat;

/** A font's own draw methods, an effect's own modifiers and a generator's own climate are asked again. */
class OwnAnswers1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Draws no shadow, as a wrapper round the game's font does: its {@code drawShadow} passes on to {@code draw}. */
    static class NoShadow extends Font {
        final List<String> drawn = new ArrayList<>();

        NoShadow() {
            super(null, false);
        }

        public int drawShadow(PoseStack pose, String text, float x, float y, int color) {
            return Gui1192.draw(this, pose, text, x, y, color) + 1;
        }

        public int draw(PoseStack pose, String text, float x, float y, int color) {
            drawn.add(text + " at " + x + "," + y + " " + color);
            return 40;
        }
    }

    @Test
    void aFontsOwnMethodsAreAsked() {
        NoShadow font = new NoShadow();
        PoseStack pose = new PoseStack();
        assertEquals(41, Gui1192.drawShadow(font, pose, "a", 1, 2, 3));
        assertEquals(40, Gui1192.draw(font, pose, "b", 4, 5, 6));
        assertEquals(List.of("a at 1.0,2.0 3", "b at 4.0,5.0 6"), font.drawn);
        assertNull(OwnFonts1192.ask(font, FormattedCharSequence.class, pose, FormattedCharSequence.EMPTY, 0, 0, 0, true), "it has none for laid out text");
        assertNull(OwnFonts1192.ask(new Font(null, false), String.class, pose, "a", 0, 0, 0, true), "the game's font");
        assertNull(OwnFonts1192.ofGraphics(null, font, Component.class, Component.empty(), 0, 0, 0, false));
    }

    static class LateEffect extends MobEffect implements LegacyEffectModifierMap {
        final AttributeModifier modifier = new AttributeModifier(Identifier.fromNamespaceAndPath("test", "late"), 0.5, AttributeModifier.Operation.ADD_VALUE);

        LateEffect() {
            super(MobEffectCategory.BENEFICIAL, 0);
        }

        @Override
        public Map<Attribute, AttributeModifier> getAttributeModifiers() {
            return Map.of(Attributes.ARMOR.value(), modifier);
        }
    }

    @Test
    void anEffectsOwnModifiersAreListed() {
        LateEffect effect = new LateEffect();
        List<String> listed = new ArrayList<>();
        LegacyEffectModifierMap.create(effect, 2, (Holder<Attribute> attribute, AttributeModifier m) -> listed.add(attribute.getRegisteredName() + " " + m.id() + " " + m.amount()));
        assertEquals(List.of("minecraft:generic.armor test:late 1.5"), listed);
        assertSame(effect.modifier, RoundCompat.getAttributeModifiers(effect).get(Attributes.ARMOR.value()));
    }

    static class OwnClimate extends NoiseBasedChunkGenerator {
        final Climate.Sampler mine = Climate.empty();

        OwnClimate() {
            super(null, null);
        }

        public Climate.Sampler climateSampler() {
            return mine;
        }
    }

    @Test
    void aGeneratorsOwnClimateIsTaken() {
        OwnClimate own = new OwnClimate();
        assertSame(own.mine, Generators1182.ownSampler(own, null, null, 0));
        assertNull(Generators1182.ownSampler(new NoiseBasedChunkGenerator(null, null), null, null, 0));
    }

    static class OwnSets extends NoiseBasedChunkGenerator {
        final List<Holder<StructureSet>> mine;

        OwnSets(List<Holder<StructureSet>> mine) {
            super(null, null);
            this.mine = mine;
        }

        public java.util.stream.Stream<Holder<StructureSet>> possibleStructureSets() {
            return mine.stream();
        }
    }

    @Test
    void aGeneratorsOwnStructureSetsAreTaken() {
        Holder<StructureSet> a = Holder.direct(new StructureSet(List.of(), null)), b = Holder.direct(new StructureSet(List.of(), null));
        assertEquals(List.of(a), Generators1182.ownStructureSets(new OwnSets(List.of(a)), List.of(a, b), k -> null));
        assertNull(Generators1182.ownStructureSets(new OwnSets(List.of()), List.of(a, b), k -> null), "a list filled too early takes nothing away");
        assertNull(Generators1182.ownStructureSets(new NoiseBasedChunkGenerator(null, null), List.of(a), k -> null));
    }
}
