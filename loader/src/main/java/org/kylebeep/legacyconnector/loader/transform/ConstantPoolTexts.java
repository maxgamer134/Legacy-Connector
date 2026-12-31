package org.kylebeep.legacyconnector.loader.transform;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The texts in a class file's constant pool: every class it names is in one, as a name, inside a descriptor or in a string constant. */
final class ConstantPoolTexts {
    private ConstantPoolTexts() {}

    /** Empty for what is not a class file. */
    static List<String> of(byte[] bytes) {
        List<String> out = new ArrayList<>();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != 0xCAFEBABE) return out;
            in.readInt(); // version
            int count = in.readUnsignedShort();
            for (int i = 1; i < count; i++) {
                int tag = in.readUnsignedByte();
                switch (tag) {
                    case 1 -> out.add(in.readUTF());
                    case 3, 4, 9, 10, 11, 12, 17, 18 -> in.readInt();
                    case 5, 6 -> {
                        in.readLong();
                        i++;
                    }
                    case 7, 8, 16, 19, 20 -> in.readUnsignedShort();
                    case 15 -> {
                        in.readUnsignedByte();
                        in.readUnsignedShort();
                    }
                    default -> throw new IOException("constant pool tag " + tag);
                }
            }
            return out;
        } catch (IOException e) {
            return List.of(); // cut short or not a class: reported when it is translated
        }
    }

    private static final Pattern IN_DESCRIPTOR = Pattern.compile("L([^;<>()\\[]+)[;<]");

    /** The class names (internal form) a text can stand for: itself, dotted or not, and those of a descriptor or signature. */
    static List<String> classesIn(String text) {
        List<String> out = new ArrayList<>();
        out.add(text.replace('.', '/'));
        if (text.indexOf(';') > 0) {
            Matcher m = IN_DESCRIPTOR.matcher(text);
            while (m.find()) out.add(m.group(1));
        }
        return out;
    }
}
