package dev.eyecrasher.jukeboxplaylists;

import cpw.mods.fml.relauncher.IFMLLoadingPlugin;
import java.util.Map;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

@IFMLLoadingPlugin.MCVersion("1.7.10")
@IFMLLoadingPlugin.SortingIndex(1001)
@IFMLLoadingPlugin.TransformerExclusions("dev.eyecrasher.jukeboxplaylists.JukeboxRemovalHook")
public final class JukeboxRemovalHook implements IFMLLoadingPlugin, IClassTransformer {
    @Override public String[] getASMTransformerClass() {
        return new String[]{getClass().getName(), "dev.eyecrasher.jukeboxplaylists.LegacySoundHook"};
    }

    @Override public String getModContainerClass() { return null; }
    @Override public String getSetupClass() { return null; }
    @Override public String getAccessTransformerClass() { return null; }
    @Override public void injectData(Map<String, Object> data) { }

    @Override
    public byte[] transform(String name, String transformedName, byte[] code) {
        if (code == null || !"net.minecraft.block.BlockJukebox".equals(transformedName)) return code;
        ClassReader reader = new ClassReader(code);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                MethodVisitor method = super.visitMethod(access, name, descriptor, signature, exceptions);
                boolean breaking = ("func_149749_a".equals(name) || "breakBlock".equals(name))
                        && "(Lnet/minecraft/world/World;IIILnet/minecraft/block/Block;I)V".equals(descriptor);
                boolean changingRecord = ("func_149926_b".equals(name)
                        && "(Lnet/minecraft/world/World;IIILnet/minecraft/item/ItemStack;)V".equals(descriptor))
                        || ("func_149925_e".equals(name) && "(Lnet/minecraft/world/World;III)V".equals(descriptor));
                if (!breaking && !changingRecord) return method;
                return new MethodVisitor(Opcodes.ASM5, method) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean itf) {
                        super.visitMethodInsn(opcode, owner, name, descriptor, itf);
                        if (changingRecord && "net/minecraft/block/BlockJukebox$TileEntityJukebox".equals(owner)
                                && "func_145857_a".equals(name) && "(Lnet/minecraft/item/ItemStack;)V".equals(descriptor)) {
                            notifyPositions("changedRecord");
                        }
                    }

                    @Override
                    public void visitInsn(int opcode) {
                        if (breaking && opcode == Opcodes.RETURN) notifyPositions("removed");
                        super.visitInsn(opcode);
                    }

                    private void notifyPositions(String hook) {
                        visitVarInsn(Opcodes.ALOAD, 1);
                        visitVarInsn(Opcodes.ILOAD, 2);
                        visitVarInsn(Opcodes.ILOAD, 3);
                        visitVarInsn(Opcodes.ILOAD, 4);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/eyecrasher/jukeboxplaylists/PlaylistPositions",
                                hook, "(Lnet/minecraft/world/World;III)V", false);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
