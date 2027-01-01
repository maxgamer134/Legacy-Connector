package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;

class TranslationDepsTest {
    @TempDir Path dir;

    private static Map<String, ClassInfo> peers(String... names) {
        Map<String, ClassInfo> m = new HashMap<>();
        for (String n : names) m.put(n, new ClassInfo(n, "java/lang/Object", java.util.List.of(), 1));
        return m;
    }

    /** The peer index of a launch: which jar stamp defines each class name. */
    private static TranslationDeps.Answers answers(Map<String, String> peerStamps, Map<String, String> other) {
        return (kind, q) -> switch (kind) {
            case "peer" -> peerStamps.getOrDefault(q, "-");
            case "native-presence" -> other.getOrDefault(q, "null");
            default -> null;
        };
    }

    @Test void lookupsAreRecordedAndHoldWhileTheirAnswersStayTheSame() throws Exception {
        Map<String, String> stamps = Map.of("lib/Base", "aaa");
        TranslationDeps deps = new TranslationDeps(answers(stamps, Map.of()));
        Map<String, ClassInfo> seen = deps.peers(peers("lib/Base", "other/Unused"));
        deps.during(() -> {
            assertNotNull(seen.get("lib/Base"));
            assertFalse(seen.containsKey("absent/Thing"));
            assertTrue(seen.keySet().contains("lib/Base"));
            TranslationDeps.record("native-presence", "nat/Lib", () -> "true");
            return null;
        });
        assertFalse(deps.whole());
        Path file = dir.resolve("a.jar.deps.txt");
        deps.write(file, new byte[] {1});
        String text = Files.readString(file);
        assertTrue(text.contains("peer\tlib/Base\taaa"), text);
        assertTrue(text.contains("peer\tabsent/Thing\t-"), text);
        assertFalse(text.contains("other/Unused"), text);

        // an unrelated mod added or removed: still holds
        assertNull(TranslationDeps.mismatch(file, answers(Map.of("lib/Base", "aaa", "new/Mod", "ccc"), Map.of("nat/Lib", "true")), new byte[] {2}));
        // the jar defining a used class changed: no longer holds
        assertEquals("peer lib/Base", TranslationDeps.mismatch(file, answers(Map.of("lib/Base", "bbb"), Map.of("nat/Lib", "true")), new byte[] {1}));
        // a class the translation found absent is now there
        assertEquals("peer absent/Thing", TranslationDeps.mismatch(file,
                answers(Map.of("lib/Base", "aaa", "absent/Thing", "ddd"), Map.of("nat/Lib", "true")), new byte[] {1}));
        // a native answer changed
        assertEquals("native-presence nat/Lib", TranslationDeps.mismatch(file, answers(stamps, Map.of("nat/Lib", "false")), new byte[] {1}));
    }

    @Test void iteratingThePeersReadsTheWholeSet() throws Exception {
        TranslationDeps deps = new TranslationDeps(answers(Map.of(), Map.of()));
        Map<String, ClassInfo> seen = deps.peers(peers("a/A", "b/B"));
        deps.during(() -> {
            for (String n : seen.keySet()) assertNotNull(n);
            return null;
        });
        assertTrue(deps.whole());
        Path file = dir.resolve("w.jar.deps.txt");
        deps.write(file, new byte[] {7});
        assertNull(TranslationDeps.mismatch(file, answers(Map.of(), Map.of()), new byte[] {7}));
        assertNotNull(TranslationDeps.mismatch(file, answers(Map.of(), Map.of()), new byte[] {8}));
    }

    @Test void noFileOrAnUnknownKindNeverHolds() throws Exception {
        assertFalse(TranslationDeps.holds(dir.resolve("missing.deps.txt"), answers(Map.of(), Map.of()), null));
        Path file = dir.resolve("k.deps.txt");
        Files.writeString(file, TranslationDeps.HEADER + "\nfuture-kind\tx\ty\n");
        assertNotNull(TranslationDeps.mismatch(file, answers(Map.of(), Map.of()), null));
    }

    @Test void recordingOutsideATranslationDoesNothing() {
        assertFalse(TranslationDeps.active());
        TranslationDeps.record("peer", "x", () -> { throw new AssertionError("answer built without a recorder"); });
    }

    @Test void theRecorderIsBoundOnlyToTheTranslatingThread() throws Exception {
        TranslationDeps deps = new TranslationDeps(answers(Map.of(), Map.of()));
        deps.during(() -> {
            var other = new java.util.concurrent.atomic.AtomicBoolean(true);
            Thread t = new Thread(() -> other.set(TranslationDeps.active()));
            t.start();
            t.join();
            assertFalse(other.get());
            assertTrue(TranslationDeps.active());
            return null;
        });
        assertFalse(TranslationDeps.active());
    }

