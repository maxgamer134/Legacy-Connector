package testentries;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.Codec;
import java.util.List;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.util.TriState;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyDeserializationContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacySerializationContext;

/**
 * Classes of a mod that the layer reaches by name.
 * Each comes as a class only its package sees and as a private nested class, with public members, as mods write them (outside the layer's packages).
 */
public final class HiddenModClasses {
    private HiddenModClasses() {}

    /** What a class was asked. */
    public interface Asked {
        List<String> calls();
    }

    static final class PackagedTrigger {
        private final Object id;

        PackagedTrigger(Object id) {
            this.id = id;
        }

        public ResourceLocation getId() {
            if (id instanceof RuntimeException e) throw e;
            return (ResourceLocation) id;
        }

        public Object createInstance(JsonObject json, LegacyDeserializationContext context) {
            return json.get("count").getAsInt() + " of " + context.getAdvancementId();
        }

        public JsonObject serializeToJson(LegacySerializationContext context) {
            JsonObject json = new JsonObject();
            json.addProperty("written", true);
            return json;
        }
    }

    private static final class NestedTrigger {
        private final Object id;

        NestedTrigger(Object id) {
            this.id = id;
        }

        public ResourceLocation getId() {
            if (id instanceof RuntimeException e) throw e;
            return (ResourceLocation) id;
        }

        public Object createInstance(JsonObject json, LegacyDeserializationContext context) {
            return json.get("count").getAsInt() + " of " + context.getAdvancementId();
        }

        public JsonObject serializeToJson(LegacySerializationContext context) {
            JsonObject json = new JsonObject();
            json.addProperty("written", true);
            return json;
        }
    }

    public static Object trigger(boolean nested, Object id) {
        return nested ? new NestedTrigger(id) : new PackagedTrigger(id);
    }

