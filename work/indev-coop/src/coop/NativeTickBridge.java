package coop;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Routes calls that need multiplayer context through the server world. */
public final class NativeTickBridge {
    private static final ThreadLocal<IndevWorld> ACTIVE = new ThreadLocal<>();
    private static final ThreadLocal<Object> STARTER_WORLD = new ThreadLocal<>();

    private static final ThreadLocal<Consumer<Object>> LEVEL_TAG = new ThreadLocal<>();

    static <T> T withLevelTag(Consumer<Object> callback, Supplier<T> action) {
        LEVEL_TAG.set(callback);
        try {
            return action.get();
        } finally {
            LEVEL_TAG.remove();
        }
    }

    public static void levelTag(Object tag) {
        Consumer<Object> callback = LEVEL_TAG.get();
        if (callback != null) callback.accept(tag);
    }

    static void run(IndevWorld world, Runnable tick) {
        ACTIVE.set(world);
        try {
            tick.run();
        } finally {
            ACTIVE.remove();
        }
    }

    public static void tickEntity(Object entity) {
        IndevWorld world = ACTIVE.get();
        if (world == null) throw new IllegalStateException("Native entity tick outside the server tick");
        world.tickNativeEntity(entity);
    }

    public static boolean arrowHit(Object target, Object arrow, int damage) {
        IndevWorld world = ACTIVE.get();
        if (world == null) throw new IllegalStateException("Native arrow hit outside the server tick");
        return world.arrowHit(target, arrow, damage);
    }

    public static void finishLivingTick(Object entity) {
        IndevWorld world = ACTIVE.get();
        if (world == null) throw new IllegalStateException("Native living tick outside the server tick");
        world.finishLivingTick(entity);
    }

    public static float knockbackDivisor(float distance) {
        // At identical horizontal coordinates the original numerator is also zero.
        return distance == 0f ? 1f : distance;
    }

    static void buildStarterHouse(Object world, Runnable build) {
        STARTER_WORLD.set(world);
        try {
            build.run();
        } finally {
            STARTER_WORLD.remove();
        }
    }

    public static Object starterWorld() {
        return STARTER_WORLD.get();
    }

    static final class Loader extends URLClassLoader {
        private final NativeProjection projection;
        private final BuildProfile build;

        Loader(URL jar, BuildProfile build) throws IOException {
            super(new URL[] {jar}, NativeTickBridge.class.getClassLoader());
            this.build = build;
            projection = build == BuildProfile.FEBRUARY_23 ? null : new NativeProjection(this, build);
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            String internalName = name.replace('.', '/');
            String originalName = projection == null ? internalName : projection.originalClass(internalName);
            if (originalName == null) throw new ClassNotFoundException(name);
            String path = originalName + ".class";
            URL url = findResource(path);
            if (url == null) throw new ClassNotFoundException(name);
            try (InputStream input = url.openStream()) {
                java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                for (int count; (count = input.read(chunk)) != -1;) buffer.write(chunk, 0, count);
                byte[] bytes = buffer.toByteArray();
                if (projection != null) bytes = projection.project(bytes);
                if (name.equals("net.minecraft.a.a.a") && !build.usesIndexedInventory()) bytes = patchLevelCodec(bytes);
                if (name.equals(build.hasAppletGenerator() ? "net.minecraft.a.a.g" : "net.minecraft.a.a.i")) {
                    bytes = patchTickCall(bytes, false);
                }
                if (name.equals("net.minecraft.a.c.d.a") && !build.usesFebruary02Engine()) bytes = patchTickCall(bytes, true);
                if (name.equals("net.minecraft.a.c.e")) {
                    bytes = patchLivingTick(bytes);
                    if (build.usesEarlyFebruaryEngine()) bytes = patchKnockback(bytes);
                }
                if (build.hasCreativePicker()) {
                    if (name.equals("net.minecraft.client.a.c")) bytes = exposePlayerInput(bytes);
                }
                if (build.hasAppletGenerator() && name.equals("net.minecraft.a.c.b")) bytes = exposeMobMovement(bytes);
                if (build.hasControllerStarterHouse() && name.equals("net.minecraft.client.d.b")) {
                    bytes = patchStarterHouse(bytes);
                }
                if (build.hasAppletGenerator()) {
                    if (name.equals("net.minecraft.client.d")) bytes = extractAppletGenerator(bytes);
                    if (name.equals("net.minecraft.a.a.c.a")) bytes = dropGeneratorProgress(bytes);
                } else if (name.equals("net.minecraft.a.a.g")) {
                    bytes = patchSoundRange(bytes);
                }
                return defineClass(name, bytes, 0, bytes.length);
            } catch (IOException exception) {
                throw new ClassNotFoundException(name, exception);
            }
        }

