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
            private String owner, above;

            @Override public void visit(int v, int access, String name, String sig, String up, String[] is) {
                owner = name;
                above = up;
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

                    // only the call of the class above stays: what follows would throw in the SDK's jar, and do real work in a whole one
                    @Override public void visitMethodInsn(int op, String o, String n, String t, boolean i) {
                        if (over) return;
                        super.visitMethodInsn(op, o, n, t, i);
                        if (op == Opcodes.INVOKESPECIAL && n.equals("<init>") && (o.equals(above) || o.equals(owner))) {
                            super.visitInsn(Opcodes.RETURN);
                            over = true;
                        }
                    }

                    @Override public void visitTypeInsn(int op, String type) { if (!over) super.visitTypeInsn(op, type); }
                    @Override public void visitInsn(int op) { if (!over) super.visitInsn(op); }
                    @Override public void visitLdcInsn(Object v) { if (!over) super.visitLdcInsn(v); }
                    @Override public void visitIntInsn(int op, int v) { if (!over) super.visitIntInsn(op, v); }
                    @Override public void visitVarInsn(int op, int v) { if (!over) super.visitVarInsn(op, v); }
                    @Override public void visitFieldInsn(int op, String o, String n, String t) { if (!over) super.visitFieldInsn(op, o, n, t); }
                    @Override public void visitInvokeDynamicInsn(String n, String t, org.objectweb.asm.Handle h, Object... a) { if (!over) super.visitInvokeDynamicInsn(n, t, h, a); }
                    @Override public void visitJumpInsn(int op, org.objectweb.asm.Label l) { if (!over) super.visitJumpInsn(op, l); }
                    @Override public void visitIincInsn(int v, int by) { if (!over) super.visitIincInsn(v, by); }
                    @Override public void visitTableSwitchInsn(int a, int b, org.objectweb.asm.Label d, org.objectweb.asm.Label... l) { if (!over) super.visitTableSwitchInsn(a, b, d, l); }
                    @Override public void visitLookupSwitchInsn(org.objectweb.asm.Label d, int[] k, org.objectweb.asm.Label[] l) { if (!over) super.visitLookupSwitchInsn(d, k, l); }
                    @Override public void visitMultiANewArrayInsn(String t, int n) { if (!over) super.visitMultiANewArrayInsn(t, n); }
                    @Override public void visitTryCatchBlock(org.objectweb.asm.Label a, org.objectweb.asm.Label b, org.objectweb.asm.Label c, String t) {}
                    @Override public void visitLocalVariable(String n, String t, String g, org.objectweb.asm.Label a, org.objectweb.asm.Label b, int i) {}
                    @Override public void visitLineNumber(int n, org.objectweb.asm.Label l) {}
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
