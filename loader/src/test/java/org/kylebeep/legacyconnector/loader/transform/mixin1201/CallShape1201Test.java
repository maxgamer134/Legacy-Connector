package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A @WrapOperation of 1.19.2's font.drawShadow(poseStack, ...) gets a wrapper of 1.21.1's graphics.drawString(font, ...). */
class CallShape1201Test {
    private static final String OLD = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/util/FormattedCharSequence;FFI)I";

    /** A hook into another mod's class at a Minecraft call 1.21.1 names otherwise: the mod's 1.21.1 build is hooked at the new name, a hosted one stays as it was. */
    @Test
    void aRenamedCallInALibraryIsFoundByBothNames() {
        String same = "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z", stack = "Lnet/minecraft/world/item/ItemStack;";
        assertEquals(List.of(stack + "isSameItemSameTags" + same, stack + "isSameItemSameComponents" + same),
                libraryPoints(CallShape1201.WRAP_OPERATION, stack + "isSameItemSameTags" + same, true));
        assertEquals(List.of(stack + "isSameItemSameComponents" + same),
                libraryPoints("Lorg/spongepowered/asm/mixin/injection/Redirect;", stack + "isSameItemSameTags" + same, false));
        assertEquals(List.of(stack + "getCount()I"), libraryPoints(CallShape1201.WRAP_OPERATION, stack + "getCount()I", true));
    }

    private static List<String> libraryPoints(String injector, String call, boolean several) {
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", call));
        AnnotationNode hook = new AnnotationNode(injector);
        hook.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("grabMatching")), "at", several ? new ArrayList<>(List.of(at)) : at));
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "same", "()V", null, null);
        h.visibleAnnotations = new ArrayList<>(List.of(hook));
        ClassNode node = new ClassNode();
        node.name = "mod/FillMixin";
        node.methods.add(h);
        HostIndex noLibraries = (HostIndex) java.lang.reflect.Proxy.newProxyInstance(HostIndex.class.getClassLoader(), new Class<?>[] {HostIndex.class},
                (proxy, method, args) -> method.getReturnType() == boolean.class ? false : null);
        InjectionRepair.run(node, List.of("library/FillPacket"), noLibraries, java.util.Map.of(), new InjectionRepair.Counts());
        Object v = hook.values.get(3);
        List<String> out = new ArrayList<>();
        for (Object o : v instanceof List<?> l ? l : List.of(v)) out.add(InjectionRepair.string((AnnotationNode) o, "target"));
        return out;
    }

    @Test
    void wrapOperationOfDrawShadowFollowsDrawString() {
        CallShape1201.Row row = TargetRemap.callShape("net/minecraft/client/gui/Font", "drawShadow", OLD);
        assertNotNull(row);
        ClassNode node = new ClassNode();
        node.name = "mod/ChatMixin";
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "drawItems",
                "(Lnet/minecraft/client/gui/Font;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/util/FormattedCharSequence;FFILcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)I", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/client/gui/Font;drawShadow" + OLD));
        AnnotationNode wrap = new AnnotationNode(CallShape1201.WRAP_OPERATION);
        wrap.values = new ArrayList<>(List.of("method", List.of("render"), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(wrap));
        node.methods.add(h);
        assertTrue(CallShape1201.wrap(node, h, wrap, "net/minecraft/client/gui/Font", OLD, row));
        assertFalse(h.visibleAnnotations.contains(wrap));
        MethodNode w = node.methods.get(1);
        assertEquals("(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIILcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)I", w.desc);
        assertTrue(w.visibleAnnotations.contains(wrap));
        assertEquals("Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I", at.values.get(3));
        List<String> calls = new ArrayList<>();
        for (var in : w.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name);
        assertEquals(List.of("pose", "toFloat", "toFloat", "drawShadow", "drawItems"), calls);
    }

    @Test
    void wrapOperationOfAnInstanceCallThatBecameStaticPassesTheMethodsArgumentsOn() {
        // 1.20.1 potion.getName(prefix) in PotionItem.getDescriptionId(stack); 1.21.1 static Potion.getName(Optional<Holder<Potion>>, prefix).
        // The handler also takes the stack, an argument of getDescriptionId (MixinExtras)
        String old = "(Ljava/lang/String;)Ljava/lang/String;";
        String potion = "net/minecraft/world/item/alchemy/Potion";
        CallShape1201.Row row = TargetRemap.callShape(potion, "getName", old);
        assertNotNull(row);
        assertTrue(row.newStatic());
        ClassNode node = new ClassNode();
        node.name = "mod/PotionTooltipMixin";
        MethodNode h = new MethodNode(Opcodes.ACC_PUBLIC, "describe",
                "(L" + potion + ";Ljava/lang/String;Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "L" + potion + ";getName" + old));
        AnnotationNode wrap = new AnnotationNode(CallShape1201.WRAP_OPERATION);
        wrap.values = new ArrayList<>(List.of("method", List.of("getDescriptionId"), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(wrap));
        node.methods.add(h);
        assertTrue(CallShape1201.wrap(node, h, wrap, potion, old, row));
        MethodNode w = node.methods.get(1);
        assertEquals("(Ljava/util/Optional;Ljava/lang/String;Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;", w.desc);
        assertEquals("L" + potion + ";getName(Ljava/util/Optional;Ljava/lang/String;)Ljava/lang/String;", at.values.get(3));
        List<String> calls = new ArrayList<>();
        for (var in : w.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name);
        assertEquals(List.of("potionOf", "potionName", "describe"), calls);
        // the stack is the wrapper's last argument (slot 4 after this, optional, prefix, operation), passed to the handler as its last
        org.objectweb.asm.tree.AbstractInsnNode beforeCall = w.instructions.getLast().getPrevious().getPrevious();
        assertEquals(4, ((org.objectweb.asm.tree.VarInsnNode) beforeCall).var);
    }

    @Test
    void modifyExpressionValueOfTheLureLevelModifiesTheFishingSeconds() {
        // 1.20.1 FishingRodItem.use: EnchantmentHelper.getFishingSpeedBonus(stack) (Lure level); 1.21.1 getFishingTimeReduction(level, stack, entity)
        // (seconds). The handler (a worn item adding levels) also takes use's arguments (MixinExtras)
        String helper = "net/minecraft/world/item/enchantment/EnchantmentHelper";
        String old = "(Lnet/minecraft/world/item/ItemStack;)I";
        CallShape1201.Row row = TargetRemap.callShape(helper, "getFishingSpeedBonus", old);
        assertNotNull(row);
        ClassNode node = new ClassNode();
        node.name = "mod/FishingRodItemMixin";
        String args = "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;";
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "getFishingSpeedBonus", "(I" + args + ")I", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "L" + helper + ";getFishingSpeedBonus" + old));
        AnnotationNode mev = new AnnotationNode(CallShape1201.MODIFY_EXPRESSION);
        mev.values = new ArrayList<>(List.of("method", List.of("use"), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(mev));
        node.methods.add(h);
        assertTrue(CallShape1201.wrap(node, h, mev, helper, old, row));
        assertFalse(h.visibleAnnotations.contains(mev));
        MethodNode w = node.methods.get(1);
        assertEquals("(F" + args + ")F", w.desc);
        assertTrue(w.visibleAnnotations.contains(mev));
        assertEquals("L" + helper + ";getFishingTimeReduction(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;)F",
                at.values.get(3));
        List<String> calls = new ArrayList<>();
        for (var in : w.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name + mi.desc);
        assertEquals(List.of("fishingSpeedLevel(F)I", "getFishingSpeedBonus(I" + args + ")I", "fishingSpeedSeconds(IF)F"), calls);
    }

    @Test
    void redirectOfTheCraftingGridLookupTakesTheInputAndAnswersAHolder() {
        // 1.20.1 CraftingMenu.slotChangedCraftingGrid: recipeManager.getRecipeFor(CRAFTING, container, level) -> Optional<Recipe>; 1.21.1:
        // getRecipeFor(CRAFTING, input, level, lastHolder) -> Optional<RecipeHolder>. The static handler also captures the method's five arguments
        String rm = "net/minecraft/world/item/crafting/RecipeManager";
        String type = "Lnet/minecraft/world/item/crafting/RecipeType;";
        String old = "(" + type + "Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;";
        CallShape1201.Row row = TargetRemap.callShape(rm, "getRecipeFor", old);
        assertNotNull(row);
        assertEquals("slotChangedCraftingGrid", row.scope());
        String args = "Lnet/minecraft/world/inventory/AbstractContainerMenu;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;"
                + "Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/inventory/ResultContainer;";
        ClassNode node = new ClassNode();
        node.name = "mod/CraftingMenuMixin";
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "getRecipe",
                "(L" + rm + ";" + type + "Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;" + args + ")Ljava/util/Optional;", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "L" + rm + ";getRecipeFor" + old));
        AnnotationNode redirect = new AnnotationNode(CallShape1201.REDIRECT);
        redirect.values = new ArrayList<>(List.of("method", List.of("slotChangedCraftingGrid"), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(redirect));
        node.methods.add(h);
        assertTrue(CallShape1201.wrap(node, h, redirect, rm, old, row));
        MethodNode w = node.methods.get(1);
        assertEquals("(L" + rm + ";" + type + "Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;"
                + "Lnet/minecraft/world/item/crafting/RecipeHolder;" + args + ")Ljava/util/Optional;", w.desc);
        List<String> calls = new ArrayList<>();
        for (var in : w.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name);
        assertEquals(List.of("container", "getRecipe", "holderOptionalOf"), calls);
    }

    @Test
    void theSkullIsDrawnWithTheColourlessOverload() {
        String ps = "Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;";
        assertEquals("renderToBuffer(" + ps + "II)V", TargetRemap.at("net/minecraft/client/model/SkullModelBase", "renderToBuffer", "(" + ps + "IIFFFF)V"));
    }

    @Test
    void wrapWithConditionOfTheHandDrawWithAPoseStackFollowsTheNewCall() {
        // 1.20.1 renderItemInHand(poseStack, camera, partialTick); 1.21.1 renderItemInHand(camera, partialTick, projection): the handler answers whether it draws
        String old = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/Camera;F)V";
        CallShape1201.Row row = TargetRemap.callShape("net/minecraft/client/renderer/GameRenderer", "renderItemInHand", old);
        assertNotNull(row);
        ClassNode node = new ClassNode();
        node.name = "mod/GameRendererMixin";
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "drawHand",
                "(Lnet/minecraft/client/renderer/GameRenderer;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/Camera;F)Z", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand" + old));
        AnnotationNode wrap = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/WrapWithCondition;");
        wrap.values = new ArrayList<>(List.of("method", List.of("renderLevel"), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(wrap));
        node.methods.add(h);
        assertTrue(CallShape1201.wrap(node, h, wrap, "net/minecraft/client/renderer/GameRenderer", old, row));
        MethodNode w = node.methods.get(1);
        assertEquals("(Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/Camera;FLorg/joml/Matrix4f;)Z", w.desc);
        assertTrue(w.visibleAnnotations.contains(wrap));
        assertEquals("Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/Camera;FLorg/joml/Matrix4f;)V", at.values.get(3));
        List<String> calls = new ArrayList<>();
        for (var in : w.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name);
        assertEquals(List.of("freshPoseStack", "drawHand"), calls);
        assertEquals(Opcodes.IRETURN, w.instructions.getLast().getOpcode());
    }

    @Test
    void wrapWithConditionOfACallReturningAValueIsLeftAlone() {
        // a condition can only skip a call that returns nothing
        CallShape1201.Row row = TargetRemap.callShape("net/minecraft/client/gui/Font", "drawShadow", OLD);
        ClassNode node = new ClassNode();
        node.name = "mod/ChatMixin";
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "skip",
                "(Lnet/minecraft/client/gui/Font;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/util/FormattedCharSequence;FFI)Z", null, null);
        AnnotationNode wrap = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;");
        wrap.values = new ArrayList<>(List.of("method", List.of("render")));
        h.visibleAnnotations = new ArrayList<>(List.of(wrap));
        node.methods.add(h);
        assertFalse(CallShape1201.wrap(node, h, wrap, "net/minecraft/client/gui/Font", OLD, row));
    }

    private static final String ACCEPTOR = "net/neoforged/neoforge/network/bundle/PacketAndPayloadAcceptor";

    private static MethodNode consumerRedirect(ClassNode node, String method, AnnotationNode[] holder) {
        MethodNode h = new MethodNode(Opcodes.ACC_PUBLIC, "onSend", "(Ljava/util/function/Consumer;Ljava/lang/Object;)V", null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V", "ordinal", 3));
        AnnotationNode redirect = new AnnotationNode(CallShape1201.REDIRECT);
        redirect.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(method)), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(redirect));
        node.methods.add(h);
        holder[0] = at;
        return h;
    }

    @Test
    void redirectOfTheConsumerInSendPairingDataFollowsTheFluentAcceptor() {
        // 1.20.1 sendPairingData sent through a Consumer; 1.21.1 through NeoForge's acceptor, whose accept answers the acceptor
        ClassNode node = new ClassNode();
        node.name = "mod/ServerEntityMixin";
        AnnotationNode[] at = new AnnotationNode[1];
        MethodNode h = consumerRedirect(node, "sendPairingData(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V", at);
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        HostIndex idx = new HostIndex() {
            public boolean hasClass(String owner) { return "net/minecraft/server/level/ServerEntity".equals(owner); }
            public Lookup methods(String owner, String name) {
                if (!hasClass(owner)) return null;
                String d = "(Lnet/minecraft/server/level/ServerPlayer;L" + ACCEPTOR + ";)V";
                return "sendPairingData".equals(name) ? new Lookup(List.of(d), List.of(d), true) : new Lookup(List.of(), List.of(), true);
            }
            public Boolean isStatic(String owner, String name, String d) { return hasClass(owner) ? Boolean.FALSE : null; }
            public Boolean hasField(String owner, String name) { return null; }
        };
        assertTrue(InjectionRepair.run(node, List.of("net/minecraft/server/level/ServerEntity"), idx, java.util.Map.of(), counts));
        MethodNode w = node.methods.stream().filter(m -> m.name.endsWith("$mcc1201call")).findFirst().orElse(null);
        assertNotNull(w, "a wrapper of the acceptor's call: " + counts.notes);
        assertEquals("(L" + ACCEPTOR + ";Lnet/minecraft/network/protocol/Packet;)L" + ACCEPTOR + ";", w.desc);
        assertEquals("L" + ACCEPTOR + ";accept(Lnet/minecraft/network/protocol/Packet;)L" + ACCEPTOR + ";", at[0].values.get(3));
        List<String> calls = new ArrayList<>();
        for (var in : w.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name);
        assertEquals(List.of("packetSink", "onSend"), calls);
        assertEquals(Opcodes.ARETURN, w.instructions.getLast().getOpcode(), "answers the receiver");
    }

    @Test
    void aScopedRowLeavesTheSameCallInOtherMethodsAlone() {
        ClassNode node = new ClassNode();
        node.name = "mod/ServerEntityMixin";
        AnnotationNode[] at = new AnnotationNode[1];
        MethodNode h = consumerRedirect(node, "sendChanges()V", at);
        CallShape1201.Row row = TargetRemap.callShape("java/util/function/Consumer", "accept", "(Ljava/lang/Object;)V");
        assertNotNull(row);
        assertEquals("sendPairingData", row.scope());
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        HostIndex idx = new HostIndex() {
            public boolean hasClass(String owner) { return "net/minecraft/server/level/ServerEntity".equals(owner); }
            public Lookup methods(String owner, String name) {
                if (!hasClass(owner)) return null;
                return "sendChanges".equals(name) ? new Lookup(List.of("()V"), List.of("()V"), true) : new Lookup(List.of(), List.of(), true);
            }
            public Boolean isStatic(String owner, String name, String d) { return hasClass(owner) ? Boolean.FALSE : null; }
            public Boolean hasField(String owner, String name) { return null; }
        };
        InjectionRepair.run(node, List.of("net/minecraft/server/level/ServerEntity"), idx, java.util.Map.of(), counts);
        assertEquals(1, node.methods.size(), "no wrapper");
        assertEquals("Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V", at[0].values.get(3));
    }

    /** No class of the host index: TerraBlender, a library the pack runs as its NeoForge 1.21.1 build. */
    private static final HostIndex NO_HOSTS = new HostIndex() {
        public boolean hasClass(String owner) { return false; }
        public Lookup methods(String owner, String name) { return null; }
        public Boolean isStatic(String owner, String name, String d) { return null; }
        public Boolean hasField(String owner, String name) { return null; }
    };

    private static MethodNode configRedirect(ClassNode node, String owner, String name, String desc, AnnotationNode[] holder) {
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "create", "(L" + owner + ";" + desc.substring(1), null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "L" + owner + ";" + name + desc));
        AnnotationNode redirect = new AnnotationNode(CallShape1201.REDIRECT);
        redirect.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("<init>")), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(redirect));
        node.methods.add(h);
        holder[0] = at;
        return h;
    }

    @Test
    void aRedirectIntoALibraryClassFollowsTheLibrarysNewCall() {
        // TerraBlender 3.0 config.addNumber(comment, key, default, min, max) in TerraBlenderConfig.<init>; 4.x addNumber("general.key", default, min, max, comment).
        // The handler gets the old operands: the key without its section (TerraBlenderCompat.sectionKey)
        String config = "terrablender/config/Config";
        String old = "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Number;Ljava/lang/Number;Ljava/lang/Number;)Ljava/lang/Number;";
        ClassNode node = new ClassNode();
        node.name = "mod/MixinTerrablenderConfig";
        AnnotationNode[] at = new AnnotationNode[1];
        configRedirect(node, config, "addNumber", old, at);
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        assertTrue(InjectionRepair.run(node, List.of("terrablender/config/TerraBlenderConfig"), NO_HOSTS, java.util.Map.of(), counts), counts.notes.toString());
        assertEquals("L" + config + ";addNumber(Ljava/lang/String;Ljava/lang/Number;Ljava/lang/Number;Ljava/lang/Number;Ljava/lang/String;)Ljava/lang/Number;", at[0].values.get(3));
        MethodNode w = node.methods.stream().filter(m -> m.name.endsWith("$mcc1201call")).findFirst().orElse(null);
        assertNotNull(w, "a wrapper of the new call: " + counts.notes);
        assertEquals("(L" + config + ";Ljava/lang/String;Ljava/lang/Number;Ljava/lang/Number;Ljava/lang/Number;Ljava/lang/String;)Ljava/lang/Number;", w.desc);
        List<String> calls = new ArrayList<>();
        for (var in : w.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name);
        assertEquals(List.of("sectionKey", "create"), calls);
    }

    @Test
    void aRedirectOfAMinecraftCallInAClassOutsideTheHostIndexIsLeftAlone() {
        // the class may be another hosted mod's: its Minecraft calls are the layer's to rewrite, not a W row's
        ClassNode node = new ClassNode();
        node.name = "mod/OtherModScreenMixin";
        AnnotationNode[] at = new AnnotationNode[1];
        configRedirect(node, "net/minecraft/client/gui/Font", "drawShadow", OLD, at);
        InjectionRepair.run(node, List.of("othermod/client/SomeScreen"), NO_HOSTS, java.util.Map.of(), new InjectionRepair.Counts());
        assertEquals(1, node.methods.size(), "no wrapper");
        assertEquals("Lnet/minecraft/client/gui/Font;drawShadow" + OLD, at[0].values.get(3));
    }

    private static MethodNode wrapped(String owner, String name, String desc, String handler) {
        CallShape1201.Row row = TargetRemap.callShape(owner, name, desc);
        assertNotNull(row, owner + "." + name + desc);
        ClassNode node = new ClassNode();
        node.name = "mod/DrawMixin";
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "hook", handler, null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", "L" + owner + ";" + name + desc));
        AnnotationNode wrap = new AnnotationNode(CallShape1201.WRAP_OPERATION);
        wrap.values = new ArrayList<>(List.of("method", List.of("draw"), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(wrap));
        node.methods.add(h);
        assertTrue(CallShape1201.wrap(node, h, wrap, owner, desc, row));
        assertEquals(row.target(), at.values.get(3));
        return node.methods.get(1);
    }

    private static List<String> calls(MethodNode w) {
        List<String> calls = new ArrayList<>();
        for (var in : w.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.name + mi.desc);
        return calls;
    }

    /** Subtle Effects' screen fire, Brewin' And Chewin's hearts and Elytra Trims' wings: calls with another name, a flag for a row, no colour. */
    @Test
    void renamedAndReshapedDrawCalls() {
        String op = "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;", vc = "Lcom/mojang/blaze3d/vertex/VertexConsumer;";
        MethodNode colour = wrapped("com/mojang/blaze3d/vertex/VertexConsumer", "color", "(FFFF)" + vc, "(" + vc + "FFFF" + op + ")" + vc);
        assertEquals("(" + vc + "FFFF" + op + ")" + vc, colour.desc);
        assertEquals("same(" + op + ")" + op, calls(colour).get(0));
        String gui = "net/minecraft/client/gui/Gui", heart = "Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Gui$HeartType;";
        MethodNode hearts = wrapped(gui, "renderHeart", "(" + heart + "IIIZZ)V", "(L" + gui + ";" + heart + "IIIZZ" + op + ")V");
        assertEquals("(L" + gui + ";" + heart + "IIZZZ" + op + ")V", hearts.desc);
        assertEquals(List.of("heartRow(Z)I", "heartDraw(" + op + ")" + op), calls(hearts).subList(0, 2));
        String elytra = "net/minecraft/client/model/ElytraModel", draw = "Lcom/mojang/blaze3d/vertex/PoseStack;" + vc + "II";
        MethodNode wings = wrapped(elytra, "renderToBuffer", "(" + draw + "FFFF)V", "(L" + elytra + ";" + draw + "FFFF" + op + ")V");
        assertEquals("(L" + elytra + ";" + draw + op + ")V", wings.desc);
        assertEquals(List.of("fullColor()F", "fullColor()F", "fullColor()F", "fullColor()F", "plainModelDraw(" + op + ")" + op), calls(wings).subList(0, 5));
    }

    private static AnnotationNode hook(ClassNode node, String kind, String method, String point, String target, String handler) {
        node.name = "mod/HookMixin";
        MethodNode h = new MethodNode(Opcodes.ACC_PRIVATE, "hook", handler, null, null);
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", point, "target", target));
        if (point.equals("FIELD")) at.values.addAll(List.of("opcode", Opcodes.GETFIELD));
        AnnotationNode injector = new AnnotationNode(kind);
        injector.values = new ArrayList<>(List.of("method", List.of(method), "at", at));
        h.visibleAnnotations = new ArrayList<>(List.of(injector));
        node.methods.add(h);
        return injector;
    }

    private static Object value(AnnotationNode a, String name) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (name.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static AnnotationNode at(AnnotationNode injector) {
        return (AnnotationNode) value(injector, "at");
    }

    private static boolean wrap(ClassNode node, AnnotationNode injector, String owner, String name, String desc) {
        CallShape1201.Row row = TargetRemap.callShape(owner, name, desc);
        assertNotNull(row, owner + "." + name + desc);
        return CallShape1201.wrap(node, node.methods.get(0), injector, owner, desc, row);
    }

    /** Mixin finds the argument of a @ModifyArg without index by the handler's type (VanillaBackport's camels, Species' disguises). */
    @Test
    void modifyArgWithoutAnIndexTakesTheOnlyArgumentOfItsType() {
        String camel = "net/minecraft/world/entity/animal/camel/Camel", sound = "Lnet/minecraft/sounds/SoundEvent;";
        ClassNode node = new ClassNode();
        AnnotationNode arg = hook(node, CallShape1201.MODIFY_ARG, "sitDown", "INVOKE", "L" + camel + ";playSound(" + sound + "FF)V", "(" + sound + ")" + sound);
        assertTrue(wrap(node, arg, camel, "playSound", "(" + sound + "FF)V"));
        assertEquals("L" + camel + ";makeSound(" + sound + ")V", value(at(arg), "target"));
        assertEquals(0, value(arg, "index"));
        assertEquals("(" + sound + ")" + sound, node.methods.get(1).desc);

        node = new ClassNode();
        arg = hook(node, CallShape1201.MODIFY_ARG, "setup", "INVOKE", "Lnet/minecraft/client/Camera;getMaxZoom(D)D", "(D)D");
        assertTrue(wrap(node, arg, "net/minecraft/client/Camera", "getMaxZoom", "(D)D"));
        assertEquals("(F)F", node.methods.get(1).desc);
        assertEquals(0, value(arg, "index"));
        assertEquals("Lnet/minecraft/client/Camera;getMaxZoom(F)F", value(at(arg), "target"));
    }

    /** Two arguments of the handler's type: Mixin refuses such a hook, so nothing is guessed here either. */
    @Test
    void modifyArgWithoutAnIndexOfTwoSuchArgumentsIsLeftAlone() {
        ClassNode node = new ClassNode();
        AnnotationNode arg = hook(node, CallShape1201.MODIFY_ARG, "render", "INVOKE", "Lnet/minecraft/client/gui/Font;drawShadow" + OLD, "(F)F");
        assertFalse(wrap(node, arg, "net/minecraft/client/gui/Font", "drawShadow", OLD));
        assertEquals(1, node.methods.size());
    }

    /** A row whose old arguments the new call has not ("-") serves the hooks that don't need them; a hook that does is left alone. */
    @Test
    void redirectThatNeedsAnArgumentTheNewCallLacksIsLeftAlone() {
        String camel = "net/minecraft/world/entity/animal/camel/Camel", desc = "(Lnet/minecraft/sounds/SoundEvent;FF)V";
        ClassNode node = new ClassNode();
        AnnotationNode redirect = hook(node, CallShape1201.REDIRECT, "sitDown", "INVOKE", "L" + camel + ";playSound" + desc, "(L" + camel + ";Lnet/minecraft/sounds/SoundEvent;FF)V");
        assertFalse(wrap(node, redirect, camel, "playSound", desc));
        assertEquals(1, node.methods.size());
    }

    /** Minecraft Comes Alive leaves its books out of the rewards: the field is still read, as a list of keys. */
    @Test
    void aFieldOfAnotherTypeStaysAFieldRead() {
        String rewards = "net/minecraft/advancements/AdvancementRewards", ids = "[Lnet/minecraft/resources/ResourceLocation;";
        ClassNode node = new ClassNode();
        AnnotationNode value = hook(node, CallShape1201.MODIFY_EXPRESSION, "grant", "FIELD", "L" + rewards + ";loot:" + ids, "(" + ids + ")" + ids);
        assertTrue(wrap(node, value, rewards, "loot", ":" + ids));
        assertEquals("FIELD", value(at(value), "value"));
        assertEquals("L" + rewards + ";loot:Ljava/util/List;", value(at(value), "target"));
        assertEquals(Opcodes.GETFIELD, value(at(value), "opcode"));
        MethodNode w = node.methods.get(1);
        assertEquals("(Ljava/util/List;)Ljava/util/List;", w.desc);
        assertEquals(List.of("rewardIds(Ljava/util/List;)" + ids, "hook(" + ids + ")" + ids, "rewardKeys(" + ids + "Ljava/util/List;)Ljava/util/List;"), calls(w));
    }

    /** The shadow's size is a method in 1.21.1 (Species' disguises): the redirected field read is that call. */
    @Test
    void theRedirectedShadowRadiusIsTheRenderersAnswer() {
        String renderer = "net/minecraft/client/renderer/entity/EntityRenderer", entity = "Lnet/minecraft/world/entity/Entity;";
        ClassNode node = new ClassNode();
        AnnotationNode redirect = hook(node, CallShape1201.REDIRECT, "render", "FIELD", "L" + renderer + ";shadowRadius:F", "(L" + renderer + ";" + entity + "DDDFF)F");
        assertTrue(wrap(node, redirect, renderer, "shadowRadius", ":F"));
        assertEquals("INVOKE", value(at(redirect), "value"));
        assertEquals("L" + renderer + ";getShadowRadius(" + entity + ")F", value(at(redirect), "target"));
        MethodNode w = node.methods.get(1);
        assertEquals("(L" + renderer + ";" + entity + entity + "DDDFF)F", w.desc);
        assertEquals(List.of("hook(L" + renderer + ";" + entity + "DDDFF)F", "shadow(FL" + renderer + ";" + entity + ")F"), calls(w));
    }
}
