package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagEntry;
import org.junit.jupiter.api.Test;

/** 1.16.5-1.18.2's {@code new TagAppender(builder, registry, source)}: what the appender adds is in the mod's own tag builder, in order and with its source. */
class TagAppender1165Test {
    @Test
    void theAppenderWritesIntoTheModsBuilder() {
        TagBuilder1182 builder = new TagBuilder1182();
        var appender = TagEntries1182.appender(builder, null, "m");
        appender.add(TagEntry.element(Identifier.parse("m:chair")));
        appender.addOptionalTag(Identifier.parse("m:tables"));
        assertEquals(List.of("m:chair", "#m:tables?"), builder.stream().map(e -> e.entry().toString()).toList());
        assertEquals(List.of("m", "m"), builder.stream().map(e -> e.source()).toList());
    }

    @Test
    void the1192AppenderWritesIntoTheGamesBuilder() {
        var builder = net.minecraft.tags.TagBuilder.create();
        TagEntries1182.appender(builder, null, "m").add(TagEntry.element(Identifier.parse("m:chair")));
        assertEquals(List.of("m:chair"), builder.build().stream().map(TagEntry::toString).toList());
    }
}
