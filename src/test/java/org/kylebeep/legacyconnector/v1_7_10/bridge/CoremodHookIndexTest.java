package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Places keep the hooks they were written for when the loader moves an insertion to its real anchor: a hook comes with the key the instruction
 * diff gave before (seventh column), a place asking for that key still gets it, unless a place asks for its real key, where it then runs alone.
 */
class CoremodHookIndexTest {
    private static final String SPRITE = "net/minecraft/client/renderer/texture/TextureMap.func_174942_a(Lnet/minecraft/util/ResourceLocation;)"
            + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;";
    private static final String RENDER = "net/minecraft/client/model/ModelBiped.func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V";
    private static final String POSE = "invokevirtual net/minecraft/client/model/ModelBiped.func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V";

    /** A hook list line: key, owner, name, descriptor, combine op, stored field, earlier key. */
    private static String line(String key, String owner, String name, String desc, String earlier) {
        return key + "\t" + owner + "\t" + name + "\t" + desc + (earlier.isEmpty() ? "\t" : "\t\t\t" + earlier);
    }

    /** What a place with these keys calls: the hook names its {@code Site} keeps after resolving. */
    private static final class Place {
        final Set<CoremodSites.Listed> viaEarlier = Collections.newSetFromMap(new IdentityHashMap<>());
        final List<CoremodSites.Listed> listed;
        final CoremodHookIndex index;

        Place(CoremodHookIndex index, String... keys) {
            this.index = index;
            this.listed = index.take(keys, viaEarlier);
        }

        List<String> calls() {
            return listed.stream().filter(l -> index.usable(l, viaEarlier)).map(CoremodSites.Listed::name).toList();
        }
    }

    /** The handler of a mixin its coremod lists in code: a hook only while the coremod's answer names the mixin. */
    @Test
    void aMixinOfACoremodsOwnListAppliesWhenTheListNamesIt() {
        CoremodHookIndex index = new CoremodHookIndex();
        index.add(RENDER + "#tail\tmod/Hooks\tat$draw\t()V\t\t\t\tmixins.some.early.json models.MixinModel");
        index.add(line(RENDER + "#tail", "mod/Hooks", "always", "()V", ""));
        List<CoremodSites.Listed> hooks = index.listed.get(RENDER + "#tail");
        assertEquals(List.of("at$draw", "always"), hooks.stream().filter(l -> index.applies(l, Set.of("mixins.some.early.json models.MixinModel")::contains)).map(CoremodSites.Listed::name).toList());
        assertEquals(List.of("always"), hooks.stream().filter(l -> index.applies(l, Set.of("mixins.some.early.json MixinModel")::contains)).map(CoremodSites.Listed::name).toList());
    }

    @Test
    void aPlaceWrittenForTheEarlierKeyKeepsItsHookWhenNoPlaceAsksForTheRealOne() {
        CoremodHookIndex index = new CoremodHookIndex();
        index.add(line(SPRITE + "#after:astore 2", "team/chisel/ctm/client/asm/CTMCoreMethods", "onSpriteRegister",
                "(Lnet/minecraft/client/renderer/texture/TextureMap;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V", SPRITE + "#after:aload 0"));
        Place registered = new Place(index, SPRITE + "#after:aload 0");
        assertEquals(List.of("onSpriteRegister"), registered.calls());
    }

    @Test
    void aHookMovedToAPlaceThatAsksForItRunsThereOnlyAndAHeadHookStaysAtTheHead() {
        for (boolean posedFirst : new boolean[] {false, true}) {
            CoremodHookIndex index = new CoremodHookIndex();
            // a body hook right after the pose call, which the diff keyed after the method's first aload 0
            index.add(line(RENDER + "#after:" + POSE, "mod/sabers/ModelHelper", "renderBipedPre",
                    "(Lnet/minecraft/client/model/ModelBiped;Lnet/minecraft/entity/Entity;FFFFFF)V", RENDER + "#after:aload 0"));
            // another mod's hook at the head, keyed after the first aload 0 by both
            index.add(line(RENDER + "#after:aload 0", "mod/other/Hooks", "renderStart", "(Lnet/minecraft/client/model/ModelBiped;)V", ""));
            Place pre;
            Place posed;
            if (posedFirst) {
                posed = new Place(index, RENDER + "#after:" + POSE);
                pre = new Place(index, RENDER + "#after:aload 0", RENDER + "#head");
            } else {
                pre = new Place(index, RENDER + "#after:aload 0", RENDER + "#head");
                posed = new Place(index, RENDER + "#after:" + POSE);
            }
            assertEquals(List.of("renderStart"), pre.calls(), "posed first: " + posedFirst);
            assertEquals(List.of("renderBipedPre"), posed.calls(), "posed first: " + posedFirst);
        }
    }

