package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;

/** S rows: a @ModifyArg into 1.19.2's GUI text path (Font.drawInternal with a matrix) moves with its call to 1.21.1's drawInBatch -> drawInternal. */
class ScopedRetarget1201Test {
    private static final String FONT = "net/minecraft/client/gui/Font";
    private static final String OLD = "drawInternal(Ljava/lang/String;FFILorg/joml/Matrix4f;ZZ)I";
    private static final String OLD_AT = "L" + FONT + ";drawInBatch(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;ZIIZ)I";
    private static final String NEW = "drawInBatch(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;IIZ)I";
    private static final String NEW_AT = "L" + FONT
            + ";drawInternal(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;IIZ)I";

    private static AnnotationNode modifyArg(String method, String target, Integer index) {
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", target));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/ModifyArg;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(method)), "at", at));
        if (index != null) a.values.addAll(List.of("index", index));
        return a;
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    private static final MethodNode COLOUR_HANDLER = new MethodNode(1, "modifyColor", "(I)I", null, null);

    @Test
    void theColourOfTheGuiTextPathMovesWithItsCall() {
        AnnotationNode a = modifyArg(OLD, OLD_AT, 3);
        assertTrue(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(a), List.of(FONT), "test", new InjectionRepair.Counts()));
        assertEquals(List.of(NEW), value(a, "method"));
        assertEquals(NEW_AT, value((AnnotationNode) value(a, "at"), "target"));
    }

