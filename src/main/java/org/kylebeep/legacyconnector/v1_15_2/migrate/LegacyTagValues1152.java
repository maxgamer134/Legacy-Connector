package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.gson.JsonArray;
import java.util.Collection;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

/** 1.14 and 1.15's {@code Tag.ValuesEntry}: an entry of given blocks, items ... (1.16 names each by its id, {@code Tag.ElementEntry}). */
@SuppressWarnings({"rawtypes", "unchecked"})
public class LegacyTagValues1152 extends LegacyTagEntry1152 {
    private final Collection values;

    public LegacyTagValues1152(Collection values) {
        this.values = values;
    }

    @Override
    public void build(Collection out) {
        out.addAll(values);
    }

    @Override
    public void serializeTo(JsonArray array, Function idOf) {
        for (Object value : values) {
            Identifier id = (Identifier) idOf.apply(value);
            if (id == null) throw new IllegalStateException("Unable to serialize an anonymous value to json!");
            array.add(id.toString());
        }
    }

    public Collection getValues() {
        return values;
    }

    // 1.15 kept a builder's entries in a set, where two entries of the same values were still two: identity, as Object has it
}
