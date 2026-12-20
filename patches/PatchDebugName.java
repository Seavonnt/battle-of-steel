import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*; import java.util.zip.*; import java.io.*;
public class PatchDebugName {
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
  for(MethodNode m:cn.methods) for(AbstractInsnNode ins=m.instructions.getFirst();ins!=null;ins=ins.getNext()){
   if(ins instanceof LdcInsnNode ldc && "Minecraft ".equals(ldc.cst)){ldc.cst="Battle of Steel (Beta version) ";System.out.println("patched debug name");}
  }
  ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS);cn.accept(cw);return cw.toByteArray();}
}
