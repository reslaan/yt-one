import java.io.*;
import java.util.zip.*;
import org.objectweb.asm.*;

/** Makes android.jar usable on a desktop: what only throws there does nothing here, and gives back nothing. */
public final class Hollow {
    public static void main(String[] a) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new BufferedInputStream(new FileInputStream(a[0]))); ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                String n = e.getName();
                if (!n.endsWith(".class") || n.startsWith("java/") || n.startsWith("javax/")) continue;
                out.putNextEntry(new ZipEntry(n));
                out.write(hollow(in.readAllBytes()));
            }
        }
    }

    private static byte[] hollow(byte[] c) {
        ClassReader r = new ClassReader(c);
        final boolean isInterface = (r.getAccess() & Opcodes.ACC_INTERFACE) != 0;
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        r.accept(new ClassVisitor(Opcodes.ASM9, w) {
            private String owner;

            @Override public void visit(int v, int access, String name, String sig, String up, String[] is) {
                owner = name;
                super.visit(Opcodes.V1_8, isInterface ? access : access & ~(Opcodes.ACC_FINAL | Opcodes.ACC_ABSTRACT), name, sig, up, is);
            }

            @Override public void visitInnerClass(String name, String outer, String inner, int access) {
                super.visitInnerClass(name, outer, inner, (access & Opcodes.ACC_INTERFACE) != 0 ? access : access & ~(Opcodes.ACC_FINAL | Opcodes.ACC_ABSTRACT));
            }

            @Override public MethodVisitor visitMethod(int access, final String name, final String d, String sig, String[] ex) {
                if (isInterface && (access & Opcodes.ACC_ABSTRACT) != 0) return super.visitMethod(access, name, d, sig, ex);
                final boolean isStatic = (access & Opcodes.ACC_STATIC) != 0;
                final MethodVisitor m = super.visitMethod((name.equals("<init>") ? Opcodes.ACC_PUBLIC | access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED) : access) & ~(Opcodes.ACC_FINAL | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE), name, d, sig, ex);
                if (name.equals("<init>")) return new MethodVisitor(Opcodes.ASM9, m) {
                    private boolean over;

                    // the call of the class above stays, and then it would throw
                    @Override public void visitTypeInsn(int op, String type) {
                        if (over) return;
                        if (op == Opcodes.NEW && type.equals("java/lang/RuntimeException")) {
                            over = true;
                            super.visitInsn(Opcodes.RETURN);
                        } else super.visitTypeInsn(op, type);
                    }

                    @Override public void visitInsn(int op) { if (!over) super.visitInsn(op); }
                    @Override public void visitLdcInsn(Object v) { if (!over) super.visitLdcInsn(v); }
                    @Override public void visitMethodInsn(int op, String o, String n, String t, boolean i) { if (!over) super.visitMethodInsn(op, o, n, t, i); }
                    @Override public void visitFrame(int t, int n, Object[] l, int s, Object[] k) {}
                };
                m.visitCode();
                Type t = Type.getReturnType(d);
                switch (t.getSort()) {
                    case Type.VOID: m.visitInsn(Opcodes.RETURN); break;
                    case Type.LONG: m.visitInsn(Opcodes.LCONST_0); m.visitInsn(Opcodes.LRETURN); break;
                    case Type.FLOAT: m.visitInsn(Opcodes.FCONST_0); m.visitInsn(Opcodes.FRETURN); break;
                    case Type.DOUBLE: m.visitInsn(Opcodes.DCONST_0); m.visitInsn(Opcodes.DRETURN); break;
                    case Type.OBJECT: case Type.ARRAY:
                        if (isStatic && t.getSort() == Type.OBJECT && t.getInternalName().equals(owner)) {
                            m.visitLdcInsn(t);
                            m.visitMethodInsn(Opcodes.INVOKESTATIC, "Blank", "of", "(Ljava/lang/Class;)Ljava/lang/Object;", false);
                            m.visitTypeInsn(Opcodes.CHECKCAST, owner);
                        } else if (t.getDescriptor().equals("Ljava/lang/String;")) m.visitLdcInsn("");
                        else m.visitInsn(Opcodes.ACONST_NULL);
                        m.visitInsn(Opcodes.ARETURN);
                        break;
                    default: m.visitInsn(Opcodes.ICONST_0); m.visitInsn(Opcodes.IRETURN);
                }
                m.visitMaxs(0, 0);
                m.visitEnd();
                return null;
            }
        }, ClassReader.SKIP_FRAMES);
        return w.toByteArray();
    }
}
