import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*; import java.util.zip.*; import java.io.*;
public class PatchEarlyReturn {
 public static void main(String[] a) throws Exception {
  Path src=Path.of(a[0]),dst=Path.of(a[1]);
  try(ZipInputStream zi=new ZipInputStream(Files.newInputStream(src));ZipOutputStream zo=new ZipOutputStream(Files.newOutputStream(dst))){
   ZipEntry e;byte[] buf=new byte[65536];
   while((e=zi.getNextEntry())!=null){ByteArrayOutputStream bo=new ByteArrayOutputStream();int n;while((n=zi.read(buf))>0)bo.write(buf,0,n);byte[] d=bo.toByteArray();
    if(e.getName().equals("net/minecraftforge/fml/earlydisplay/DisplayWindow.class"))d=patch(d);
    zo.putNextEntry(new ZipEntry(e.getName()));zo.write(d);zo.closeEntry();}
  }
 }
 static byte[] patch(byte[] in)throws Exception{ClassNode cn=new ClassNode();new ClassReader(in).accept(cn,0);
  for(MethodNode m:cn.methods){if(m.name.equals("setupMinecraftWindow")){
   java.util.List<AbstractInsnNode> rets=new java.util.ArrayList<>();
   for(AbstractInsnNode ins=m.instructions.getFirst();ins!=null;ins=ins.getNext())
    if(ins.getOpcode()==Opcodes.RETURN||ins.getOpcode()==Opcodes.LRETURN||ins.getOpcode()==Opcodes.IRETURN||ins.getOpcode()==Opcodes.ARETURN) rets.add(ins);
   for(AbstractInsnNode r:rets){
    InsnList l=new InsnList();
    l.add(new VarInsnNode(Opcodes.ALOAD,0));
    l.add(new FieldInsnNode(Opcodes.GETFIELD,"net/minecraftforge/fml/earlydisplay/DisplayWindow","window","J"));
    l.add(new LdcInsnNode("Battle of Steel (Beta version)"));
    l.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"org/lwjgl/glfw/GLFW","glfwSetWindowTitle","(JLjava/lang/CharSequence;)V",false));
    m.instructions.insertBefore(r,l);
   }
   System.out.println("patched returns "+rets.size());
  }}
  ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS);cn.accept(cw);return cw.toByteArray();}
}
