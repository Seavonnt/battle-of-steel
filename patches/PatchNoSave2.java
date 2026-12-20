import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*; import java.util.zip.*; import java.io.*;
public class PatchNoSave2 {
 public static void main(String[] a) throws Exception {
  for(int i=0;i<a.length;i+=2){Path src=Path.of(a[i]),dst=Path.of(a[i+1]);
   try(ZipInputStream zi=new ZipInputStream(Files.newInputStream(src));ZipOutputStream zo=new ZipOutputStream(Files.newOutputStream(dst))){
    ZipEntry e;byte[] buf=new byte[65536];
    while((e=zi.getNextEntry())!=null){ByteArrayOutputStream bo=new ByteArrayOutputStream();int n;while((n=zi.read(buf))>0)bo.write(buf,0,n);byte[] d=bo.toByteArray();
     if(e.getName().equals("net/minecraft/server/level/ServerLevel.class"))d=patch(d);
     zo.putNextEntry(new ZipEntry(e.getName()));zo.write(d);zo.closeEntry();}
   }
  }
 }
 static byte[] patch(byte[] in)throws Exception{ClassNode cn=new ClassNode();new ClassReader(in).accept(cn,0);
  for(MethodNode m:cn.methods){if(m.name.equals("m_8643_")&&m.desc.equals("(Lnet/minecraft/server/level/ChunkProgressListener;ZZ)V")){
   m.instructions.clear();m.tryCatchBlocks.clear();m.localVariables=null;m.instructions.add(new InsnNode(Opcodes.RETURN));m.maxStack=0;m.maxLocals=4;System.out.println("patched level save");}}
  ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS);cn.accept(cw);return cw.toByteArray();}
}
