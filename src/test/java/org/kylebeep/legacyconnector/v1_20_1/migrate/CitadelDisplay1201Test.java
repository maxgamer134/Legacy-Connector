package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Codec;
import java.util.Map;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What a 1.20.1 mod's data names on Citadel's display items reaches the components of both 1.21.1 shapes. */
class CitadelDisplay1201Test {
    private static final DataComponentType<Identifier> ICON_271 = DataComponentType.<Identifier>builder().persistent(Identifier.CODEC).build();
    private static final DataComponentType<String> ICON_276 = DataComponentType.<String>builder().persistent(Codec.STRING.fieldOf("icon_location").codec()).build();
    private static final DataComponentType<CompoundTag> FANCY = DataComponentType.<CompoundTag>builder().persistent(CompoundTag.CODEC).build();

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static ItemStack stack(CompoundTag tag) {
        ItemStack s = new ItemStack(Items.PAPER);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return s;
    }

    private static ItemStack with(CompoundTag tag, Map<String, DataComponentType<?>> types) {
        return CitadelDisplay1201.withComponents(stack(tag), tag, id -> types.get(id.toString()), NbtOps.INSTANCE);
    }

    @Test
    void theIconIsTheNamedPicture() {
        CompoundTag tag = new CompoundTag();
        tag.putString("IconLocation", "caves:textures/misc/advancement/icon/stomp.png");
        assertEquals("caves:textures/misc/advancement/icon/stomp.png", with(tag, Map.of("citadel:icon_location", ICON_271)).get(ICON_271).toString());
        assertEquals("caves:textures/misc/advancement/icon/stomp.png", with(tag, Map.of("citadel:icon_item_display", ICON_276)).get(ICON_276));
    }

    @Test
    void theShownItemKeepsItsFlags() {
        CompoundTag tag = new CompoundTag();
        tag.putString("DisplayItem", "minecraft:stick");
        tag.putBoolean("DisplaySpin", true);
        tag.putFloat("DisplayScale", 1.5F);
        CompoundTag first = with(tag, Map.of("citadel:custom_render_display", FANCY)).get(FANCY);
        assertEquals("minecraft:stick", first.getCompoundOrEmpty("item").getStringOr("id", ""));
        assertEquals(1.5F, first.getFloatOr("scale", 0.0F));
        assertEquals(true, first.getBooleanOr("spin", false));
        assertFalse(first.getBooleanOr("bob", false));
        CompoundTag second = with(tag, Map.of("citadel:fancy_item_display", FANCY)).get(FANCY);
        assertEquals("minecraft:stick", second.getStringOr("display_item", ""));
        assertEquals(1.5F, second.getFloatOr("display_scale", 0.0F));
        assertEquals(true, second.getBooleanOr("display_spin", false));
        assertFalse(second.getBooleanOr("display_zoom", false));
    }

    @Test
    void otherStacksStayTheSame() {
        ItemStack plain = new ItemStack(Items.PAPER);
        assertSame(plain, CitadelDisplay1201.shown(plain));
        CompoundTag tag = new CompoundTag();
        tag.putString("IconLocation", "caves:a.png");
        ItemStack s = stack(tag);
        assertSame(s, CitadelDisplay1201.withComponents(s, tag, id -> null, NbtOps.INSTANCE), "no Citadel that reads components");
        ItemStack changed = with(tag, Map.of("citadel:icon_location", ICON_271));
        assertNull(s.get(ICON_271), "the mod's own stack is not touched");
        assertEquals("caves:a.png", changed.get(ICON_271).toString());
    }

    @Test
    void theEffectIsTheNamedOne() {
        Object turn = new Object();
        assertSame(turn, CitadelDisplay1201.effect(new ItemStack(Items.PAPER), turn));
        CompoundTag tag = new CompoundTag();
        tag.putString("DisplayEffect", "minecraft:poison");
        assertSame(MobEffects.POISON.value(), ((net.minecraft.core.Holder<?>) CitadelDisplay1201.effect(stack(tag), turn)).value());
        tag.putString("DisplayEffect", "caves:gone");
        assertSame(MobEffects.SPEED.value(), ((net.minecraft.core.Holder<?>) CitadelDisplay1201.effect(stack(tag), turn)).value());
    }
}