        private byte[] patchStarterHouse(byte[] bytes) {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    MethodVisitor method = super.visitMethod(access, name, desc, signature, exceptions);
                    if (!name.equals("indevmp$m_46440196")) return method;
                    return new MethodVisitor(Opcodes.ASM9, method) {
                        @Override
                        public void visitFieldInsn(int opcode, String owner, String field, String type) {
                            if (opcode == Opcodes.GETFIELD && owner.equals("net/minecraft/client/d")
                                    && type.equals("Lnet/minecraft/a/a/g;")) {
                                super.visitInsn(Opcodes.POP);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, "coop/NativeTickBridge", "starterWorld",
                                        "()Ljava/lang/Object;", false);
                                super.visitTypeInsn(Opcodes.CHECKCAST, "net/minecraft/a/a/g");
                            } else super.visitFieldInsn(opcode, owner, field, type);
                        }
                    };
                }
            }, 0);
            return writer.toByteArray();
        }

        private byte[] exposeMobMovement(byte[] bytes) {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int flags, String name, String desc, String signature, String[] exceptions) {
                    if (name.equals("b") && desc.equals("(FF)V")) {
                        flags = (flags & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
                    }
                    return super.visitMethod(flags, name, desc, signature, exceptions);
                }
            }, 0);
            return writer.toByteArray();
        }

        private byte[] exposePlayerInput(byte[] bytes) {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public void visit(int version, int access, String name, String signature, String parent, String[] interfaces) {
                    super.visit(version, access | Opcodes.ACC_PUBLIC, name, signature, parent, interfaces);
                }

                @Override
                public MethodVisitor visitMethod(int flags, String name, String desc, String signature, String[] exceptions) {
                    int access = name.equals("<init>") ? flags | Opcodes.ACC_PUBLIC : flags;
                    return super.visitMethod(access, name, desc, signature, exceptions);
                }
            }, 0);
            return writer.toByteArray();
        }

        private byte[] extractAppletGenerator(byte[] bytes) {
            String client = "net/minecraft/client/d";
            String worldType = "Lnet/minecraft/a/a/g;";
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            int[] result = {0, 0};
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public void visit(int version, int access, String name, String signature, String parent, String[] interfaces) {
                    writer.visit(version, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, client, null, "java/lang/Object", null);
                    MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
                    init.visitCode();
                    init.visitVarInsn(Opcodes.ALOAD, 0);
                    init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                    init.visitInsn(Opcodes.RETURN);
                    init.visitMaxs(0, 0);
                    init.visitEnd();
                }

                @Override
                public MethodVisitor visitMethod(int flags, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals("indevmp$m_16924879") || !descriptor.equals("(I)V")) return null;
                    result[0]++;
                    MethodVisitor output = writer.visitMethod(Opcodes.ACC_PUBLIC, "indevmp$generate", "(I)" + worldType, null, null);
                    return new MethodVisitor(Opcodes.ASM9, withoutProgress(output)) {
                        private boolean inlineProgress;
                        private boolean removedIntro;

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String field, String desc) {
                            if (inlineProgress) return;
                            if (build.hasCreativePicker() && !removedIntro && opcode == Opcodes.GETFIELD
                                    && owner.equals("net/minecraft/a/a/c/a") && desc.equals("Lnet/minecraft/client/a;")) {
                                inlineProgress = true;
                                removedIntro = true;
                                super.visitInsn(Opcodes.POP);
                                return;
                            }
                            if (opcode == Opcodes.GETFIELD && owner.equals(client)) {
                                // Both client fields are optional here: the session name and the progress display.
                                super.visitInsn(Opcodes.POP);
                                super.visitInsn(Opcodes.ACONST_NULL);
                            } else {
                                super.visitFieldInsn(opcode, owner, field, desc);
                            }
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                            if (inlineProgress) {
                                if (owner.equals("org/lwjgl/opengl/GL11") && name.equals("glTranslatef")) inlineProgress = false;
                                return;
                            }
                            if (owner.equals(client) && desc.equals("(" + worldType + ")V")) {
                                result[1]++;
                                super.visitInsn(Opcodes.SWAP);
                                super.visitInsn(Opcodes.POP);
                            } else {
                                super.visitMethodInsn(opcode, owner, name, desc, itf);
                            }
                        }

                        @Override
                        public void visitInsn(int opcode) {
                            if (!inlineProgress) super.visitInsn(opcode == Opcodes.RETURN ? Opcodes.ARETURN : opcode);
                        }

                        @Override
                        public void visitVarInsn(int opcode, int slot) {
                            if (!inlineProgress) super.visitVarInsn(opcode, slot);
                        }

                        @Override
                        public void visitLdcInsn(Object value) {
                            if (!inlineProgress) super.visitLdcInsn(value);
                        }

                        @Override
                        public void visitIntInsn(int opcode, int value) {
                            if (!inlineProgress) super.visitIntInsn(opcode, value);
                        }

                        @Override
                        public void visitJumpInsn(int opcode, org.objectweb.asm.Label label) {
                            if (!inlineProgress) super.visitJumpInsn(opcode, label);
                        }

                        @Override
                        public void visitTypeInsn(int opcode, String type) {
                            if (!inlineProgress) super.visitTypeInsn(opcode, type);
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG);
            if (result[0] != 1 || result[1] != 1) throw new IllegalStateException("Unexpected applet generator layout");
            return writer.toByteArray();
        }

        private byte[] dropGeneratorProgress(byte[] bytes) {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int flags, String name, String desc, String signature, String[] exceptions) {
                    return withoutProgress(super.visitMethod(flags, name, desc, signature, exceptions));
                }
            }, 0);
            return writer.toByteArray();
        }

        private MethodVisitor withoutProgress(MethodVisitor output) {
            return new MethodVisitor(Opcodes.ASM9, output) {
                @Override
                public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                    if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals("net/minecraft/client/a")
                            && (desc.equals("(Ljava/lang/String;)V") || desc.equals("(I)V"))) {
                        super.visitInsn(Opcodes.POP2);
                    } else {
                        super.visitMethodInsn(opcode, owner, name, desc, itf);
                    }
                }
            };
        }

        private byte[] patchLevelCodec(byte[] bytes) {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            int[] calls = {0, 0};
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int flags, String name, String descriptor, String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9, super.visitMethod(flags, name, descriptor, signature, exceptions)) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                            if (owner.equals("com/a/a/j") && desc.equals("(Lcom/a/a/j;Ljava/io/DataOutput;)V")) {
                                // Duplicate the root tag beneath the output stream.
                                super.visitInsn(Opcodes.DUP2);
                                super.visitInsn(Opcodes.POP);
                                visitLevelTag();
                                calls[0]++;
                            }
                            super.visitMethodInsn(opcode, owner, name, desc, itf);
                            if (owner.equals("net/minecraft/client/a") && desc.equals("(Ljava/io/InputStream;)Lcom/a/a/c;")) {
                                super.visitInsn(Opcodes.DUP);
                                visitLevelTag();
                                calls[1]++;
                            }
                        }

                        private void visitLevelTag() {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "coop/NativeTickBridge", "levelTag",
                                "(Ljava/lang/Object;)V", false);
                        }
                    };
                }
            }, 0);
            if (calls[0] != 1 || calls[1] != 1) throw new IllegalStateException("Native level codec changed");
            return writer.toByteArray();
        }

        private byte[] patchLivingTick(byte[] bytes) {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            int[] replaced = {0};
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int flags, String name, String descriptor, String signature, String[] exceptions) {
                    MethodVisitor visitor = super.visitMethod(flags, name, descriptor, signature, exceptions);
                    if (!name.equals("b_") || !descriptor.equals("()V")) return visitor;
                    return new MethodVisitor(Opcodes.ASM9, visitor) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean itf) {
                            if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals("net/minecraft/a/c/e")
                                    && name.equals("f") && descriptor.equals("()V")) {
                                replaced[0]++;
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, "coop/NativeTickBridge", "finishLivingTick",
                                    "(Ljava/lang/Object;)V", false);
                            } else {
                                super.visitMethodInsn(opcode, owner, name, descriptor, itf);
                            }
                        }
                    };
                }
            }, 0);
            if (replaced[0] != 1) throw new IllegalStateException("Unexpected Indev living tick layout");
            return writer.toByteArray();
        }

        private byte[] patchKnockback(byte[] bytes) {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            int[] replaced = {0};
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int flags, String name, String descriptor, String signature, String[] exceptions) {
                    MethodVisitor visitor = super.visitMethod(flags, name, descriptor, signature, exceptions);
                    if (!name.equals("a") || !descriptor.equals(build.usesFebruary02Engine() ? "(Lnet/minecraft/a/c/b;I)V" : "(Lnet/minecraft/a/c/b;I)Z")) return visitor;
                    return new MethodVisitor(Opcodes.ASM9, visitor) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                            super.visitMethodInsn(opcode, owner, name, desc, itf);
                            if (opcode == Opcodes.INVOKESTATIC && owner.equals("a/a")
                                    && name.equals("c") && desc.equals("(F)F")) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, "coop/NativeTickBridge",
                                    "knockbackDivisor", "(F)F", false);
                                replaced[0]++;
                            }
                        }
                    };
                }
            }, 0);
            if (replaced[0] != 1) throw new IllegalStateException("Unexpected early Indev knockback layout");
            return writer.toByteArray();
        }

        private byte[] patchSoundRange(byte[] bytes) {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            int[] replaced = {0};
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int flags, String name, String descriptor, String signature, String[] exceptions) {
                    MethodVisitor visitor = super.visitMethod(flags, name, descriptor, signature, exceptions);
                    if (!name.equals("a") || !(descriptor.equals("(Lnet/minecraft/a/c/b;Ljava/lang/String;FF)V")
                            || descriptor.equals("(FFFLjava/lang/String;FF)V"))) return visitor;
                    return new MethodVisitor(Opcodes.ASM9, visitor) {
                        @Override
                        public void visitLdcInsn(Object value) {
                            // The receiving client applies the original range to its own listener.
                            if (Float.valueOf(build.usesPrototypeStacks() ? 256f : 16f).equals(value)) {
                                replaced[0]++;
                                value = Float.POSITIVE_INFINITY;
                            }
                            super.visitLdcInsn(value);
                        }
                    };
                }
            }, 0);
            if (replaced[0] != (build.usesPrototypeStacks() ? 1 : 4)) throw new IllegalStateException("Unexpected Indev sound range layout: " + replaced[0]);
            return writer.toByteArray();
        }

        private byte[] patchTickCall(byte[] bytes, boolean arrow) {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            int[] replaced = {0};
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public MethodVisitor visitMethod(int flags, String name, String descriptor, String signature, String[] exceptions) {
                    MethodVisitor visitor = super.visitMethod(flags, name, descriptor, signature, exceptions);
                    if (!name.equals(arrow ? "b_" : build.hasAppletGenerator() ? "c" : "a") || !descriptor.equals("()V")) return visitor;
                    return new MethodVisitor(Opcodes.ASM9, visitor) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean itf) {
                            if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals("net/minecraft/a/c/b")
                                    && name.equals(arrow ? "a" : "b_")
                                    && descriptor.equals(arrow ? "(Lnet/minecraft/a/c/b;I)Z" : "()V")) {
                                replaced[0]++;
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, "coop/NativeTickBridge",
                                    arrow ? "arrowHit" : "tickEntity",
                                    arrow ? "(Ljava/lang/Object;Ljava/lang/Object;I)Z" : "(Ljava/lang/Object;)V", false);
                            } else {
                                super.visitMethodInsn(opcode, owner, name, descriptor, itf);
                            }
                        }
                    };
                }
            }, 0);
            if (replaced[0] != 1) throw new IllegalStateException("Unexpected Indev " + (arrow ? "arrow hit" : "entity tick") + " layout");
            return writer.toByteArray();
        }
    }
}
