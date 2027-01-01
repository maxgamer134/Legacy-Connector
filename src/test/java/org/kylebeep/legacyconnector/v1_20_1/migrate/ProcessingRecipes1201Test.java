package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingRecipeParams;
import com.simibubi.create.foundation.recipe.IRecipeTypeInfo;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** An add-on's machine recipe with a value of its own, read, written and sent the 1.20.1 way through Create 6's codecs. */
class ProcessingRecipes1201Test {
    @BeforeAll
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        // these are sent by number, as NeoForge arranges it for the game
        var sync = net.neoforged.neoforge.registries.BaseMappedRegistry.class.getDeclaredMethod("setSync", boolean.class);
        sync.setAccessible(true);
        for (Object registry : List.of(net.minecraft.core.registries.BuiltInRegistries.ITEM, net.minecraft.core.registries.BuiltInRegistries.FLUID,
                net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE, net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_INGREDIENT_TYPES)) {
            sync.invoke(registry, true);
        }
        // NeoForge's own registry of fluid ingredient types, which it fills when a game loads
        var types = net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_INGREDIENT_TYPES;
        var root = (net.minecraft.core.MappedRegistry<net.minecraft.core.Registry<?>>) (net.minecraft.core.Registry) net.minecraft.core.registries.BuiltInRegistries.REGISTRY;
        if (!root.containsKey(types.key().location())) {
            root.unfreeze();
            net.minecraft.core.Registry.register(root, types.key().location(), types);
        }
        ResourceLocation single = ResourceLocation.fromNamespaceAndPath("neoforge", "single");
        if (!types.containsKey(single)) {
            net.minecraft.core.Registry.register(types, single,
                    new net.neoforged.neoforge.fluids.crafting.FluidIngredientType<>(net.neoforged.neoforge.fluids.crafting.SingleFluidIngredient.CODEC));
        }
        if (!types.containsKey(OldFluidData1201.ID)) net.minecraft.core.Registry.register(types, OldFluidData1201.ID, OldFluidData1201.Type.TYPE);
    }

    private static final IRecipeTypeInfo TYPE = new IRecipeTypeInfo() {
        @Override
        public ResourceLocation getId() {
            return ResourceLocation.fromNamespaceAndPath("addon", "charging");
        }

        @Override
        public <T extends RecipeSerializer<?>> T getSerializer() {
            return null;
        }

        @Override
        public <I extends RecipeInput, R extends net.minecraft.world.item.crafting.Recipe<I>> RecipeType<R> getType() {
            return null;
        }
    };

    static class Charging extends LegacyProcessingRecipe<RecipeInput> {
        int energy;

        Charging(ProcessingRecipeParams params) {
            super(TYPE, params);
        }

        @Override
        public void readAdditional(JsonObject json) {
            energy = json.get("energy_needed").getAsInt();
        }

        @Override
        public void writeAdditional(JsonObject json) {
            json.addProperty("energy_needed", energy);
        }

        @Override
        public void readAdditional(FriendlyByteBuf buffer) {
            energy = buffer.readInt();
        }

        @Override
        public void writeAdditional(FriendlyByteBuf buffer) {
            buffer.writeInt(energy);
        }

        @Override
        protected int getMaxInputCount() {
            return 2;
        }

        @Override
        protected int getMaxOutputCount() {
            return 2;
        }

        @Override
        protected int getMaxFluidInputCount() {
            return 1;
        }

        @Override
        protected int getMaxFluidOutputCount() {
            return 1;
        }

        @Override
        protected boolean canRequireHeat() {
            return true;
        }

        @Override
        protected boolean canSpecifyDuration() {
            return true;
        }

        @Override
        public boolean matches(RecipeInput input, Level level) {
            return false;
        }
    }

    private static final String JSON = """
            {"type": "addon:charging", "energy_needed": 4000, "processingTime": 80, "heatRequirement": "superheated",
             "ingredients": [{"item": "minecraft:stick"}, {"fluid": "minecraft:water", "amount": 250}],
             "results": [{"item": "minecraft:diamond", "count": 3, "chance": 0.5, "nbt": {"a": 1}}, {"fluid": "minecraft:lava", "amount": 100}]}""";

    private static RegistryOps<com.google.gson.JsonElement> ops() {
        return RegistryOps.create(JsonOps.INSTANCE, MigrateContext.registries());
    }

    private static LegacyProcessingRecipeSerializer<Charging> serializer() {
        return new LegacyProcessingRecipeSerializer<>(Charging::new);
    }

    private static void check(Charging r) {
        assertEquals(4000, r.energy);
        assertEquals(80, r.getProcessingDuration());
        assertEquals(HeatCondition.SUPERHEATED, r.getRequiredHeat());
        assertTrue(r.getIngredients().get(0).test(new ItemStack(Items.STICK)));
        assertEquals(1, r.getIngredients().size());
        assertEquals(250, r.getFluidIngredients().get(0).amount());
        assertEquals(Fluids.WATER, r.getFluidIngredients().get(0).getFluids()[0].getFluid());
        assertEquals(Fluids.LAVA, r.getFluidResults().get(0).getFluid());
        assertEquals(100, r.getFluidResults().get(0).getAmount());
        assertEquals(0.5F, r.getRollableResults().get(0).getChance());
        ItemStack result = r.getRollableResults().get(0).getStack();
        assertEquals("3 minecraft:diamond", result.toString());
        assertEquals(1, ItemStackNbt.getTag(result).getInt("a"));
    }

    @Test
    void theRecipeReadsItsOwnValueFromTheOldJson() {
        check(serializer().codec().codec().parse(ops(), JsonParser.parseString(JSON)).getOrThrow());
    }

    @Test
    void whatWasWrittenIsReadAgain() {
        var s = serializer();
        Charging read = s.codec().codec().parse(ops(), JsonParser.parseString(JSON)).getOrThrow();
        JsonObject json = s.codec().codec().encodeStart(ops(), read).getOrThrow().getAsJsonObject();
        assertEquals(4000, json.get("energy_needed").getAsInt());
        assertEquals(80, json.get("processingTime").getAsInt());
        check(s.codec().codec().parse(ops(), json).getOrThrow());
    }

    /** The same recipe as the data converter or a 1.21.1 pack writes it. */
    @Test
    void theNewFormIsReadToo() {
        check(serializer().codec().codec().parse(ops(), JsonParser.parseString("""
                {"type": "addon:charging", "energy_needed": 4000, "processing_time": 80, "heat_requirement": "superheated",
                 "ingredients": [{"item": "minecraft:stick"}, {"type": "neoforge:single", "fluid": "minecraft:water", "amount": 250}],
                 "results": [{"id": "minecraft:diamond", "count": 3, "chance": 0.5, "components": {"minecraft:custom_data": "{a:1}"}},
                             {"id": "minecraft:lava", "amount": 100}]}""")).getOrThrow());
    }

    @Test
    void theRecipeKnowsItsId() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("addon", "charging/diamond");
        assertEquals(id, ((Charging) serializer().fromJson(id, JsonParser.parseString(JSON).getAsJsonObject())).getId());
    }

    @Test
    void aMissingValueOfItsOwnFailsTheRecipeOnly() {
        assertTrue(serializer().codec().codec().parse(ops(), JsonParser.parseString(JSON.replace("energy_needed", "other"))).isError());
    }

    /** Create 1.20.1 wrote {@code fluid}, {@code nbt} and {@code amount}, and no type. */
    @Test
    void aFluidWithDataIsOnlyMetByThatData() {
        String json = JSON.replace("\"minecraft:water\", \"amount\": 250", "\"minecraft:water\", \"nbt\": {\"level\": 3}, \"amount\": 250");
        var s = serializer();
        Charging read = s.codec().codec().parse(ops(), JsonParser.parseString(json)).getOrThrow();
        for (Charging r : List.of(read, s.codec().codec().parse(ops(), s.codec().codec().encodeStart(ops(), read).getOrThrow()).getOrThrow())) {
            assertEquals(1, r.getFluidIngredients().size());
            var wanted = r.getFluidIngredients().get(0);
            assertEquals(250, wanted.amount());
            net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
            tag.putInt("level", 3);
            assertTrue(wanted.test(ApiCompat.fluidWithTag(Fluids.WATER, 250, tag)));
            assertEquals(false, wanted.test(ApiCompat.newFluidStack(Fluids.WATER, 250)));
            tag.putString("maker", "me");
            assertTrue(wanted.test(ApiCompat.fluidWithTag(Fluids.WATER, 250, tag)), "1.20.1 took a fluid with more in its tag");
            assertEquals(false, wanted.test(ApiCompat.fluidWithTag(Fluids.LAVA, 250, tag)));
            tag.putInt("level", 4);
            assertEquals(false, wanted.test(ApiCompat.fluidWithTag(Fluids.WATER, 250, tag)));
        }
    }

    /** The merge of 1.20.1 went into compounds and compared everything else as a whole. */
    @Test
    void theAskedDataIsLookedForAtEveryDepth() throws Exception {
        var wanted = OldFluidData1201.of(ApiCompat.fluidWithTag(Fluids.WATER, 1, net.minecraft.nbt.TagParser.parseTag("{a:{b:1},l:[1,2]}")));
        for (String same : List.of("{a:{b:1},l:[1,2]}", "{a:{b:1,c:2},l:[1,2],d:3}")) {
            assertTrue(wanted.test(ApiCompat.fluidWithTag(Fluids.WATER, 9, net.minecraft.nbt.TagParser.parseTag(same))), same);
        }
        for (String other : List.of("{a:{b:1}}", "{a:{b:2},l:[1,2]}", "{a:{b:1},l:[1,2,3]}", "{a:{b:1b},l:[1,2]}")) {
            assertEquals(false, wanted.test(ApiCompat.fluidWithTag(Fluids.WATER, 9, net.minecraft.nbt.TagParser.parseTag(other))), other);
        }
    }

    @Test
    void onePotionIsNotAnother() {
        java.util.function.Function<net.minecraft.world.item.alchemy.PotionContents, net.neoforged.neoforge.fluids.FluidStack> fluid = potion -> {
            var stack = ApiCompat.newFluidStack(Fluids.WATER, 250);
            stack.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS, potion);
            return stack;
        };
        var swift = new net.minecraft.world.item.alchemy.PotionContents(net.minecraft.world.item.alchemy.Potions.SWIFTNESS);
        var wanted = OldFluidData1201.of(fluid.apply(swift));
        assertTrue(wanted.test(fluid.apply(swift)));
        assertEquals(false, wanted.test(fluid.apply(new net.minecraft.world.item.alchemy.PotionContents(net.minecraft.world.item.alchemy.Potions.HEALING))));
        assertEquals(false, wanted.test(ApiCompat.newFluidStack(Fluids.WATER, 250)));
        // CustomPotionEffects beside Potion was one more key
        assertTrue(wanted.test(fluid.apply(swift.withEffectAdded(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LUCK, 20)))));
    }

    @Test
    void theClientGetsTheRecipesOwnValue() {
        var s = serializer();
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), MigrateContext.registries());
        s.streamCodec().encode(buffer, s.codec().codec().parse(ops(), JsonParser.parseString(JSON)).getOrThrow());
        buffer.writeInt(77);
        check(s.streamCodec().decode(buffer));
        assertEquals(77, buffer.readInt());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void aFluidIngredientWithoutAnAmountIsAnError() {
        String json = JSON.replace(", \"amount\": 250", "");
        assertTrue(serializer().codec().codec().parse(ops(), JsonParser.parseString(json)).error().orElseThrow().message().contains("has to define an amount"));
    }

    /** A serializer of the add-on's own, whose four methods replace the common ones. */
    @Test
    void aSubclassReadsAndWritesByItself() {
        List<String> called = new ArrayList<>();
        class Own extends LegacyProcessingRecipeSerializer<Charging> {
            Own() {
                super(Charging::new);
            }

            private Charging made(ResourceLocation id, int energy) {
                Charging c = new Charging(new LegacyProcessingRecipeParams(id));
                c.energy = energy;
                return c;
            }

            @Override
            protected void writeToJson(JsonObject json, ProcessingRecipe<?, ?> recipe) {
                called.add("writeToJson");
                json.addProperty("e", ((Charging) recipe).energy);
            }

            @Override
            protected ProcessingRecipe<?, ?> readFromJson(ResourceLocation id, JsonObject json) {
                called.add("readFromJson");
                return made(id, json.get("e").getAsInt());
            }

            @Override
            protected void writeToBuffer(FriendlyByteBuf buffer, ProcessingRecipe<?, ?> recipe) {
                called.add("writeToBuffer");
                buffer.writeVarInt(((Charging) recipe).energy);
            }

            @Override
            protected ProcessingRecipe<?, ?> readFromBuffer(ResourceLocation id, FriendlyByteBuf buffer) {
                called.add("readFromBuffer");
                return made(id, buffer.readVarInt());
            }
        }
        Own s = new Own();
        Charging r = s.codec().codec().parse(ops(), JsonParser.parseString("{\"e\": 5}")).getOrThrow();
        assertEquals("{\"e\":5}", s.codec().codec().encodeStart(ops(), r).getOrThrow().toString());
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), MigrateContext.registries());
        s.streamCodec().encode(buffer, r);
        assertEquals(5, s.streamCodec().decode(buffer).energy);
        assertEquals(List.of("readFromJson", "writeToJson", "writeToBuffer", "readFromBuffer"), called);
    }
}