    static final class PackagedRegistered extends PlayerTrigger {
        public ResourceLocation getId() {
            return ResourceLocation.parse("hiddentest:" + getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static final class NestedRegistered extends PlayerTrigger {
        public ResourceLocation getId() {
            return ResourceLocation.parse("hiddentest:" + getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT));
        }
    }

    public static PlayerTrigger registered(boolean nested) {
        return nested ? new NestedRegistered() : new PackagedRegistered();
    }

    static final class PackagedVertices implements VertexConsumer, Asked {
        private final List<String> calls = new java.util.ArrayList<>();

        @Override
        public List<String> calls() {
            return calls;
        }

        public void endVertex() {
            calls.add("end");
        }

        public VertexConsumer normal(float x, float y, float z) {
            return add("own normal");
        }

        private VertexConsumer add(String call) {
            calls.add(call);
            return this;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return add("vertex");
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return add("color");
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return add("uv");
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return add("uv1");
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return add("uv2");
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return add("normal");
        }
    }

    private static final class NestedVertices implements VertexConsumer, Asked {
        private final List<String> calls = new java.util.ArrayList<>();

        @Override
        public List<String> calls() {
            return calls;
        }

        public void endVertex() {
            calls.add("end");
        }

        public VertexConsumer normal(float x, float y, float z) {
            return add("own normal");
        }

        private VertexConsumer add(String call) {
            calls.add(call);
            return this;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return add("vertex");
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return add("color");
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return add("uv");
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return add("uv1");
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return add("uv2");
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return add("normal");
        }
    }

    public static VertexConsumer vertices(boolean nested) {
        return nested ? new NestedVertices() : new PackagedVertices();
    }

    static final class PackagedExtension implements Asked {
        private final List<String> calls = new java.util.ArrayList<>();

        @Override
        public List<String> calls() {
            return calls;
        }

        public void drawInfo(String text) {
            calls.add(text);
        }
    }

    private static final class NestedExtension implements Asked {
        private final List<String> calls = new java.util.ArrayList<>();

        @Override
        public List<String> calls() {
            return calls;
        }

        public void drawInfo(String text) {
            calls.add(text);
        }
    }

    public static Asked extension(boolean nested) {
        return nested ? new NestedExtension() : new PackagedExtension();
    }

    static final class PackagedOwnPacket implements Packet<PacketListener> {
        @Override
        public PacketType<? extends Packet<PacketListener>> type() {
            return null;
        }

        @Override
        public void handle(PacketListener listener) {}

        public void write(FriendlyByteBuf buf) {
            buf.writeInt(77);
        }
    }

    private static final class NestedOwnPacket implements Packet<PacketListener> {
        @Override
        public PacketType<? extends Packet<PacketListener>> type() {
            return null;
        }

        @Override
        public void handle(PacketListener listener) {}

        public void write(FriendlyByteBuf buf) {
            buf.writeInt(77);
        }
    }

    public static Packet<?> ownPacket(boolean nested) {
        return nested ? new NestedOwnPacket() : new PackagedOwnPacket();
    }

    static final class PackagedEntry {
        private ResourceLocation name;

        public PackagedEntry setRegistryName(ResourceLocation name) {
            this.name = name;
            return this;
        }

        public ResourceLocation getRegistryName() {
            if (name == null) throw new IllegalStateException("no name yet");
            return name;
        }
    }

    private static final class NestedEntry {
        private ResourceLocation name;

        public NestedEntry setRegistryName(ResourceLocation name) {
            this.name = name;
            return this;
        }

        public ResourceLocation getRegistryName() {
            if (name == null) throw new IllegalStateException("no name yet");
            return name;
        }
    }

    public static Object entry(boolean nested) {
        return nested ? new NestedEntry() : new PackagedEntry();
    }

    static final class PackagedListener implements PacketListener {
        private final Object connection;

        PackagedListener(Object connection) {
            this.connection = connection;
        }

        public Connection getConnection() {
            return (Connection) connection;
        }

        @Override
        public PacketFlow flow() {
            return PacketFlow.SERVERBOUND;
        }

        @Override
        public ConnectionProtocol protocol() {
            return ConnectionProtocol.PLAY;
        }

        @Override
        public void onDisconnect(DisconnectionDetails details) {}

        @Override
        public boolean isAcceptingMessages() {
            return true;
        }
    }

    private static final class NestedListener implements PacketListener {
        private final Object connection;

        NestedListener(Object connection) {
            this.connection = connection;
        }

        public Connection getConnection() {
            return (Connection) connection;
        }

        @Override
        public PacketFlow flow() {
            return PacketFlow.SERVERBOUND;
        }

        @Override
        public ConnectionProtocol protocol() {
            return ConnectionProtocol.PLAY;
        }

        @Override
        public void onDisconnect(DisconnectionDetails details) {}

        @Override
        public boolean isAcceptingMessages() {
            return true;
        }
    }

    public static PacketListener listener(boolean nested, Object connection) {
        return nested ? new NestedListener(connection) : new PackagedListener(connection);
    }

    static final class PackagedEvent {
        private final PoseStack pose = new PoseStack();
        private TriState result = TriState.DEFAULT;

        public void setResult(TriState result) {
            this.result = result;
        }

        public TriState getResult() {
            return result;
        }

        public PoseStack getPoseStack() {
            return pose;
        }
    }

    private static final class NestedEvent {
        private final PoseStack pose = new PoseStack();
        private TriState result = TriState.DEFAULT;

        public void setResult(TriState result) {
            this.result = result;
        }

        public TriState getResult() {
            return result;
        }

        public PoseStack getPoseStack() {
            return pose;
        }
    }

    public static Object event(boolean nested) {
        return nested ? new NestedEvent() : new PackagedEvent();
    }

    static final class PackagedLibrary {
        public boolean canBurn() {
            return false;
        }

        public CompoundTag serialize(HolderLookup.Provider provider) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("own", 5);
            return tag;
        }

        public Object getModLoader() {
            return "own loader";
        }

        public java.util.Collection<?> getIngredients(mezz.jei.api.recipe.RecipeIngredientRole role) {
            return List.of("own", role);
        }

        public ItemInteractionResult placeInWorld(Level level, BlockItem item, Player player, InteractionHand hand, BlockHitResult hit) {
            return ItemInteractionResult.SUCCESS;
        }
    }

