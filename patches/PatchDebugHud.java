import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*; import java.util.zip.*; import java.io.*;
public class PatchDebugHud {
 public static void main(String[] a) throws Exception {
  Path src=Path.of(a[0]),dst=Path.of(a[1]);
  try(ZipInputStream zi=new ZipInputStream(Files.newInputStream(src));ZipOutputStream zo=new ZipOutputStream(Files.newOutputStream(dst))){
   ZipEntry e;byte[] buf=new byte[65536];
   while((e=zi.getNextEntry())!=null){ByteArrayOutputStream bo=new ByteArrayOutputStream();int n;while((n=zi.read(buf))>0)bo.write(buf,0,n);byte[] d=bo.toByteArray();
    if(e.getName().equals("net/minecraft/client/gui/components/DebugScreenOverlay.class"))d=patch(d);
    zo.putNextEntry(new ZipEntry(e.getName()));zo.write(d);zo.closeEntry();}
  }
 }
 static byte[] patch(byte[] in)throws Exception{ClassNode cn=new ClassNode();new ClassReader(in).accept(cn,0);
  for(MethodNode m:cn.methods){if(m.name.equals("m_94056_")&&m.desc.equals("(Lnet/minecraft/client/gui/GuiGraphics;)V")){
   m.instructions.clear();m.tryCatchBlocks.clear();m.localVariables=null;
   m.instructions.add(new VarInsnNode(Opcodes.ALOAD,1));
   m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"steel/client/DebugHud","render","(Lnet/minecraft/client/gui/GuiGraphics;)V",false));
   m.instructions.add(new InsnNode(Opcodes.RETURN));m.maxStack=1;m.maxLocals=2;System.out.println("patched debug hud");
  }}
  ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS);cn.accept(cw);return cw.toByteArray();}
}
