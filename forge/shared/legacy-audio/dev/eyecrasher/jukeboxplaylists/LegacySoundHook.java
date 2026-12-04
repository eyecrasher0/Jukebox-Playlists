package dev.eyecrasher.jukeboxplaylists;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

public final class LegacySoundHook implements IClassTransformer {
    private static final String CODEC = "dev/eyecrasher/jukeboxplaylists/client/LegacyStreamCodec";
    private static final String ADAPTER = "dev/eyecrasher/jukeboxplaylists/client/LegacyPlaybackEvents";
    private static final String PLAYER = "(Lnet/minecraft/entity/player/EntityPlayer;";
    private static final String URL = "(Ljava/net/URL;)Ljava/net/URL;";

    @Override public byte[] transform(String name, String transformedName, byte[] code) {
        boolean renderer = "net.minecraft.client.renderer.RenderGlobal".equals(transformedName);
        if (code == null || !renderer && !"net.minecraft.client.audio.SoundManager".equals(transformedName)) {
            return code;
        }
        ClassReader reader = new ClassReader(code);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc,
                    String signature, String[] exceptions) {
                MethodVisitor next = super.visitMethod(access, name, desc, signature, exceptions);
                if (renderer) return eventHook(next, name, desc);
                boolean url = name.equals("getURLForSoundResource") || name.equals("func_148612_a");
                boolean pitch = name.equals("getNormalizedPitch") || name.equals("func_148606_a")
                        || name.equals("getClampedPitch") || name.equals("func_188772_d");
                if (!url && !pitch) return next;
                return new MethodVisitor(Opcodes.ASM5, next) {
                    @Override public void visitInsn(int opcode) {
                        if (url && opcode == Opcodes.ARETURN) {
                            visitMethodInsn(Opcodes.INVOKESTATIC, CODEC, "withOffset", URL, false);
                        } else if (pitch && opcode == Opcodes.FRETURN) {
                            super.visitInsn(Opcodes.DUP);
                            visitMethodInsn(Opcodes.INVOKESTATIC, CODEC, "capturePitch", "(F)V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }

    private static MethodVisitor eventHook(MethodVisitor next, String method, String descriptor) {
        boolean old = descriptor.equals(PLAYER + "IIIII)V")
                && (method.equals("playAuxSFX") || method.equals("func_72706_a"));
        boolean newer = !old && descriptor.startsWith(PLAYER + "ILnet/minecraft/util/")
                && descriptor.endsWith("BlockPos;I)V")
                && (method.equals("playAuxSFX") || method.equals("playEvent") || method.equals("func_180439_a"));
        if (!old && !newer) return next;

        return new MethodVisitor(Opcodes.ASM5, next) {
            @Override public void visitCode() {
                super.visitCode();
                visitVarInsn(Opcodes.ALOAD, 0);
                visitVarInsn(Opcodes.ILOAD, 2);
                if (old) {
                    for (int index = 3; index <= 6; index++) visitVarInsn(Opcodes.ILOAD, index);
                } else {
                    visitVarInsn(Opcodes.ALOAD, 3);
                    visitVarInsn(Opcodes.ILOAD, 4);
                }
                String arguments = old ? "IIIII" : descriptor.substring(PLAYER.length(), descriptor.length() - 2);
                visitMethodInsn(Opcodes.INVOKESTATIC, ADAPTER, "begin", "(Ljava/lang/Object;" + arguments + ")V", false);
            }

            @Override public void visitInsn(int opcode) {
                if (opcode == Opcodes.RETURN) visitMethodInsn(Opcodes.INVOKESTATIC, ADAPTER, "end", "()V", false);
                super.visitInsn(opcode);
            }
        };
    }
}
