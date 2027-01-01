package legacyconnector.v1_20_1.net.minecraftforge.common.capabilities;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.signature.SignatureReader;
import org.objectweb.asm.signature.SignatureVisitor;

/**
 * {@code new CapabilityToken<IMyCap>(){}}: names a capability interface by its generic argument. Forge rewrote the subclass at load time; here the
 * name is read from the anonymous subclass's generic superclass.
 */
public abstract class CapabilityToken<T> {
    protected String getType() {
        Type superclass;
        try {
            superclass = getClass().getGenericSuperclass();
        } catch (TypeNotPresentException absent) {
            // the capability type belongs to an optional mod that is not installed (Mekanism's Flux Networks integration names IFNEnergyStorage): Forge only
            // ever used the name, never loaded the class
            return absent.typeName();
        } catch (LinkageError incomplete) {
            // the same, for a type the layer stands in for: its interface is there, the library's one it extends is not (the error names that one)
            String named = namedType();
            if (named == null) throw incomplete;
            return named;
        }
        if (superclass instanceof ParameterizedType p && p.getActualTypeArguments().length == 1) {
            Type arg = p.getActualTypeArguments()[0];
            if (arg instanceof Class<?> c) return c.getName();
            if (arg instanceof ParameterizedType pt && pt.getRawType() instanceof Class<?> c) return c.getName();
            return arg.getTypeName();
        }
        throw new IllegalStateException("CapabilityToken subclass without a type argument: " + getClass());
    }

    /** The type argument as the class file writes it, for a type that does not load; null when it cannot be read. */
    private String namedType() {
        ClassLoader loader = getClass().getClassLoader();
        String file = getClass().getName().replace('.', '/') + ".class";
        try (InputStream in = loader == null ? ClassLoader.getSystemResourceAsStream(file) : loader.getResourceAsStream(file)) {
            if (in == null) return null;
            String[] signature = new String[1];
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public void visit(int version, int access, String name, String sign, String superName, String[] interfaces) {
                    signature[0] = sign;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            if (signature[0] == null) return null;
            StringBuilder type = new StringBuilder();
            new SignatureReader(signature[0]).accept(new SignatureVisitor(Opcodes.ASM9) {
                @Override
                public SignatureVisitor visitTypeArgument(char wildcard) {
                    return new SignatureVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitClassType(String name) {
                            type.append(name);
                        }

                        @Override
                        public void visitInnerClassType(String name) {
                            type.append('$').append(name);
                        }

                        @Override
                        public SignatureVisitor visitTypeArgument(char inner) {
                            return new SignatureVisitor(Opcodes.ASM9) {};
                        }
                    };
                }
            });
            return type.isEmpty() ? null : type.toString().replace('/', '.');
        } catch (IOException e) {
            return null;
        }
    }
}
