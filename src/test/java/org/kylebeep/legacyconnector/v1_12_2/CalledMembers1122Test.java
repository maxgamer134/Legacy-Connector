package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.*;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.advancements.Advancement;
import legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementTreeNode;
import legacyconnector.v1_12_2.net.minecraft.advancements.DisplayInfo;
import legacyconnector.v1_12_2.net.minecraft.advancements.FrameType;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiBeacon;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.JsonUtils;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.world.IWorldEventListener;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootContext;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.EntityHasProperty;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootCondition;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootConditionManager;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.properties.EntityOnFire;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.BakedItemModel;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.TreeNodePosition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Members of the game and of Forge that 1.12.2 mods call and the layer answered with nothing. */
class CalledMembers1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** An advancement of a mod's own tree. */
    private static final class Node extends Advancement {
        final List<Advancement> children = new ArrayList<>();
        AdvancementNode modern;

        Node(String id, Node parent, DisplayInfo display) {
            super(new ResourceLocation("test", id), parent, display, null, Map.of(), new String[0][]);
            if (parent != null) parent.children.add(this);
        }

        @Override
        public Iterable<Advancement> getChildren() {
            return children;
        }
    }

    private static DisplayInfo display() {
        return new DisplayInfo(ItemStack.EMPTY, new TextComponentString("t"), new TextComponentString("d"), null, FrameType.TASK, true, true, false);
    }

    /** The same tree in the modern game, whose own layout is the same algorithm. */
    private static AdvancementNode modern(Node node, AdvancementNode parent, List<Node> all) {
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test", node.getId().getPath());
        Optional<net.minecraft.advancements.DisplayInfo> shown = node.getDisplay() == null ? Optional.empty()
                : Optional.of(new net.minecraft.advancements.DisplayInfo(net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.network.chat.Component.empty(),
                        net.minecraft.network.chat.Component.empty(), Optional.empty(), net.minecraft.advancements.AdvancementType.TASK, true, true, false));
        var value = new net.minecraft.advancements.Advancement(Optional.empty(), shown, net.minecraft.advancements.AdvancementRewards.EMPTY, Map.of(),
                new net.minecraft.advancements.AdvancementRequirements(List.of()), false);
        AdvancementNode out = new AdvancementNode(new AdvancementHolder(id, value), parent);
        node.modern = out;
        all.add(node);
        for (Advancement child : node.children) out.addChild(modern((Node) child, out, all));
        return out;
    }

    /** The order of a node's children is the game's: the modern one keeps them in a set. */
    private static void takeOrder(Node node, Map<AdvancementNode, Node> of) {
        node.children.clear();
        for (AdvancementNode child : node.modern.children()) node.children.add(of.get(child));
        for (Advancement child : node.children) takeOrder((Node) child, of);
    }

    @Test
    void aTabIsLaidOutAsTheGameDoes() {
        Random random = new Random(12);
        for (int tree = 0; tree < 200; tree++) {
            List<Node> nodes = new ArrayList<>();
            nodes.add(new Node("root", null, display()));
            int size = 1 + random.nextInt(40);
            for (int i = 1; i < size; i++) nodes.add(new Node("n" + i, nodes.get(random.nextInt(nodes.size())), random.nextInt(6) == 0 ? null : display()));
            List<Node> all = new ArrayList<>();
            AdvancementNode root = modern(nodes.get(0), null, all);
            Map<AdvancementNode, Node> of = new java.util.IdentityHashMap<>();
            for (Node node : all) of.put(node.modern, node);
            takeOrder(nodes.get(0), of);
            TreeNodePosition.run(root);
            AdvancementTreeNode.layout(nodes.get(0));
            for (Node node : all) {
                if (node.getDisplay() == null) continue;
                var expected = node.modern.advancement().display().orElseThrow();
                assertEquals(expected.getX(), node.getDisplay().getX(), node.getId() + " of tree " + tree);
                assertEquals(expected.getY(), node.getDisplay().getY(), node.getId() + " of tree " + tree);
            }
        }
    }

    @Test
    void anInvisibleRootHasNoTab() {
        assertThrows(IllegalArgumentException.class, () -> AdvancementTreeNode.layout(new Node("root", null, null)));
    }

    /** The game's own advancement is placed too: that is the one the players are sent. */
    @Test
    void theGamesDisplayMoves() {
        Node node = new Node("root", null, display());
        AdvancementNode modern = modern(node, null, new ArrayList<>());
        modern.advancement().display().orElseThrow().setLocation(4, 4);
        AdvancementTreeNode.layout(new Advancement(modern.holder()));
        assertEquals(0, modern.advancement().display().orElseThrow().getX());
        assertEquals(0, modern.advancement().display().orElseThrow().getY());
    }

    private static final Gson GSON = new GsonBuilder().registerTypeHierarchyAdapter(LootCondition.class, new LootConditionManager.Serializer())
            .registerTypeHierarchyAdapter(LootContext.EntityTarget.class, new LootContext.EntityTarget.Serializer()).create();

    @Test
    void theEntityConditionIsReadAndWritten() {
        String json = "{\"condition\":\"minecraft:entity_properties\",\"entity\":\"killer\",\"properties\":{\"minecraft:on_fire\":true}}";
        var condition = assertInstanceOf(EntityHasProperty.class, GSON.fromJson(json, LootCondition.class));
        assertEquals(1, condition.properties.length);
        assertInstanceOf(EntityOnFire.class, condition.properties[0]);
        assertEquals(LootContext.EntityTarget.KILLER, condition.target);
        assertEquals(com.google.gson.JsonParser.parseString(json), GSON.toJsonTree(condition, LootCondition.class));
        assertThrows(com.google.gson.JsonSyntaxException.class, () -> GSON.fromJson("{\"condition\":\"entity_properties\"}", LootCondition.class));
    }

    @Test
    void jsonByClassAndConditionsByName() {
        assertEquals(List.of("a"), JsonUtils.gsonDeserialize(CraftingHelper.GSON, "[\"a\"]", List.class));
        assertThrows(Exception.class, () -> JsonUtils.gsonDeserialize(CraftingHelper.GSON, "[a]", List.class), "not lenient");
        JsonObject json = JsonUtils.gsonDeserialize(CraftingHelper.GSON, "{\"no\":[{\"type\":\"forge:false\"}],\"yes\":[]}", JsonObject.class);
        assertFalse(CraftingHelper.processConditions(json, "no", null));
        assertTrue(CraftingHelper.processConditions(json, "yes", null));
        assertTrue(CraftingHelper.processConditions(json, "missing", null));
        assertEquals("{\n  \"a\": \"<\"\n}", CraftingHelper.GSON.toJson(Map.of("a", "<")));
    }

    @Test
    void aFlatModelOfFourPartsHasItsGuiSide() {
        assertNotNull(new BakedItemModel(ImmutableList.of(), null, ImmutableMap.of(), null).guiModel);
        assertNull(new BakedItemModel(ImmutableList.of(), null, ImmutableMap.of(), null, false).guiModel);
    }

    @Test
    void theBeaconButtonKnowsItsScreen() throws ReflectiveOperationException {
        var button = Class.forName(GuiBeacon.class.getName() + "$PowerButton");
        assertSame(GuiBeacon.class, button.getDeclaredField("field_146150_o").getType());
    }

    @Test
    void aParticleByNumberIsToldToTheListeners() {
        var world = new testmod1122.OwnWorld1122.Building();
        List<String> told = new ArrayList<>();
        var listener = (IWorldEventListener) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {IWorldEventListener.class}, (proxy, method, args) -> {
            if (method.getName().equals("spawnParticle")) told.add(args[0] + " " + args[1] + " " + args[2] + " " + args[7] + " " + java.util.Arrays.toString((int[]) args[args.length - 1]));
            if (method.getName().equals("hashCode")) return 1;
            if (method.getName().equals("equals")) return proxy == args[0];
            return null;
        });
        world.addEventListener(listener);
        world.spawnParticle(11, true, 1, 2, 3, 4, 5, 6, 7);
        world.removeEventListener(listener);
        assertEquals(List.of("11 true 1.0 6.0 [7]"), told);
    }
}
