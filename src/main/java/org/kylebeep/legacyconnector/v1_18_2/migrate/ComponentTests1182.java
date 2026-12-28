package org.kylebeep.legacyconnector.v1_18_2.migrate;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.data.BlockDataSource;
import net.minecraft.network.chat.contents.data.EntityDataSource;
import net.minecraft.network.chat.contents.KeybindContents;
import net.minecraft.network.chat.contents.NbtContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.ScoreContents;
import net.minecraft.network.chat.contents.SelectorContents;
import net.minecraft.network.chat.contents.data.StorageDataSource;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * {@code instanceof} and casts of 1.16-1.18's component classes ({@code TextComponent}, {@code TranslatableComponent}, {@code KeybindComponent},
 * {@code ScoreComponent}, {@code SelectorComponent}, {@code NbtComponent}). Stage B
 * renames them to the layer's stand-ins, but the game's own components (a vanilla button's message, {@code Component.translatable(...)}) are plain
 * {@code MutableComponent}s holding the contents. So {@code message instanceof TranslatableComponent} would be false for every one of them (a mod
 * finding the title screen's buttons by translation key found none). The loader turns such tests into these ({@code CollapsedTypeTests1201}): what
 * the component holds decides, as its class did up to 1.18. A cast of a game component gives a stand-in with the same contents, style and siblings
 * (the 1.18 accessors read it); a cast of anything else throws, as the cast did.
 */
public final class ComponentTests1182 {
    private ComponentTests1182() {}

    public static boolean isTranslatable(Object o) {
        return o instanceof LegacyTranslatableComponent1182 || o instanceof MutableComponent c && c.getContents() instanceof TranslatableContents;
    }

    public static boolean isText(Object o) {
        return o instanceof LegacyTextComponent1182 || o instanceof MutableComponent c && c.getContents() instanceof PlainTextContents;
    }

    public static boolean isKeybind(Object o) {
        return o instanceof LegacyKeybindComponent1182 || o instanceof MutableComponent c && c.getContents() instanceof KeybindContents;
    }

    public static boolean isScore(Object o) {
        return o instanceof LegacyScoreComponent1182 || o instanceof MutableComponent c && c.getContents() instanceof ScoreContents;
    }

    public static boolean isSelector(Object o) {
        return o instanceof LegacySelectorComponent1182 || o instanceof MutableComponent c && c.getContents() instanceof SelectorContents;
    }

    public static boolean isNbt(Object o) {
        return o instanceof LegacyNbtComponent1182 || o instanceof MutableComponent c && c.getContents() instanceof NbtContents;
    }

    public static boolean isBlockNbt(Object o) {
        return o instanceof LegacyNbtComponent1182.Block || o instanceof MutableComponent c
                && c.getContents() instanceof NbtContents n && n.getDataSource() instanceof BlockDataSource;
    }

    public static boolean isEntityNbt(Object o) {
        return o instanceof LegacyNbtComponent1182.Entity || o instanceof MutableComponent c
                && c.getContents() instanceof NbtContents n && n.getDataSource() instanceof EntityDataSource;
    }

    public static boolean isStorageNbt(Object o) {
        return o instanceof LegacyNbtComponent1182.Storage || o instanceof MutableComponent c
                && c.getContents() instanceof NbtContents n && n.getDataSource() instanceof StorageDataSource;
    }

    public static LegacyTranslatableComponent1182 asTranslatable(Object o) {
        if (o == null || o instanceof LegacyTranslatableComponent1182) return (LegacyTranslatableComponent1182) o;
        if (o instanceof MutableComponent c && c.getContents() instanceof TranslatableContents t) {
            return copy(c, new LegacyTranslatableComponent1182(t.getKey(), t.getArgs()));
        }
        throw castFailed(o, "TranslatableComponent");
    }

    public static LegacyTextComponent1182 asText(Object o) {
        if (o == null || o instanceof LegacyTextComponent1182) return (LegacyTextComponent1182) o;
        if (o instanceof MutableComponent c && c.getContents() instanceof PlainTextContents t) return copy(c, new LegacyTextComponent1182(t.text()));
        throw castFailed(o, "TextComponent");
    }

    public static LegacyKeybindComponent1182 asKeybind(Object o) {
        if (o == null || o instanceof LegacyKeybindComponent1182) return (LegacyKeybindComponent1182) o;
        if (o instanceof MutableComponent c && c.getContents() instanceof KeybindContents k) return copy(c, new LegacyKeybindComponent1182(k.getName()));
        throw castFailed(o, "KeybindComponent");
    }

    public static LegacyScoreComponent1182 asScore(Object o) {
        if (o == null || o instanceof LegacyScoreComponent1182) return (LegacyScoreComponent1182) o;
        if (o instanceof MutableComponent c && c.getContents() instanceof ScoreContents s) return copy(c, new LegacyScoreComponent1182(s.getName(), s.getObjective()));
        throw castFailed(o, "ScoreComponent");
    }

    public static LegacySelectorComponent1182 asSelector(Object o) {
        if (o == null || o instanceof LegacySelectorComponent1182) return (LegacySelectorComponent1182) o;
        if (o instanceof MutableComponent c && c.getContents() instanceof SelectorContents s) return copy(c, new LegacySelectorComponent1182(s.getPattern(), s.getSeparator()));
        throw castFailed(o, "SelectorComponent");
    }

    public static LegacyNbtComponent1182.Block asBlockNbt(Object o) {
        if (o == null || o instanceof LegacyNbtComponent1182.Block) return (LegacyNbtComponent1182.Block) o;
        if (o instanceof MutableComponent c && c.getContents() instanceof NbtContents n && n.getDataSource() instanceof BlockDataSource s) {
            return copy(c, new LegacyNbtComponent1182.Block(n.getNbtPath(), n.isInterpreting(), s.posPattern(), n.getSeparator()));
        }
        throw castFailed(o, "NbtComponent.BlockNbtComponent");
    }

    public static LegacyNbtComponent1182.Entity asEntityNbt(Object o) {
        if (o == null || o instanceof LegacyNbtComponent1182.Entity) return (LegacyNbtComponent1182.Entity) o;
        if (o instanceof MutableComponent c && c.getContents() instanceof NbtContents n && n.getDataSource() instanceof EntityDataSource s) {
            return copy(c, new LegacyNbtComponent1182.Entity(n.getNbtPath(), n.isInterpreting(), s.selectorPattern(), n.getSeparator()));
        }
        throw castFailed(o, "NbtComponent.EntityNbtComponent");
    }

    public static LegacyNbtComponent1182.Storage asStorageNbt(Object o) {
        if (o == null || o instanceof LegacyNbtComponent1182.Storage) return (LegacyNbtComponent1182.Storage) o;
        if (o instanceof MutableComponent c && c.getContents() instanceof NbtContents n && n.getDataSource() instanceof StorageDataSource s) {
            return copy(c, new LegacyNbtComponent1182.Storage(n.getNbtPath(), n.isInterpreting(), s.id(), n.getSeparator()));
        }
        throw castFailed(o, "NbtComponent.StorageNbtComponent");
    }

    public static LegacyNbtComponent1182 asNbt(Object o) {
        if (isBlockNbt(o)) return asBlockNbt(o);
        if (isEntityNbt(o)) return asEntityNbt(o);
        if (isStorageNbt(o)) return asStorageNbt(o);
        if (o == null || o instanceof LegacyNbtComponent1182) return (LegacyNbtComponent1182) o;
        throw castFailed(o, "NbtComponent");
    }

    private static <T extends MutableComponent> T copy(MutableComponent from, T to) {
        to.setStyle(from.getStyle());
        for (Component sibling : from.getSiblings()) to.append(sibling);
        return to;
    }

    private static ClassCastException castFailed(Object o, String type) {
        return new ClassCastException("class " + o.getClass().getName() + " cannot be cast to " + type);
    }
}