    @Test
    void anArgumentOfAnotherTypeOrNoIndexIsLeftAlone() {
        // index 5 of the new call is the matrix: an int handler would modify another value
        assertFalse(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(modifyArg(OLD, OLD_AT, 5)), List.of(FONT), "test", new InjectionRepair.Counts()));
        // without an index Mixin picks the argument by type, and the new call has three ints
        assertFalse(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(modifyArg(OLD, OLD_AT, null)), List.of(FONT), "test", new InjectionRepair.Counts()));
    }

    @Test
    void otherOverloadsAndOtherCallsAreLeftAlone() {
        String host = "drawInternal(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;IIZ)I";
        AnnotationNode same = modifyArg(host, "L" + FONT + ";renderText(Ljava/lang/String;)F", 0);
        assertFalse(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(same), List.of(FONT), "test", new InjectionRepair.Counts()));
        assertEquals(List.of(host), value(same, "method"));
        AnnotationNode otherCall = modifyArg(OLD, "L" + FONT + ";isBidirectional()Z", 3);
        assertFalse(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(otherCall), List.of(FONT), "test", new InjectionRepair.Counts()));
        assertFalse(InjectionRepair.scopedRetarget(COLOUR_HANDLER, List.of(modifyArg(OLD, OLD_AT, 3)), List.of("net/minecraft/client/gui/GuiGraphics"), "test",
                new InjectionRepair.Counts()));
    }

    /** The loom's cast of the result's item for the preview colour moved from containerChanged to renderBg: a @Redirect of it moves along. */
    @Test
    void aRedirectOfTheLoomsBannerItemCallMovesToRenderBg() {
        String loom = "net/minecraft/client/gui/screens/inventory/LoomScreen";
        String getItem = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;";
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", getItem, "ordinal", 0));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Redirect;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("containerChanged")), "at", at));
        MethodNode handler = new MethodNode(1, "containerChanged", "(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/Item;", null, null);
        assertTrue(InjectionRepair.scopedRetarget(handler, List.of(a), List.of(loom), java.util.Map.of(a, List.of("()V")), "test", new InjectionRepair.Counts()));
        assertEquals(List.of("renderBg(Lnet/minecraft/client/gui/GuiGraphics;FII)V"), value(a, "method"));
        assertEquals(getItem, value(at, "target"));
        assertEquals(0, value(at, "ordinal"));
        // another call in containerChanged stays where it is
        AnnotationNode at2 = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at2.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/world/item/ItemStack;isEmpty()Z"));
        AnnotationNode other = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Redirect;");
        other.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("containerChanged")), "at", at2));
        assertFalse(InjectionRepair.scopedRetarget(handler, List.of(other), List.of(loom), java.util.Map.of(other, List.of("()V")), "test",
                new InjectionRepair.Counts()));
        assertEquals(List.of("containerChanged"), value(other, "method"));
    }

    /** A bed in a mod's own dimension: the hook names the method by its bare name and has no refmap. */
    @Test
    void aRedirectOfTheNaturalDimensionTestFollowsItWithoutARefmap() {
        String natural = "Lnet/minecraft/world/level/dimension/DimensionType;natural()Z";
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", natural));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Redirect;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("startSleepInBed")), "at", at));
        MethodNode handler = new MethodNode(2, "canSleep", "(Lnet/minecraft/world/level/dimension/DimensionType;)Z", null, null);
        assertTrue(InjectionRepair.scopedRetarget(handler, List.of(a), List.of("net/minecraft/server/level/ServerPlayer"), java.util.Map.of(), "test", new InjectionRepair.Counts()));
        // by the lambda's shape, not by its number, which is the compiler's (LambdaRows1201Test runs it through Mixin's matcher)
        assertEquals(List.of("name=/^lambda\\$startSleepInBed\\$\\d+$/ desc=/^\\(Lnet\\/minecraft\\/core\\/BlockPos;\\)Lcom\\/mojang\\/datafixers\\/util\\/Either;$/"),
                value(a, "method"));
        assertEquals(natural, value(at, "target"));
    }

    private static final String STACK = "net/minecraft/world/item/ItemStack";
    private static final String TOOLTIP = "getTooltipLines(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/TooltipFlag;)Ljava/util/List;";
    private static final String NAMES_AT = "L" + STACK + ";appendEnchantmentNames(Ljava/util/List;Lnet/minecraft/nbt/ListTag;)V";
    private static final String NAMES = "lc$enchantmentNames(Ljava/util/List;Lnet/minecraft/nbt/ListTag;)V";

    /** A tooltip mod changes the enchantment list 1.20.1's tooltip passed to appendEnchantmentNames: the layer's put-back method makes that call. */
    @Test
    void theEnchantmentNamesCallOfTheTooltipMovesIntoTheLayersMethod() {
        MethodNode tagHandler = new MethodNode(1, "hide", "(Lnet/minecraft/nbt/ListTag;)Lnet/minecraft/nbt/ListTag;", null, null);
        AnnotationNode full = modifyArg(TOOLTIP, NAMES_AT, 1);
        assertTrue(InjectionRepair.scopedRetarget(tagHandler, List.of(full), List.of(STACK), "test", new InjectionRepair.Counts()));
        assertEquals(List.of(NAMES), value(full, "method"));
        assertEquals(NAMES_AT, value((AnnotationNode) value(full, "at"), "target"));
        // a name-only selector (the refmap gives the descriptor) moves too, and then names the layer's method in full
        MethodNode linesHandler = new MethodNode(1, "lines", "(Ljava/util/List;)Ljava/util/List;", null, null);
        AnnotationNode named = modifyArg("getTooltipLines", NAMES_AT, 0);
        String desc = TOOLTIP.substring(TOOLTIP.indexOf('('));
        assertTrue(InjectionRepair.scopedRetarget(linesHandler, List.of(named), List.of(STACK), java.util.Map.of(named, List.of(desc)), "test",
                new InjectionRepair.Counts()));
        assertEquals(List.of(NAMES), value(named, "method"));
        // without an index (Mixin picks the argument by its type) it moves too: the call keeps its arguments
        AnnotationNode byType = modifyArg(TOOLTIP, NAMES_AT, null);
        assertTrue(InjectionRepair.scopedRetarget(tagHandler, List.of(byType), List.of(STACK), "test", new InjectionRepair.Counts()));
        assertEquals(List.of(NAMES), value(byType, "method"));
        // without the refmap's descriptor the one row of that name and that call says which method it was (names written into the class, remap=false)
        AnnotationNode bare = modifyArg("getTooltipLines", NAMES_AT, 0);
        assertTrue(InjectionRepair.scopedRetarget(linesHandler, List.of(bare), List.of(STACK), "test", new InjectionRepair.Counts()));
        assertEquals(List.of(NAMES), value(bare, "method"));
        // ... and a call no row names proves nothing
        AnnotationNode other = modifyArg("getTooltipLines", "Ljava/util/List;add(Ljava/lang/Object;)Z", 0);
        assertFalse(InjectionRepair.scopedRetarget(linesHandler, List.of(other), List.of(STACK), "test", new InjectionRepair.Counts()));
    }

    private static final String SERVER = "net/minecraft/server/network/ServerGamePacketListenerImpl";
    private static final String PACKET = "(Lnet/minecraft/network/protocol/common/ServerboundCustomPayloadPacket;)V";
    private static final String HOOK = "Llegacyconnector/v1_20_1/net/minecraftforge/network/NetworkHooks;onCustomPayload("
            + "Llegacyconnector/v1_20_1/net/minecraftforge/network/ICustomPacket;Lnet/minecraft/network/Connection;)Z";

    /** Supplementaries' ink changes how a page is written, in both methods that wrote a book: one handler, two names, no index. */
    @Test
    void oneHandlerForBothMethodsThatWriteABookMovesWithTheirCall() {
        String call = "L" + SERVER + ";updateBookPages(Ljava/util/List;Ljava/util/function/UnaryOperator;Lnet/minecraft/world/item/ItemStack;)V";
        String op = "Ljava/util/function/UnaryOperator;";
        MethodNode handler = new MethodNode(2, "ink", "(Ljava/util/List;" + op + "Lnet/minecraft/world/item/ItemStack;)" + op, null, null);
        AnnotationNode a = modifyArg("signBook", call, null);
        a.values.set(1, new ArrayList<>(List.of("signBook", "updateBookContents")));
        assertTrue(InjectionRepair.scopedRetarget(handler, List.of(a), List.of(SERVER), "test", new InjectionRepair.Counts()));
        assertEquals(List.of("lc$signBook(Lnet/minecraft/server/network/FilteredText;Ljava/util/List;I)V", "lc$updateBookContents(Ljava/util/List;I)V"), value(a, "method"));
        assertEquals(call, value((AnnotationNode) value(a, "at"), "target"));
        // one name alone moves too
        AnnotationNode one = modifyArg("signBook", call, null);
        assertTrue(InjectionRepair.scopedRetarget(handler, List.of(one), List.of(SERVER), "test", new InjectionRepair.Counts()));
        assertEquals(List.of("lc$signBook(Lnet/minecraft/server/network/FilteredText;Ljava/util/List;I)V"), value(one, "method"));
    }

    @Test
    void anInjectorAtTheOnGroundWriteOfMoveFollowsItIntoTheSetterCall() {
        String entity = "net/minecraft/world/entity/Entity";
        String desc = "(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V";
        AnnotationNode a = inject("move", "Lnet/minecraft/world/entity/Entity;onGround:Z");
        AnnotationNode at = (AnnotationNode) value(a, "at");
        at.values.set(1, "FIELD");
        at.values.addAll(List.of("opcode", 181, "ordinal", 0));
        assertTrue(InjectionRepair.scopedInject(a, List.of(entity), desc, "test", new InjectionRepair.Counts()));
        assertEquals("INVOKE", value(at, "value"));
        assertEquals("Lnet/minecraft/world/entity/Entity;setOnGroundWithMovement(ZLnet/minecraft/world/phys/Vec3;)V", value(at, "target"));
        assertEquals(List.of("move"), value(a, "method"));
    }

    private static AnnotationNode inject(String method, String target) {
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", target));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(method)), "at", at, "cancellable", true));
        return a;
    }

    @Test
    void aNameOnlyInjectorAtForgesUnownedPacketCallMovesIntoTheLayersMethod() {
        // Steam 'n' Rails' shape: method = "handleCustomPayload" (refmap gives the descriptor), at = NetworkHooks.onCustomPayload
        AnnotationNode a = inject("handleCustomPayload", HOOK);
        assertTrue(InjectionRepair.scopedInject(a, List.of(SERVER), PACKET, "test", new InjectionRepair.Counts()));
        assertEquals(List.of("lc$unownedPayload" + PACKET), value(a, "method"));
        assertEquals(HOOK, value((AnnotationNode) value(a, "at"), "target"));
        // an injector at the method's head (no call target) stays on handleCustomPayload
        AnnotationNode head = inject("handleCustomPayload", "Lnet/minecraft/network/protocol/common/ServerboundCustomPayloadPacket;payload()");
        assertFalse(InjectionRepair.scopedInject(head, List.of(SERVER), PACKET, "test", new InjectionRepair.Counts()));
        assertEquals(List.of("handleCustomPayload"), value(head, "method"));
    }

    @Test
    void anInjectorAtTheRepairPairCheckMovesIntoTheLayersMethod() {
        // 1.20.1 RepairItemRecipe.matches compared the two stacks (locals) with itemstack.is(itemstack1.getItem()); 1.21.1 does it in the static
        // canCombine. The layer's lc$legacyMatches has the old locals at that call
        String recipe = "net/minecraft/world/item/crafting/RepairItemRecipe";
        String desc = "(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/level/Level;)Z";
        String getItem = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;";
        AnnotationNode a = inject("matches" + desc, getItem);
        ((AnnotationNode) value(a, "at")).values.addAll(List.of("ordinal", 0));
        assertTrue(InjectionRepair.scopedInject(a, List.of(recipe), null, "test", new InjectionRepair.Counts()));
        assertEquals(List.of("lc$legacyMatches" + desc), value(a, "method"));
        assertEquals(getItem, value((AnnotationNode) value(a, "at"), "target"));
        assertEquals(0, value((AnnotationNode) value(a, "at"), "ordinal"));
    }

    private static final String PLAYER = "net/minecraft/world/entity/player/Player";

    private static AnnotationNode afterPostHurtEffects() {
        AnnotationNode a = inject("attack(Lnet/minecraft/world/entity/Entity;)V", "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;"
                + "doPostHurtEffects(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;)V");
        ((AnnotationNode) value(a, "at")).values.addAll(List.of("shift", new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER"}));
        return a;
    }

    @Test
    void aHookAtTheHitEffectsOfAnAttackMovesIntoTheLayersMethodUnlessItReadsTheAttacksLocals() {
        String cb = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
        AnnotationNode a = afterPostHurtEffects();
        MethodNode plain = new MethodNode(1, "attack", "(Lnet/minecraft/world/entity/Entity;" + cb + ")V", null, null);
        assertTrue(InjectionRepair.scopedRetarget(plain, List.of(a), List.of(PLAYER), "test", new InjectionRepair.Counts()));
        assertEquals(List.of("lc$postHurtEffects(Lnet/minecraft/world/entity/Entity;)V"), value(a, "method"));
        AnnotationNode at = (AnnotationNode) value(a, "at");
        assertEquals("Lorg/kylebeep/legacyconnector/v1_20_1/migrate/ApiCompat;doPostHurtEffects(Lnet/minecraft/world/entity/LivingEntity;"
                + "Lnet/minecraft/world/entity/Entity;)V", value(at, "target"));
        assertArrayEquals(new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER"}, (String[]) value(at, "shift"));

        AnnotationNode captured = afterPostHurtEffects();
        captured.values.addAll(List.of("locals", new String[] {"Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILHARD"}));
        MethodNode withLocal = new MethodNode(1, "attack", "(Lnet/minecraft/world/entity/Entity;" + cb + "F)V", null, null);
        assertFalse(InjectionRepair.scopedRetarget(withLocal, List.of(captured), List.of(PLAYER), "test", new InjectionRepair.Counts()));

        AnnotationNode sugared = afterPostHurtEffects();
        MethodNode sugar = new MethodNode(1, "attack", "(Lnet/minecraft/world/entity/Entity;" + cb + "F)V", null, null);
        sugar.visitParameterAnnotation(2, "Lcom/llamalad7/mixinextras/sugar/Local;", false).visitEnd();
        assertFalse(InjectionRepair.scopedRetarget(sugar, List.of(sugared), List.of(PLAYER), "test", new InjectionRepair.Counts()));
    }

    @Test
    void theSpawnSearchOfANewPlayerIsWrappedInTheLayersMethod() {
        // Moonlight's shape: @WrapWithCondition of fudgeSpawnLocation in <init> (the refmap gives the 1.20.1 descriptor)
        String owner = "net/minecraft/server/level/ServerPlayer", call = "L" + owner + ";fudgeSpawnLocation(Lnet/minecraft/server/level/ServerLevel;)V";
        AnnotationNode a = inject("<init>", call);
        a.desc = CallShape1201.WRAP_WITH_CONDITION.iterator().next();
        String old = "(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/server/level/ServerLevel;Lcom/mojang/authlib/GameProfile;)V";
        assertTrue(InjectionRepair.scopedCall(a, List.of(owner), old, "test", new InjectionRepair.Counts()));
        assertEquals(List.of("lc$constructSpawn(Lnet/minecraft/server/level/ServerLevel;)V"), value(a, "method"));
        assertEquals(call, value((AnnotationNode) value(a, "at"), "target"));
    }

    @Test
    void markersAroundTheAttributeBlockGoBeforeAndAfterTheOneCallThatWritesIt() {
        // a tooltip mod marks where the attribute lines begin (the shouldShowInTooltip call for MODIFIERS: the 4th up to 1.19.2, the 5th in 1.20.1) and
        // end (the 2nd hasTag call); 1.21.1 writes them in AttributeUtil.addAttributeTooltips
        String attrs = "Lnet/neoforged/neoforge/common/util/AttributeUtil;addAttributeTooltips(Lnet/minecraft/world/item/ItemStack;Ljava/util/function/Consumer;"
                + "Lnet/neoforged/neoforge/common/util/AttributeTooltipContext;)V";
        AnnotationNode before = inject(TOOLTIP, STACK + ".shouldShowInTooltip(ILnet/minecraft/world/item/ItemStack$TooltipPart;)Z");
        ((AnnotationNode) value(before, "at")).values.addAll(List.of("ordinal", 4));
        InjectionRepair.Counts older = new InjectionRepair.Counts();
        older.source = "1.19.2";
        // 1.19.2's 5th call asks for UNBREAKABLE, after the attributes; 1.20.1's 4th for DYE, before them
        assertFalse(InjectionRepair.scopedInject(before, List.of(STACK), null, "test", older));
        // a Fabric jar of 1.20.1 counts as 1.20.1
        InjectionRepair.Counts fabric = new InjectionRepair.Counts();
        fabric.source = "fabric-1.20.1";
        AnnotationNode dye = inject(TOOLTIP, STACK + ".shouldShowInTooltip(ILnet/minecraft/world/item/ItemStack$TooltipPart;)Z");
        ((AnnotationNode) value(dye, "at")).values.addAll(List.of("ordinal", 3));
        assertFalse(InjectionRepair.scopedInject(dye, List.of(STACK), null, "test", fabric));
        AnnotationNode modifiers = inject(TOOLTIP, STACK + ".shouldShowInTooltip(ILnet/minecraft/world/item/ItemStack$TooltipPart;)Z");
        ((AnnotationNode) value(modifiers, "at")).values.addAll(List.of("ordinal", 4));
        assertTrue(InjectionRepair.scopedInject(modifiers, List.of(STACK), null, "test", fabric));
        AnnotationNode fourth = inject(TOOLTIP, STACK + ".shouldShowInTooltip(ILnet/minecraft/world/item/ItemStack$TooltipPart;)Z");
        ((AnnotationNode) value(fourth, "at")).values.addAll(List.of("ordinal", 3));
        assertFalse(InjectionRepair.scopedInject(fourth, List.of(STACK), null, "test", new InjectionRepair.Counts()));
        assertTrue(InjectionRepair.scopedInject(fourth, List.of(STACK), null, "test", older));
        assertEquals(attrs, value((AnnotationNode) value(fourth, "at"), "target"));
        assertTrue(InjectionRepair.scopedInject(before, List.of(STACK), null, "test", new InjectionRepair.Counts()));
        AnnotationNode at = (AnnotationNode) value(before, "at");
        assertEquals(attrs, value(at, "target"));
        assertEquals(null, value(at, "ordinal"));
        assertEquals(null, value(at, "shift"));

        AnnotationNode after = inject(TOOLTIP, "L" + STACK + ";hasTag()Z");
        ((AnnotationNode) value(after, "at")).values.addAll(List.of("ordinal", 1));
        assertTrue(InjectionRepair.scopedInject(after, List.of(STACK), null, "test", new InjectionRepair.Counts()));
        at = (AnnotationNode) value(after, "at");
        assertEquals(attrs, value(at, "target"));
        assertArrayEquals(new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER"}, (String[]) value(at, "shift"));

        // another call of the same method is not that point
        AnnotationNode other = inject(TOOLTIP, "L" + STACK + ";hasTag()Z");
        assertFalse(InjectionRepair.scopedInject(other, List.of(STACK), null, "test", new InjectionRepair.Counts()));
    }

    @Test
    void anInjectorAfterTheArrowWasBuiltMovesToTheHeadAndGetsItsLocalsFromTheParameters_crossbowShootProjectile() {
        // up to 1.18.2 a mod marked the arrow right after getArrow built it in the static shootProjectile (locals: firework flag, projectile);
        // 1.21.1's instance shootProjectile(shooter, projectile, index, velocity, inaccuracy, angle, target) is handed the built projectile
        String crossbow = "net/minecraft/world/item/CrossbowItem";
        String old = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/InteractionHand;"
                + "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;FZFFF)V";
        AnnotationNode a = inject("shootProjectile", "L" + crossbow + ";getArrow(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;"
                + "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/projectile/AbstractArrow;");
        AnnotationNode at = (AnnotationNode) value(a, "at");
        at.values.set(1, "INVOKE_ASSIGN");
        a.values.addAll(List.of("locals", new String[] {"Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILSOFT"}));
        assertTrue(InjectionRepair.scopedInject(a, List.of(crossbow), old, "test", new InjectionRepair.Counts()));
        assertEquals("HEAD", value(at, "value"));
        assertEquals(null, value(at, "target"));
        assertEquals(null, value(a, "locals"));

        String callback = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        node.name = "test/CrossbowMixin";
        node.access = org.objectweb.asm.Opcodes.ACC_PUBLIC;
        MethodNode handler = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC, "markArrows",
                old.substring(0, old.length() - 2) + callback + "ZLnet/minecraft/world/entity/projectile/Projectile;)V", null, null);
        handler.visibleAnnotations = new ArrayList<>(List.of(a));
        node.methods.add(handler);
        TargetRemap.Entry e = TargetRemap.method(crossbow, "shootProjectile", old, List.of());
        assertTrue(TargetRemap.wrap(node, handler, a, e));
        MethodNode w = node.methods.get(1);
        assertEquals("(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/projectile/Projectile;IFFFLnet/minecraft/world/entity/LivingEntity;"
                + callback + ")V", w.desc);
        List<String> calls = new ArrayList<>();
        for (var insn : w.instructions) if (insn instanceof org.objectweb.asm.tree.MethodInsnNode m) calls.add(m.name + m.desc);
        // the arrow test first (a firework rocket took the other branch), then the old arguments, the flag, and the handler with the projectile
        assertEquals("arrow(Lnet/minecraft/world/entity/projectile/Projectile;)Z", calls.get(0));
        assertTrue(calls.contains("firework(Lnet/minecraft/world/entity/projectile/Projectile;)Z"), calls.toString());
        assertTrue(calls.contains("markArrows" + handler.desc), calls.toString());
    }

    @Test
    void anInjectorBeforeTheProjectileEntersTheWorldRunsBeforeTheSoundWithItsLocals_crossbowShootProjectile() {
        // 1.20.1's shootProjectile added the aimed projectile to the level and played the sound; 1.21.1's caller adds it afterwards
        String crossbow = "net/minecraft/world/item/CrossbowItem";
        String old = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/InteractionHand;"
                + "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;FZFFF)V";
        String callback = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
        for (String locals : new String[] {"ZLnet/minecraft/world/entity/projectile/Projectile;", "Z", ""}) {
            AnnotationNode a = inject("shootProjectile", "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z");
            AnnotationNode at = (AnnotationNode) value(a, "at");
            if (!locals.isEmpty()) a.values.addAll(List.of("locals", new String[] {"Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILSOFT"}));
            assertTrue(InjectionRepair.scopedInject(a, List.of(crossbow), old, "test", new InjectionRepair.Counts()));
            assertTrue(String.valueOf(value(at, "target")).startsWith("Lnet/minecraft/world/level/Level;playSound("), () -> "" + at.values);
            assertEquals(null, value(a, "locals"));
            org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
            node.name = "test/CrossbowMixin";
            node.access = org.objectweb.asm.Opcodes.ACC_PUBLIC;
            MethodNode handler = new MethodNode(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC, "markShot",
                    old.substring(0, old.length() - 2) + callback + locals + ")V", null, null);
            handler.visibleAnnotations = new ArrayList<>(List.of(a));
            node.methods.add(handler);
            assertTrue(TargetRemap.wrap(node, handler, a, TargetRemap.method(crossbow, "shootProjectile", old, List.of())), locals);
            MethodNode w = node.methods.get(1);
            assertEquals("(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/projectile/Projectile;IFFFLnet/minecraft/world/entity/LivingEntity;"
                    + callback + ")V", w.desc);
            List<String> calls = new ArrayList<>();
            for (var insn : w.instructions) if (insn instanceof org.objectweb.asm.tree.MethodInsnNode m) calls.add(m.name + m.desc);
            assertTrue(calls.contains("markShot" + handler.desc), calls.toString());
            assertFalse(calls.stream().anyMatch(c -> c.startsWith("arrow(")), "rockets too: " + calls);
        }
    }

    @Test
    void anInjectorAfterTheUnbreakableTagReadMovesToTheComponentCheck_itemStackIsDamageableItem() {
        // a modifier that makes a damageable stack unbreakable: INVOKE_ASSIGN getTag() in isDamageableItem (name-only, refmap gives ()Z);
        // 1.21.1 asks has(UNBREAKABLE), ordinal 1, at that place
        String stack = "net/minecraft/world/item/ItemStack";
        AnnotationNode a = inject("isDamageableItem", "L" + stack + ";getTag()Lnet/minecraft/nbt/CompoundTag;");
        AnnotationNode at = (AnnotationNode) value(a, "at");
        at.values.set(1, "INVOKE_ASSIGN");
        assertTrue(InjectionRepair.scopedInject(a, List.of(stack), "()Z", "test", new InjectionRepair.Counts()));
        assertEquals(List.of("isDamageableItem"), value(a, "method"));
        assertEquals("L" + stack + ";has(Lnet/minecraft/core/component/DataComponentType;)Z", value(at, "target"));
        assertEquals("INVOKE_ASSIGN", value(at, "value"));
        assertEquals(1, value(at, "ordinal"));
    }

    @Test
    void aNameOnlySelectorIsNotRenamedToAMethodTheLayerDoesNotAdd() {
        // drawInBatch is a 1.21.1 method, not an E row: a name-only selector keeps its name (the refmap still maps it)
        AnnotationNode a = inject("drawInternal", OLD_AT);
        assertFalse(InjectionRepair.scopedInject(a, List.of(FONT), OLD.substring(OLD.indexOf('(')), "test", new InjectionRepair.Counts()));
        assertEquals(List.of("drawInternal"), value(a, "method"));
    }

    @Test
    void aRedirectOfThePlayersSectionInGetPlayersMovesIntoTheLayersMethod() {
        // a camera mod's shape: @Redirect(method = "getPlayers", at = ServerPlayer.getLastSectionPos), name-only (the refmap gives the descriptor)
        String map = "net/minecraft/server/level/ChunkMap";
        String call = "Lnet/minecraft/server/level/ServerPlayer;getLastSectionPos()Lnet/minecraft/core/SectionPos;";
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", call));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Redirect;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("getPlayers")), "at", at));
        assertTrue(InjectionRepair.scopedCall(a, List.of(map), "(Lnet/minecraft/world/level/ChunkPos;Z)Ljava/util/List;", "test",
                new InjectionRepair.Counts()));
        assertEquals(List.of("lc$playerSection(Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/core/SectionPos;"), value(a, "method"));
        assertEquals(call, value(at, "target"));
        // another call in getPlayers stays
        AnnotationNode other = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        other.values = new ArrayList<>(List.of("value", "INVOKE", "target", "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z"));
        AnnotationNode b = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Redirect;");
        b.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("getPlayers")), "at", other));
        assertFalse(InjectionRepair.scopedCall(b, List.of(map), "(Lnet/minecraft/world/level/ChunkPos;Z)Ljava/util/List;", "test",
                new InjectionRepair.Counts()));
        assertEquals(List.of("getPlayers"), value(b, "method"));
    }

    @Test
    void aRedirectNamingGetPlayersAmongOtherMethodsMovesThatEntryOnly() {
        // a selector list (the method, a lambda of another method, another mapping's name), name-only: the getPlayers entry moves, the rest stay
        String map = "net/minecraft/server/level/ChunkMap";
        String call = "Lnet/minecraft/server/level/ServerPlayer;getLastSectionPos()Lnet/minecraft/core/SectionPos;";
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", call));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Redirect;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of("getPlayers", "lambda$setViewDistance$0", "m_ntjylyau")), "at", at));
        assertTrue(InjectionRepair.scopedCall(a, List.of(map), null, "test", new InjectionRepair.Counts()));
        assertEquals(List.of("lc$playerSection(Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/core/SectionPos;", "lambda$setViewDistance$0",
                "m_ntjylyau"), value(a, "method"));
    }

    @Test
    void anInjectAtThePlayersSectionInGetPlayersMovesToBothTrackingChecks() {
        // a camera mod adding the players who view the chunk elsewhere: @Inject(method = "getPlayers", at = getLastSectionPos, locals captured)
        String map = "net/minecraft/server/level/ChunkMap";
        AnnotationNode a = inject("getPlayers", "Lnet/minecraft/server/level/ServerPlayer;getLastSectionPos()Lnet/minecraft/core/SectionPos;");
        assertTrue(InjectionRepair.scopedInject(a, List.of(map), "(Lnet/minecraft/world/level/ChunkPos;Z)Ljava/util/List;", "test", new InjectionRepair.Counts()));
        assertEquals(List.of("getPlayers"), value(a, "method"));
        List<?> points = (List<?>) value(a, "at");
        assertEquals(2, points.size());
        assertEquals("Lnet/minecraft/server/level/ChunkMap;isChunkOnTrackedBorder(Lnet/minecraft/server/level/ServerPlayer;II)Z",
                value((AnnotationNode) points.get(0), "target"));
        assertEquals("Lnet/minecraft/server/level/ChunkMap;isChunkTracked(Lnet/minecraft/server/level/ServerPlayer;II)Z", value((AnnotationNode) points.get(1), "target"));
    }

    @Test
    void aHandlerOfItsCallbackAloneFollowsOnlyARowThatSaysSo() {
        String ci = "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
        MethodNode handler = new MethodNode(2, "hook", ci, null, null);
        org.objectweb.asm.tree.ClassNode mixin = new org.objectweb.asm.tree.ClassNode();
        mixin.name = "example/LeashMixin";
        AnnotationNode leash = inject("tickLeash()V",
                "Lnet/minecraft/world/entity/ai/goal/GoalSelector;enableControlFlag(Lnet/minecraft/world/entity/ai/goal/Goal$Flag;)V");
        assertTrue(InjectionRepair.scopedInject(leash, mixin, handler, List.of("net/minecraft/world/entity/PathfinderMob"), null, "test", new InjectionRepair.Counts(), false));
        assertEquals(List.of("closeRangeLeashBehaviour(Lnet/minecraft/world/entity/Entity;)V"), value(leash, "method"));
        // the loom's row is for the value read there: containerChanged runs once per change, renderBg every frame
        AnnotationNode loom = inject("containerChanged()V", "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;");
        assertFalse(InjectionRepair.scopedInject(loom, mixin, handler, List.of("net/minecraft/client/gui/screens/inventory/LoomScreen"), null, "test",
                new InjectionRepair.Counts(), false));
        assertEquals(List.of("containerChanged()V"), value(loom, "method"));
    }

    /** 1.21.1 looks for the block under the crosshair in pick(entity, blockRange, entityRange, partialTick); mods wrap the look and the distances in pick(partialTick). */
    @Test
    void theLookForTheCrosshairsBlockMovesWithItsCalls() {
        String renderer = "net/minecraft/client/renderer/GameRenderer", moved = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;";
        String operation = "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;", vec = "Lnet/minecraft/world/phys/Vec3;", hit = "Lnet/minecraft/world/phys/HitResult;";
        for (String[] c : new String[][] {{"Lnet/minecraft/world/entity/Entity;pick(DFZ)" + hit, "(Lnet/minecraft/world/entity/Entity;DFZ" + operation + ")" + hit},
                {vec + "distanceToSqr(" + vec + ")D", "(" + vec + vec + operation + ")D"}}) {
            for (String selector : List.of("pick", "pick(F)V")) {
                AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
                at.values = new ArrayList<>(List.of("value", "INVOKE", "target", c[0]));
                AnnotationNode a = new AnnotationNode("Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");
                a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(selector)), "at", at));
                assertTrue(InjectionRepair.scopedRetarget(new MethodNode(1, "wrap", c[1], null, null), List.of(a), List.of(renderer), "test", new InjectionRepair.Counts()), selector);
                assertEquals(List.of(moved), value(a, "method"));
                assertEquals(c[0], value(at, "target"));
            }
        }
    }

    private static final String LEVEL = "net/minecraft/client/renderer/LevelRenderer", MODEL_VIEW = "Lcom/mojang/blaze3d/systems/RenderSystem;applyModelViewMatrix()V";
    private static final String RENDER_LEVEL = "renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;"
            + "Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;)V";

    private static AnnotationNode atModelView(int ordinal, String source) {
        AnnotationNode at = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
        at.values = new ArrayList<>(List.of("value", "INVOKE", "target", MODEL_VIEW, "ordinal", ordinal, "shift",
                new String[] {"Lorg/spongepowered/asm/mixin/injection/At$Shift;", "AFTER"}));
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(RENDER_LEVEL)), "at", at));
        InjectionRepair.Counts counts = new InjectionRepair.Counts();
        counts.source = source;
        InjectionRepair.scopedInject(a, List.of(LEVEL), null, "test", counts);
        assertEquals(List.of(RENDER_LEVEL), value(a, "method"));
        return at;
    }

    /** 1.20.1's second model-view matrix of the level pass holds the camera's rotation, 1.21.1's second one no longer does. */
    @Test
    void aHookAtTheViewMatrixOfTheLevelPassFindsTheViewMatrix() {
        AnnotationNode clouds = atModelView(1, "1.20.1");
        assertEquals("Lnet/minecraft/client/Options;getCloudsType()Lnet/minecraft/client/CloudStatus;", value(clouds, "target"));
        assertEquals(0, value(clouds, "ordinal"));
        assertEquals(null, value(clouds, "shift"));   // before the call: the matrix was applied just before it
        AnnotationNode popped = atModelView(2, "1.20.1");
        assertEquals(MODEL_VIEW, value(popped, "target"));
        assertEquals(1, value(popped, "ordinal"));
        assertEquals("AFTER", ((String[]) value(popped, "shift"))[1]);
        AnnotationNode batches = atModelView(0, "1.20.1");
        assertEquals("Lnet/minecraft/client/renderer/Sheets;translucentCullBlockSheet()Lnet/minecraft/client/renderer/RenderType;", value(batches, "target"));
        assertEquals(null, value(batches, "shift"));
        // the ordinals of other versions are not these
        assertEquals(1, value(atModelView(1, "1.19.2"), "ordinal"));
    }
}