    private static final class NestedLibrary {
        public boolean canBurn() {
            return false;
        }

        public CompoundTag serialize(HolderLookup.Provider provider) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("own", 5);
            return tag;
        }

        public Object getModLoader() {
            return "own loader";
        }

        public java.util.Collection<?> getIngredients(mezz.jei.api.recipe.RecipeIngredientRole role) {
            return List.of("own", role);
        }

        public ItemInteractionResult placeInWorld(Level level, BlockItem item, Player player, InteractionHand hand, BlockHitResult hit) {
            return ItemInteractionResult.SUCCESS;
        }
    }

    public static Object library(boolean nested) {
        return nested ? new NestedLibrary() : new PackagedLibrary();
    }

    static final class PackagedOldEnum {
        public static final PackagedOldEnum FIRST = new PackagedOldEnum();

        public static PackagedOldEnum[] values() {
            return new PackagedOldEnum[] {FIRST};
        }

        public static PackagedOldEnum valueOf(String name) {
            if (!name.equals("FIRST")) throw new IllegalArgumentException(name);
            return FIRST;
        }

        public String name() {
            return "FIRST";
        }

        @Override
        public String toString() {
            return "shown otherwise";
        }
    }

    private static final class NestedOldEnum {
        public static final NestedOldEnum FIRST = new NestedOldEnum();

        public static NestedOldEnum[] values() {
            return new NestedOldEnum[] {FIRST};
        }

        public static NestedOldEnum valueOf(String name) {
            if (!name.equals("FIRST")) throw new IllegalArgumentException(name);
            return FIRST;
        }

        public String name() {
            return "FIRST";
        }

        @Override
        public String toString() {
            return "shown otherwise";
        }
    }

    public static Object oldEnum(boolean nested) {
        return nested ? new NestedOldEnum() : new PackagedOldEnum();
    }

    static final class PackagedConfiguration {
        public static final Codec<Object> CODEC = Codec.INT.xmap(i -> (Object) i, o -> 9);
    }

    private static final class NestedConfiguration {
        public static final Codec<Object> CODEC = Codec.INT.xmap(i -> (Object) i, o -> 9);
    }

    public static Object configuration(boolean nested) {
        return nested ? new NestedConfiguration() : new PackagedConfiguration();
    }

    static final class PackagedFoodValues {
        public final int hunger;
        public final float saturation;

        public PackagedFoodValues(int hunger, float saturation) {
            this.hunger = hunger;
            this.saturation = saturation;
        }
    }

    private static final class NestedFoodValues {
        public final int hunger;
        public final float saturation;

        public NestedFoodValues(int hunger, float saturation) {
            this.hunger = hunger;
            this.saturation = saturation;
        }
    }

    public static Object foodValues(boolean nested, int hunger, float saturation) {
        return nested ? new NestedFoodValues(hunger, saturation) : new PackagedFoodValues(hunger, saturation);
    }

    static final class PackagedMembers {
        public int open = 1;
        int closed = 2;

        public PackagedMembers() {}

        PackagedMembers(int closed) {
            this.closed = closed;
        }

        public String open() {
            return "open";
        }

        String closed() {
            return "closed";
        }
    }

    private static final class NestedMembers {
        public int open = 1;
        int closed = 2;

        public NestedMembers() {}

        NestedMembers(int closed) {
            this.closed = closed;
        }

        public String open() {
            return "open";
        }

        String closed() {
            return "closed";
        }
    }

    public static Object members(boolean nested) {
        return nested ? new NestedMembers() : new PackagedMembers();
    }
}