    @Test
    void anExactPlaceKeyFindsTheEarlierKeyWithItsRepeatNumber() {
        CoremodHookIndex index = new CoremodHookIndex();
        index.add(line("a/B.m()V#after:invokestatic a/C.x()V", "mod/Hooks", "second", "()V", "a/B.m()V#after:aload 0@2"));
        assertEquals(List.of("second"), new Place(index, "=a/B.m()V#after:aload 0@2").calls());
        assertEquals(List.of(), new Place(index, "=a/B.m()V#after:aload 0").calls());
    }

    @Test
    void theMovementInputPlaceTakesHooksByTheRealAnchorAndByTheEarlierKey() {
        String tick = "net/minecraft/client/entity/EntityPlayerSP.func_70636_d()V";
        String real = tick + "#after:invokevirtual net/minecraft/util/MovementInput.func_78898_a()V";
        List<String> lines = List.of(
                // two mods' lists carry the earlier key, a third (a no-argument hook) only the real anchor
                line(real, "mod/a/Hooks", "updateInput", "(Lnet/minecraft/client/entity/EntityPlayerSP;)V", tick + "#after:aload 0"),
                line(real, "mod/b/Movement", "updateState", "(Lnet/minecraft/client/entity/EntityPlayerSP;Lnet/minecraft/util/MovementInput;)V",
                        tick + "#after:aload 0"),
                line(real, "mod/c/Gui", "overrideKeyboard", "()V", ""));
        CoremodHookIndex index = new CoremodHookIndex();
        lines.forEach(index::add);
        // the place's key (CoremodSites.Client.MOVEMENT_INPUT): every hook once
        assertEquals(List.of("updateInput", "updateState", "overrideKeyboard"), new Place(index, real).calls());
        // the head of the method is another place (CoremodSitesEdits.Client.PLAYER_STEP): it takes what is really there, not these by their earlier key
        index.add(line(tick + "#after:aload 0", "mod/d/Hooks", "step", "(Lnet/minecraft/client/entity/EntityPlayerSP;)V", ""));
        assertEquals(List.of("step"), new Place(index, CoremodHookIndex.heads(tick, "aload 0")).calls());
        // also when no other place takes them
        CoremodHookIndex alone = new CoremodHookIndex();
        lines.forEach(alone::add);
        assertEquals(List.of(), new Place(alone, CoremodHookIndex.heads(tick, "aload 0")).calls());
        // by the earlier key alone the third hook had no place
        CoremodHookIndex before = new CoremodHookIndex();
        lines.forEach(before::add);
        assertEquals(List.of("updateInput", "updateState"), new Place(before, tick + "#after:aload 0").calls());
    }

    /** A key with a number names one occurrence, written with or without the {@code =}: the hooks are listed by the key without it. */
    @Test
    void aNumberedKeyAsksForItsOccurrenceOnly() {
        CoremodHookIndex index = new CoremodHookIndex();
        index.add(line("a/B.m()V#replace:x()V", "mod/Hooks", "first", "()V", ""));
        index.add(line("a/B.m()V#replace:x()V@2", "mod/Hooks", "second", "()V", ""));
        index.add(line("a/B.m()V#tail", "mod/Hooks", "moved", "()V", "a/B.m()V#after:aload 0@3"));
        assertEquals(List.of("second"), new Place(index, "a/B.m()V#replace:x()V@2").calls());
        assertEquals(List.of(), new Place(index, "a/B.m()V#replace:x()V@3").calls());
        assertEquals(List.of("moved"), new Place(index, "a/B.m()V#after:aload 0@3").calls());
        assertEquals(List.of("first", "second"), new Place(index, "a/B.m()V#replace:x()V").calls());
    }

    /** Places made one per occurrence of a call: a hook of the second call must not run at the first as well. */
    @Test
    void thePlacesOfRepeatedCallsAskForTheirOwnCallOnly() throws ReflectiveOperationException {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var keys = CoremodSites.Site.class.getDeclaredField("keys");
        keys.setAccessible(true);
        for (CoremodSites.Site[] places : List.of(CoremodSites.Client.PASS_MODEL_RENDER, CoremodSites.Client.LIVING_COLOR, CoremodSites.Client.ARMOR_COLOR)) {
            CoremodHookIndex index = new CoremodHookIndex();
            for (int i = 0; i < places.length; i++) index.add(line(((String[]) keys.get(places[i]))[0].replaceFirst("^=", ""), "mod/Hooks", "call" + i, "()V", ""));
            for (int i = 0; i < places.length; i++) assertEquals(List.of("call" + i), new Place(index, (String[]) keys.get(places[i])).calls());
        }
    }
}
