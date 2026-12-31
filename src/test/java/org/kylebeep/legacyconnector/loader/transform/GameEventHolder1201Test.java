package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.gameevent.GameEventListener;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;

/** A block entity that hears vibrations through {@code GameEventListener.Holder} (1.20 and 1.20.1): the game asks it for its listener. */
class GameEventHolder1201Test implements Opcodes {
    private static final String LISTENER = "net/minecraft/world/level/gameevent/GameEventListener", DESC = "L" + LISTENER + ";";

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theGameFindsTheListenerOfAModsBlockEntity() throws ReflectiveOperationException {
        ClassNode written = new ClassNode();
        written.visit(V17, ACC_PUBLIC, "testmod/Ear", null, "net/minecraft/world/level/block/entity/BlockEntity", new String[] {LISTENER + "$Holder"});
        written.visitField(ACC_PUBLIC, "heard", DESC, null, null);
        var m = written.visitMethod(ACC_PUBLIC, "getListener", "()" + DESC, null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, "testmod/Ear", "heard", DESC);
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 1);
        ClassNode renamed = new ClassNode();
        written.accept(new ClassRemapper(renamed, new SimpleRemapper(Mc1201Tables.forSource("1.20.1").classes)));

        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Class<?> ear = OneCall1201.define("1.20.1", renamed);
        BlockEntity entity = (BlockEntity) ((sun.misc.Unsafe) field.get(null)).allocateInstance(ear);
        GameEventListener listener = (GameEventListener) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {GameEventListener.class},
                (p, method, args) -> null);
        ear.getField("heard").set(entity, listener);
        EntityBlock block = (pos, state) -> entity;
        assertSame(listener, block.getListener(null, entity));
    }
}