    private static ClassInfo mixin(String name, String target, String method) {
        ClassInfo c = new ClassInfo(name, "java/lang/Object", java.util.List.of(), 1);
        c.mixinTargets = java.util.List.of(target);
        c.mixinMethods = java.util.Set.of(method);
        return c;
    }

    @Test void whatOtherMixinsAddIsAskedPerMember() throws Exception {
        Map<String, ClassInfo> set = new HashMap<>(Map.of("m/A", mixin("m/A", "game/Level", "a()V"), "m/B", mixin("m/B", "game/Item", "b()V")));
        TranslationDeps deps = new TranslationDeps((kind, q) -> kind + "!");
        deps.during(() -> {
            assertEquals(java.util.Set.of("m/A"), PeerMixins.of(deps.peers(set)).adding("game/Level", "a()V"));
            assertEquals(java.util.Set.of(), PeerMixins.of(deps.peers(set)).adding("game/Level", "b()V"));
            assertEquals(java.util.Set.of(), PeerMixins.of(deps.peers(set)).adding("game/Other", null));
            return null;
        });
        assertFalse(deps.whole(), "asked by name, not read by walking the set");
        assertEquals(Map.of("mixin-adds\tgame/Level a()V", "mixin-adds!", "mixin-adds\tgame/Level b()V", "mixin-adds!", "mixin-adds\tgame/Other", "mixin-adds!"), deps.answers());
    }

    @Test void whatTheScanOfAPeerAskedBelongsToWhoeverLooksItUp() throws Exception {
        Map<String, ClassInfo> set = peers("lib/Base", "lib/Other");
        set.get("lib/Base").asked = TranslationDeps.asked(() -> TranslationDeps.record("native-presence", "nat/Lib", () -> "true"));
        TranslationDeps user = new TranslationDeps(answers(Map.of(), Map.of())), other = new TranslationDeps(answers(Map.of(), Map.of()));
        user.during(() -> user.peers(set).get("lib/Base"));
        other.during(() -> other.peers(set).get("lib/Other"));
        assertEquals("true", user.answers().get("native-presence\tnat/Lib"));
        assertNull(other.answers().get("native-presence\tnat/Lib"));
    }

    /** A kind nobody answers makes its jar translate again at every launch ({@code native-modid} did). */
    @Test void everyRecordedKindHasAnAnswer() throws Exception {
        java.util.Set<String> kinds = new java.util.TreeSet<>();
        var call = java.util.regex.Pattern.compile("TranslationDeps\\s*\\.record\\(\\s*\"([a-z0-9-]+)\"");
        Path src = Path.of("src/main/java");
        try (var files = Files.walk(src)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                var m = call.matcher(Files.readString(p));
                while (m.find()) kinds.add(m.group(1));
            }
        }
        assertTrue(kinds.contains("native-modid") && kinds.size() > 10, kinds.toString());
        for (String kind : kinds) {
            String question = switch (kind) {
                case "native-calls" -> "no/such/Name m()V Lx/Y;n()V";
                case "native-callers" -> "no/such/Name Lx/Y;n()V";
                default -> "no/such/Name";
            };
            assertDoesNotThrow(() -> org.kylebeep.legacyconnector.loader.SetAnswers1201.launch(kind, question), kind);
        }
        assertThrows(IllegalArgumentException.class, () -> org.kylebeep.legacyconnector.loader.SetAnswers1201.launch("future-kind", "x"));
    }

    /** The first question of a launch builds the index of the set, which asks questions itself: none is lost. */
    @Test void anAnswerMayAskQuestions() throws Exception {
        TranslationDeps deps = new TranslationDeps((kind, q) -> "a");
        deps.during(() -> {
            deps.peers(peers("lib/Base")).get("lib/Base");
            TranslationDeps.record("native-info", "x/X", () -> {
                for (int i = 0; i < 100; i++) TranslationDeps.record("native-presence", "m/M" + i, () -> "true");
                return "b";
            });
            return null;
        });
        assertEquals("a", deps.answers().get("peer\tlib/Base"));
        assertEquals("b", deps.answers().get("native-info\tx/X"));
        assertEquals(102, deps.answers().size());
    }

    @Test void theInterfacesOfTheLayerDoNotDependOnEarlierTranslations() {
        assertTrue(Mc1201Hierarchy.isLayerMarker("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyRaritySource"));
        assertFalse(Mc1201Hierarchy.isLayerMarker("mod/Own"));
    }
}
