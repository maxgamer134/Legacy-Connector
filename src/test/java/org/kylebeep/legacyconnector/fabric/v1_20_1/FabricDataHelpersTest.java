package org.kylebeep.legacyconnector.fabric.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.impl.transfer.fluid.FluidVariantImpl;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelResourceLocation;

/** Fabric API 1.20.1's JSON, NBT and buffer forms on the codecs of 1.21.1. */
class FabricDataHelpersTest {
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(
                java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void aConditionOfAModReadsItsJson() {
        Identifier id = Identifier.fromNamespaceAndPath("my_mod", "enabled");
        FabricConditions.register(id, o -> o.get("item").getAsString().equals("sword"));
        JsonObject yes = json("{'condition':'my_mod:enabled','item':'sword'}"), no = json("{'condition':'my_mod:enabled','item':'axe'}");
        ResourceCondition parsed = ResourceCondition.CONDITION_CODEC.parse(JsonOps.INSTANCE, yes).getOrThrow();
        assertTrue(parsed.test(null));
        assertFalse(ResourceCondition.CONDITION_CODEC.parse(JsonOps.INSTANCE, no).getOrThrow().test(null));
        assertEquals(yes, ResourceCondition.CONDITION_CODEC.encodeStart(JsonOps.INSTANCE, parsed).getOrThrow());

        JsonArray both = new JsonArray();
        both.add(yes);
        both.add(no);
        assertFalse(FabricConditions.conditionsMatch(both, true));
        assertTrue(FabricConditions.conditionsMatch(both, false));
        assertTrue(FabricConditions.objectMatchesConditions(new JsonObject()));
        JsonObject file = new JsonObject();
        file.add("fabric:load_conditions", both);
        assertFalse(FabricConditions.objectMatchesConditions(file));
        assertNull(FabricConditions.get(Identifier.fromNamespaceAndPath("my_mod", "none")));
        assertThrows(JsonParseException.class, () -> FabricConditions.conditionMatches(json("{'condition':'my_mod:none'}")));
    }

    @Test
    void conditionsAreReadInOrder() {
        FabricConditions.registerInOrder();
        FabricConditions.registerInOrder();
        String never = "{'condition':'fabric:or','values':[]}", always = "{'condition':'fabric:not','value':" + never + "}", unknown = "{'condition':'absent_mod:x'}";
        String in = "{'condition':'legacyconnector:in_order','conditions':[%s,%s]}";
        for (String first : new String[] {never, always, unknown, "{'condition':'fabric:or','values':[" + always + "," + unknown + "]}"}) {
            for (String second : new String[] {unknown, always}) {
                boolean holds = !first.equals(never) && !first.equals(unknown) && second.equals(always);
                ResourceCondition parsed = ResourceCondition.CONDITION_CODEC.parse(JsonOps.INSTANCE, json(in.formatted(first, second))).getOrThrow();
                org.junit.jupiter.api.Assertions.assertEquals(holds, parsed.test(null), first + second);
            }
        }
    }

    private record Rarity(String name) implements CustomIngredient {
        @Override
        public boolean test(ItemStack stack) {
            return false;
        }

        @Override
        public List<ItemStack> getMatchingStacks() {
            return List.of();
        }

        @Override
        public boolean requiresTesting() {
            return true;
        }

        @Override
        public CustomIngredientSerializer<?> getSerializer() {
            return null;
        }
    }

    private static final class RaritySerializer implements LegacyIngredientSerializer {
        @Override
        public CustomIngredient read(JsonObject json) {
            return new Rarity(json.get("rarity").getAsString());
        }

        @Override
        public void write(JsonObject json, CustomIngredient ingredient) {
            json.addProperty("rarity", ((Rarity) ingredient).name);
        }

        @Override
        public CustomIngredient read(FriendlyByteBuf buf) {
            return new Rarity(buf.readUtf());
        }

        @Override
        public void write(FriendlyByteBuf buf, CustomIngredient ingredient) {
            buf.writeUtf(((Rarity) ingredient).name);
        }
    }

    @Test
    void anIngredientSerializerOfAModIsACodec() {
        var codec = FabricIngredients.codec(new RaritySerializer(), false).codec();
        assertEquals(new Rarity("rare"), codec.parse(JsonOps.INSTANCE, json("{'rarity':'rare'}")).getOrThrow());
        assertEquals(json("{'rarity':'rare'}"), codec.encodeStart(JsonOps.INSTANCE, new Rarity("rare")).getOrThrow());
        assertEquals(new Rarity("rare"), codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, new Rarity("rare")).getOrThrow()).getOrThrow());
        assertTrue(codec.parse(JsonOps.INSTANCE, new JsonObject()).isError(), "what the mod throws is the codec's error");
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        var stream = FabricIngredients.packetCodec(new RaritySerializer());
        stream.encode(buf, new Rarity("epic"));
        assertEquals(new Rarity("epic"), stream.decode(buf));
    }

    @Test
    void theOpeningDataOfAScreenArrivesAsItWasWritten() {
        FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.buffer());
        data.writeVarInt(300);
        data.writeUtf("here");
        var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        FabricScreens.bytes().encode(wire, data);
        wire.writeByte(7);
        FriendlyByteBuf read = FabricScreens.bytes().decode(wire);
        assertEquals(300, read.readVarInt());
        assertEquals("here", read.readUtf());
        assertEquals(0, read.readableBytes());
        assertArrayEquals(new byte[] {7}, new byte[] {wire.readByte()});
    }

    @Test
    void aFluidKeepsItsTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Heat", 5);
        FluidVariantImpl lava = new FluidVariantImpl(Fluids.LAVA, FabricTransfer.patch(tag));
        assertEquals(tag, FabricTransfer.getNbt(lava));
        assertTrue(FabricTransfer.nbtMatches(lava, tag));
        CompoundTag saved = FabricTransfer.toNbt(lava);
        assertEquals("minecraft:lava", saved.getStringOr("fluid", ""));
        assertEquals(tag, saved.getCompoundOrEmpty("tag"));
        FluidVariantImpl plain = new FluidVariantImpl(Fluids.LAVA, FabricTransfer.patch(null));
        assertNull(FabricTransfer.getNbt(plain));
        assertTrue(FabricTransfer.copyOrCreateNbt(plain).isEmpty());
        assertFalse(FabricTransfer.toNbt(plain).contains("tag"));
    }

    @Test
    void miningLevelsComeFromTheTagNames() {
        assertEquals(4, FabricRemoved.level(Identifier.parse("fabric:needs_tool_level_4")));
        assertEquals(-1, FabricRemoved.level(Identifier.parse("other:needs_tool_level_4")));
        assertEquals(-1, FabricRemoved.level(Identifier.parse("fabric:needs_tool_level_x")));
        assertThrows(IllegalArgumentException.class, () -> FabricRemoved.getBlockTag(0));
    }

    @Test
    void anInventoryModelIsTheItemsFile() {
        assertEquals(Identifier.parse("my_mod:item/thing"), FabricModels.file(new LegacyModelResourceLocation("my_mod", "thing", "inventory")));
        Identifier file = Identifier.parse("my_mod:block/thing");
        assertSame(file, FabricModels.file(file));
    }
}
