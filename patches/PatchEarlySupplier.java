import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*; import java.util.zip.*; import java.io.*;
public class PatchEarlySupplier {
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
   for(AbstractInsnNode ins=m.instructions.getFirst();ins!=null;ins=ins.getNext()){
    if(ins instanceof MethodInsnNode mi && mi.name.equals("glfwSetWindowTitle")){
     AbstractInsnNode p=ins.getPrevious();
     while(p!=null && !(p instanceof MethodInsnNode)) p=p.getPrevious();
     if(p instanceof MethodInsnNode getter && getter.name.equals("get")){
      AbstractInsnNode al=getter.getPrevious();
      if(al!=null && al.getOpcode()==Opcodes.ALOAD){
       m.instructions.set(al,new LdcInsnNode("Battle of Steel (Beta version)"));
       m.instructions.set(getter,new InsnNode(Opcodes.NOP));
       System.out.println("replaced supplier title");
      }
     }
     break;
    }
   }
  }}
  ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS);cn.accept(cw);return cw.toByteArray();}
}
