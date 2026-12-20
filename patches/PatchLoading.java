import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*; import java.util.zip.*; import java.io.*;
public class PatchLoading {
 public static void main(String[] a) throws Exception {
  Path src=Path.of(a[0]), dst=Path.of(a[1]);
  try(ZipInputStream zi=new ZipInputStream(Files.newInputStream(src)); ZipOutputStream zo=new ZipOutputStream(Files.newOutputStream(dst))){
   ZipEntry e; byte[] buf=new byte[65536];
   while((e=zi.getNextEntry())!=null){ ByteArrayOutputStream bo=new ByteArrayOutputStream(); int n; while((n=zi.read(buf))>0)bo.write(buf,0,n); byte[] d=bo.toByteArray();
    if(e.getName().equals("net/minecraft/client/gui/screens/LoadingOverlay.class")) d=patch(d);
    zo.putNextEntry(new ZipEntry(e.getName())); zo.write(d); zo.closeEntry();
   }
  }
 }
 static byte[] patch(byte[] in) throws Exception {
  ClassNode cn=new ClassNode(); new ClassReader(in).accept(cn,0);
  for(MethodNode m:cn.methods){
   if(m.name.equals("m_96182_") && m.desc.equals("(Lnet/minecraft/client/gui/GuiGraphics;IIIIF)V")){
    InsnList l=new InsnList();
    // w = gg.width(); h = gg.height()
    l.add(new VarInsnNode(Opcodes.ALOAD,1));
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,"net/minecraft/client/gui/GuiGraphics","m_280182_","()I",false));
    l.add(new VarInsnNode(Opcodes.ISTORE,7));
    l.add(new VarInsnNode(Opcodes.ALOAD,1));
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,"net/minecraft/client/gui/GuiGraphics","m_280206_","()I",false));
    l.add(new VarInsnNode(Opcodes.ISTORE,8));
    // gray background
    l.add(new VarInsnNode(Opcodes.ALOAD,1));
    l.add(new InsnNode(Opcodes.ICONST_0));
    l.add(new InsnNode(Opcodes.ICONST_0));
    l.add(new VarInsnNode(Opcodes.ILOAD,7));
    l.add(new VarInsnNode(Opcodes.ILOAD,8));
    l.add(new LdcInsnNode(0xFF808080));
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,"net/minecraft/client/gui/GuiGraphics","m_280509_","(IIIII)V",false));
    // bar geometry
    l.add(new VarInsnNode(Opcodes.ILOAD,7));
    l.add(new InsnNode(Opcodes.ICONST_3));
    l.add(new InsnNode(Opcodes.IDIV));
    l.add(new VarInsnNode(Opcodes.ISTORE,9)); // bw
    l.add(new VarInsnNode(Opcodes.ILOAD,7));
    l.add(new VarInsnNode(Opcodes.ILOAD,9));
    l.add(new InsnNode(Opcodes.ISUB));
    l.add(new InsnNode(Opcodes.ICONST_2));
    l.add(new InsnNode(Opcodes.IDIV));
    l.add(new VarInsnNode(Opcodes.ISTORE,10)); // bx
    l.add(new VarInsnNode(Opcodes.ILOAD,8));
    l.add(new InsnNode(Opcodes.ICONST_2));
    l.add(new InsnNode(Opcodes.IDIV));
    l.add(new IntInsnNode(Opcodes.BIPUSH, 6));
    l.add(new InsnNode(Opcodes.ISUB));
    l.add(new VarInsnNode(Opcodes.ISTORE,11)); // by
    // bar bg
    l.add(new VarInsnNode(Opcodes.ALOAD,1));
    l.add(new VarInsnNode(Opcodes.ILOAD,10));
    l.add(new VarInsnNode(Opcodes.ILOAD,11));
    l.add(new VarInsnNode(Opcodes.ILOAD,10));
    l.add(new VarInsnNode(Opcodes.ILOAD,9));
    l.add(new InsnNode(Opcodes.IADD));
    l.add(new VarInsnNode(Opcodes.ILOAD,11));
    l.add(new IntInsnNode(Opcodes.BIPUSH, 12));
    l.add(new InsnNode(Opcodes.IADD));
    l.add(new LdcInsnNode(0xFF303030));
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,"net/minecraft/client/gui/GuiGraphics","m_280509_","(IIIII)V",false));
    // fill width = bw * (1 - p)
    l.add(new VarInsnNode(Opcodes.ILOAD,9));
    l.add(new InsnNode(Opcodes.I2F));
    l.add(new InsnNode(Opcodes.FCONST_1));
    l.add(new VarInsnNode(Opcodes.FLOAD,6));
    l.add(new InsnNode(Opcodes.FSUB));
    l.add(new InsnNode(Opcodes.FMUL));
    l.add(new InsnNode(Opcodes.F2I));
    l.add(new VarInsnNode(Opcodes.ISTORE,12));
    l.add(new VarInsnNode(Opcodes.ALOAD,1));
    l.add(new VarInsnNode(Opcodes.ILOAD,10));
    l.add(new VarInsnNode(Opcodes.ILOAD,11));
    l.add(new VarInsnNode(Opcodes.ILOAD,10));
    l.add(new VarInsnNode(Opcodes.ILOAD,12));
    l.add(new InsnNode(Opcodes.IADD));
    l.add(new VarInsnNode(Opcodes.ILOAD,11));
    l.add(new IntInsnNode(Opcodes.BIPUSH, 12));
    l.add(new InsnNode(Opcodes.IADD));
    l.add(new LdcInsnNode(0xFF55CC55));
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,"net/minecraft/client/gui/GuiGraphics","m_280509_","(IIIII)V",false));
    l.add(new InsnNode(Opcodes.RETURN));
    m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables=null;
    m.instructions.add(l); m.maxStack=16; m.maxLocals=16;
    System.out.println("patched loading overlay");
   }
  }
  ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS); cn.accept(cw); return cw.toByteArray();
 }
}
