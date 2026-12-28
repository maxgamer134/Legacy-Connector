package legacyconnector.v1_21_1.net.minecraft.world.level.levelgen;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** The two kinds of carvers of Minecraft 1.21.1 and older ({@code GenerationStep.Carving}). */
public enum Carving implements StringRepresentable {
    AIR("air"),
    LIQUID("liquid");

    public static final Codec<Carving> CODEC = StringRepresentable.fromEnum(Carving::values);

    private final String name;

    Carving(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
