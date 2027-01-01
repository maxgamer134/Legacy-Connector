package lccheck;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Collection;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.launch.platform.container.ContainerHandleVirtual;
import org.spongepowered.asm.launch.platform.container.IContainerHandle;
import org.spongepowered.asm.service.IClassBytecodeProvider;
import org.spongepowered.asm.service.IClassProvider;
import org.spongepowered.asm.logging.Level;
import org.spongepowered.asm.logging.LoggerAdapterAbstract;
import org.spongepowered.asm.mixin.transformer.IMixinTransformerFactory;
import org.spongepowered.asm.service.IClassTracker;
import org.spongepowered.asm.service.IMixinInternal;
import org.spongepowered.asm.service.IMixinAuditTrail;
import org.spongepowered.asm.service.ITransformerProvider;
import org.spongepowered.asm.service.MixinServiceAbstract;

/** The Mixin service of the check: the class bytes Connector's adapter asks Mixin for come from the jars under check, no game and no ModLauncher. */
public final class MixinStandIn extends MixinServiceAbstract implements IClassProvider, IClassBytecodeProvider {
    static volatile ClassLoader classes = MixinStandIn.class.getClassLoader();
    /** What Mixin makes its transformer from; it hands this to its service when it starts. */
    static volatile IMixinTransformerFactory factory;
    /** What Mixin said about mixins it could not apply, since the last time this was cleared. */
    static final List<String> problems = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

    /** Mixin's messages: kept where they say that something did not apply, not printed. */
    private static final class Recording extends LoggerAdapterAbstract {
        Recording(String name) {
            super(name);
        }

        @Override
        public String getType() {
            return "lccheck";
        }

        @Override
        public void catching(Level level, Throwable t) {
            keep(level, String.valueOf(t));
        }

        @Override
        public void log(Level level, String message, Object... params) {
            StringBuilder s = new StringBuilder(message);
            for (Object p : params) {
                int at = s.indexOf("{}");
                if (at >= 0) s.replace(at, at + 2, String.valueOf(p));
                else s.append(' ').append(p);
            }
            keep(level, s.toString());
        }

        @Override
        public void log(Level level, String message, Throwable t) {
            keep(level, message + " " + t);
        }

        @Override
        public <T extends Throwable> T throwing(T t) {
            return t;
        }

        private void keep(Level level, String message) {
            if ((level == Level.ERROR || level == Level.WARN || level == Level.FATAL) && message.contains("Mixin apply")) problems.add(message);
        }
    }

    @Override
    public void offer(IMixinInternal internal) {
        if (internal instanceof IMixinTransformerFactory f) factory = f;
        super.offer(internal);
    }

    @Override
    protected org.spongepowered.asm.logging.ILogger createLogger(String name) {
        return new Recording(name);
    }

    @Override
    public String getName() {
        return "lccheck";
    }

    @Override
    public boolean isValid() {
        return true;
    }

    @Override
    public IClassProvider getClassProvider() {
        return this;
    }

    @Override
    public IClassBytecodeProvider getBytecodeProvider() {
        return this;
    }

    @Override
    public ITransformerProvider getTransformerProvider() {
        return null;
    }

    @Override
    public IClassTracker getClassTracker() {
        return null;
    }

    @Override
    public IMixinAuditTrail getAuditTrail() {
        return null;
    }

    @Override
    public Collection<String> getPlatformAgents() {
        return List.of();
    }

    @Override
    public IContainerHandle getPrimaryContainer() {
        return new ContainerHandleVirtual("lccheck");
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        return classes.getResourceAsStream(name);
    }

    @Override
    public URL[] getClassPath() {
        return new URL[0];
    }

    @Override
    public Class<?> findClass(String name) throws ClassNotFoundException {
        return Class.forName(name, false, classes);
    }

    @Override
    public Class<?> findClass(String name, boolean initialize) throws ClassNotFoundException {
        return Class.forName(name, initialize, classes);
    }

    @Override
    public Class<?> findAgentClass(String name, boolean initialize) throws ClassNotFoundException {
        return Class.forName(name, initialize, classes);
    }

    @Override
    public ClassNode getClassNode(String name) throws ClassNotFoundException, IOException {
        return getClassNode(name, true, 0);
    }

    @Override
    public ClassNode getClassNode(String name, boolean runTransformers) throws ClassNotFoundException, IOException {
        return getClassNode(name, runTransformers, 0);
    }

    @Override
    public ClassNode getClassNode(String name, boolean runTransformers, int flags) throws ClassNotFoundException, IOException {
        try (InputStream in = classes.getResourceAsStream(name.replace('.', '/') + ".class")) {
            if (in == null) throw new ClassNotFoundException(name);
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, flags);
            return node;
        }
    }
}
