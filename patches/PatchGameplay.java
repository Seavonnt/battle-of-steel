import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** 第一刀：去掉原版 HUD、物品栏/合成界面、挖掘/攻击/使用。 */
public class PatchGameplay {
    static final String GUI = "net/minecraft/client/gui/Gui";
    static final String MC = "net/minecraft/client/Minecraft";
    static final String GAMEMODE = "net/minecraft/client/multiplayer/MultiPlayerGameMode";

    public static void main(String[] args) throws Exception {
        Path src = Path.of(args[0]);
        Path dst = Path.of(args[1]);
        Files.deleteIfExists(dst);
        try (ZipInputStream zin = new ZipInputStream(Files.newInputStream(src));
             ZipOutputStream zout = new ZipOutputStream(Files.newOutputStream(dst))) {
            ZipEntry e;
            byte[] buf = new byte[65536];
            while ((e = zin.getNextEntry()) != null) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                int n;
                while ((n = zin.read(buf)) > 0) bo.write(buf, 0, n);
                byte[] data = bo.toByteArray();
                String name = e.getName();
                if (name.equals(GUI + ".class")) data = patchGui(data);
                else if (name.equals(MC + ".class")) data = patchMinecraft(data);
                else if (name.equals(GAMEMODE + ".class")) data = patchGameMode(data);
                ZipEntry ne = new ZipEntry(name);
                zout.putNextEntry(ne);
                zout.write(data);
                zout.closeEntry();
            }
        }
        System.out.println("patched -> " + dst);
    }

    static byte[] patchGui(byte[] in) throws Exception {
        ClassNode cn = read(in);
        for (MethodNode m : cn.methods) {
            if (m.name.equals("m_280421_") && m.desc.equals("(Lnet/minecraft/client/gui/GuiGraphics;F)V")) {
                m.instructions.clear();
                m.instructions.add(new InsnNode(Opcodes.RETURN));
                m.tryCatchBlocks.clear();
                m.localVariables = null;
                System.out.println("[patch] Gui.m_280421_ -> empty");
            }
        }
        return write(cn);
    }

    static byte[] patchMinecraft(byte[] in) throws Exception {
        ClassNode cn = read(in);
        for (MethodNode m : cn.methods) {
            if (m.name.equals("m_91152_") && m.desc.equals("(Lnet/minecraft/client/gui/screens/Screen;)V")) {
                InsnList ins = new InsnList();
                LabelNode orig = new LabelNode();
                LabelNode ret = new LabelNode();
                ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
                ins.add(new JumpInsnNode(Opcodes.IFNULL, orig));
                for (String bad : new String[]{"InventoryScreen", "CraftingScreen"}) {
                    ins.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    ins.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false));
                    ins.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getName", "()Ljava/lang/String;", false));
                    ins.add(new LdcInsnNode(bad));
                    ins.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "contains", "(Ljava/lang/CharSequence;)Z", false));
                    ins.add(new JumpInsnNode(Opcodes.IFNE, ret));
                }
                ins.add(new JumpInsnNode(Opcodes.GOTO, orig));
                ins.add(ret);
                ins.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                ins.add(new InsnNode(Opcodes.RETURN));
                ins.add(orig);
                ins.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                m.instructions.insert(ins);
                System.out.println("[patch] Minecraft.m_91152_ blocks Inventory/Crafting");
            }
        }
        return write(cn);
    }

    static byte[] patchGameMode(byte[] in) throws Exception {
        ClassNode cn = read(in);
        for (MethodNode m : cn.methods) {
            String d = m.desc;
            if (m.name.equals("m_105267_") && d.equals("(Lnet/minecraft/core/BlockPos;)Z")) stub(m, Opcodes.ICONST_0, Opcodes.IRETURN);
            else if (m.name.equals("m_105269_") && d.startsWith("(Lnet/minecraft/core/BlockPos;")) stub(m, Opcodes.ICONST_0, Opcodes.IRETURN);
            else if (m.name.equals("m_105223_") && d.endsWith(")V")) stub(m, -1, Opcodes.RETURN);
            else if (m.name.equals("m_105226_") && d.endsWith(")Lnet/minecraft/world/InteractionResult;")) pass(m);
            else if (m.name.equals("m_105230_") && d.endsWith(")Lnet/minecraft/world/InteractionResult;")) pass(m);
            else if (m.name.equals("m_233721_") && d.endsWith(")Lnet/minecraft/world/InteractionResult;")) pass(m);
        }
        return write(cn);
    }

    static void stub(MethodNode m, int op, int ret) {
        m.instructions.clear();
        if (op >= 0) m.instructions.add(new InsnNode(op));
        m.instructions.add(new InsnNode(ret));
        m.tryCatchBlocks.clear(); m.localVariables = null;
        System.out.println("[patch] GameMode " + m.name + " -> stub");
    }
    static void pass(MethodNode m) {
        m.instructions.clear();
        m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, "net/minecraft/world/InteractionResult", "PASS", "Lnet/minecraft/world/InteractionResult;"));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.tryCatchBlocks.clear(); m.localVariables = null;
        System.out.println("[patch] GameMode " + m.name + " -> PASS");
    }

    static ClassNode read(byte[] b) {
        ClassNode cn = new ClassNode();
        new ClassReader(b).accept(cn, 0);
        return cn;
    }
    static byte[] write(ClassNode cn) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override protected String getCommonSuperClass(String a, String b) {
                return "java/lang/Object";
            }
        };
        cn.accept(cw);
        return cw.toByteArray();
    }
}
