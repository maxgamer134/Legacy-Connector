package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import legacyconnector.v1_20_1.net.minecraftforge.fml.config.LegacyModConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** What a mod's subclass of a class the layer stands in for calls on its superclass, and what the game and other mods ask the subclass. */
class StandInMembers1201Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static net.neoforged.fml.ModContainer container() {
        Class<?> type = net.neoforged.neoforgespi.language.IModInfo.class;
        Object info = java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> switch (m.getName()) {
            case "getModId", "getNamespace", "getDisplayName", "toString" -> "standin";
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            default -> m.getReturnType() == boolean.class ? false : m.getReturnType() == java.util.List.class ? java.util.List.of()
                    : m.getReturnType() == java.util.Map.class ? java.util.Map.of() : m.getReturnType() == java.util.Optional.class ? java.util.Optional.empty() : null;
        });
        return new net.neoforged.fml.ModContainer((net.neoforged.neoforgespi.language.IModInfo) info) {
            @Override
            public net.neoforged.bus.api.IEventBus getEventBus() {
                return net.neoforged.bus.api.BusBuilder.builder().build();
            }
        };
    }

    /** A mod's config that hands out data of its own until the file is loaded, and saves through a cast. */
    private static final class EarlyConfig extends LegacyModConfig {
        final CommentedConfig early = CommentedConfig.inMemory();
        int saves;

        EarlyConfig(ModConfigSpec spec, String file) {
            super(ModConfig.Type.COMMON, spec, container(), file);
            early.set("value", 5);
        }

        @Override
        public CommentedConfig getConfigData() {
            CommentedConfig loaded = super.getConfigData();
            return loaded != null ? loaded : early;
        }

        @Override
        public void save() {
            saves++;
            ((CommentedFileConfig) getConfigData()).save();
        }
    }

    @Test
    void aModsOwnConfigClassAnswersForItsData(@TempDir Path dir) throws Exception {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.define("value", 3);
        ModConfigSpec spec = builder.build();
        EarlyConfig config = new EarlyConfig(spec, "standin-members.toml");
        assertSame(config.early, RoundCompat.getConfigData(config), "the subclass's own data before the file is loaded");
        ModConfig fml = LegacyModConfig.modConfigOf(config);
        assertSame(config.early, RoundCompat.getConfigData(fml), "asked through the config the events hand out");
        assertNull(ForgeConfigInternals1201.dataOf(fml), "the private field itself is empty");

        Path file = dir.resolve("standin-members.toml");
        CommentedConfig data = CommentedConfig.inMemory();
        data.set("value", 7);
        ReflectiveAdapters1201.setConfigData(fml, data, file);
        CommentedFileConfig loaded = assertInstanceOf(CommentedFileConfig.class, RoundCompat.getConfigData(config));
        assertEquals(7, (int) loaded.get("value"));
        assertEquals(file, loaded.getNioPath());
        assertSame(loaded, RoundCompat.getConfigData(fml), "one object while the same file is loaded");
        loaded.set("value", 8);
        assertEquals(8, (int) data.get("value"), "a view of the loaded data, not a copy");
        assertFalse(Files.exists(file));
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        RoundCompat.saveConfig(fml);
        assertEquals(1, config.saves, "the subclass saves");
        assertTrue(Files.readString(file).contains("value = 8"));
    }

    private static final UUID ID = UUID.fromString("5a1a3c0e-0a52-4d55-8b39-6c9b0f6f1e22");

    /** A mod's modifier that keeps a condition in the save. */
    private static final class Conditional extends LegacyAttributeModifier1201 {
        private final String condition;

        Conditional(String condition) {
            super(ID, "conditional", 2.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            this.condition = condition;
        }

        @Override
        public double getAmount() {
            return 0;
        }

        @Override
        public CompoundTag save() {
            CompoundTag tag = super.save();
            if (condition != null) tag.putString("Condition", condition);
            return tag;
        }
    }

    @Test
    void aModsOwnModifierDataIsSaved() {
        AttributeModifier m = LegacyAttributeModifier1201.record(new Conditional("at_night"));
        CompoundTag saved = LegacyAttributeModifier1201.withOwnData(m, m.save());
        assertEquals("at_night", saved.getString("Condition"));
        assertEquals("conditional", saved.getString("Name"));
        assertEquals(2.5, saved.getDouble("Amount"), "the stored amount, not the computed one");
        assertEquals(1, saved.getInt("Operation"));
        assertEquals(ID, saved.getUUID("UUID"));
        assertEquals(m, AttributeModifier.load(saved), "the game reads its own keys as before");

        AttributeModifier plain = LegacyAttributeModifier1201.record(new Conditional(null));
        assertEquals(plain.save(), LegacyAttributeModifier1201.withOwnData(plain, plain.save()), "nothing of its own: the game's tag as it is");
        AttributeModifier game = HolderCompat.newModifier(ID, "game", 1, AttributeModifier.Operation.ADD_VALUE);
        assertEquals(game.save(), LegacyAttributeModifier1201.withOwnData(game, game.save()));
    }

    @Test
    void anAttributeSavesEachModifierWhereTheMixinLooks() throws Exception {
        ClassNode node = new ClassNode();
        try (var in = AttributeInstance.class.getResourceAsStream("AttributeInstance.class")) {
            new ClassReader(in).accept(node, 0);
        }
        int calls = 0;
        for (var method : node.methods) {
            if (!method.name.equals("save")) continue;
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode c && c.owner.endsWith("/AttributeModifier") && c.name.equals("save") && c.desc.equals("()Lnet/minecraft/nbt/CompoundTag;")) calls++;
            }
        }
        assertEquals(1, calls);
    }

    private record Energy(String name, int energy) {}

    @Test
    void aRecipeClassReadsAndWritesItsOwnKeys() {
        MapCodec<Energy> modern = Codec.STRING.fieldOf("name").xmap(n -> new Energy(n, 0), Energy::name);
        MapCodec<Energy> codec = new RecipeJsonCodec1201<>(modern,
                (ops, json) -> new Energy(modern.codec().parse(ops, json).getOrThrow().name(), json.get("energy_needed").getAsInt()),
                (ops, json, r) -> {
                    json.addProperty("name", r.name());
                    json.addProperty("energy_needed", r.energy());
                });
        JsonObject file = json("{'type':'a:b','name':'sheet','energy_needed':1000}");
        Energy read = codec.codec().parse(JsonOps.INSTANCE, file).getOrThrow();
        assertEquals(new Energy("sheet", 1000), read);
        assertEquals(json("{'name':'sheet','energy_needed':1000}"), codec.codec().encodeStart(JsonOps.INSTANCE, read).getOrThrow());
        assertEquals(read, codec.codec().parse(net.minecraft.nbt.NbtOps.INSTANCE, codec.codec().encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, read).getOrThrow()).getOrThrow());
        assertTrue(codec.codec().parse(JsonOps.INSTANCE, json("{'name':'sheet'}")).isError(), "a key the recipe class needs is missing: the recipe fails, not the reload");
    }

    @Test
    void anAddonsProcessingRecipeInCreate6sKeys() {
        JsonObject old = json("{'type':'a:b','ingredients':[{'item':'minecraft:stone'},{'fluidTag':'c:milk','amount':250},{'fluid':'minecraft:water','amount':5}],"
                + "'results':[{'item':'minecraft:dirt','count':2,'chance':0.5},{'fluid':'minecraft:lava','amount':3},{'item':'minecraft:stick','nbt':'{a:1b}'}],"
                + "'processingTime':50,'heatRequirement':'heated','extra':1}");
        JsonObject expected = json("{'type':'a:b','ingredients':[{'item':'minecraft:stone'},{'type':'neoforge:tag','tag':'c:milk','amount':250},"
                + "{'type':'neoforge:single','fluid':'minecraft:water','amount':5}],"
                + "'results':[{'id':'minecraft:dirt','count':2,'chance':0.5},{'id':'minecraft:lava','amount':3},{'id':'minecraft:stick','components':{'minecraft:custom_data':'{a:1b}'}}],"
                + "'processing_time':50,'heat_requirement':'heated','extra':1}");
        JsonObject before = old.deepCopy();
        assertEquals(expected, RecipeJsonCodec1201.modernProcessing(old));
        assertEquals(before, old, "the recipe class still reads the file as written");
        assertEquals(expected, RecipeJsonCodec1201.modernProcessing(expected), "the new form stays");
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text.replace('\'', '"')).getAsJsonObject();
    }
}
