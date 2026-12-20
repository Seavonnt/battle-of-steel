import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*; import java.util.zip.*; import java.io.*;
public class PatchNoSave {
 public static void main(String[] a) throws Exception {
  for (int i=0;i<a.length;i+=2){
   Path src=Path.of(a[i]), dst=Path.of(a[i+1]);
   try(ZipInputStream zi=new ZipInputStream(Files.newInputStream(src)); ZipOutputStream zo=new ZipOutputStream(Files.newOutputStream(dst))){
    ZipEntry e; byte[] buf=new byte[65536];
    while((e=zi.getNextEntry())!=null){ ByteArrayOutputStream bo=new ByteArrayOutputStream(); int n; while((n=zi.read(buf))>0)bo.write(buf,0,n); byte[] d=bo.toByteArray();
     if(e.getName().equals("net/minecraft/server/MinecraftServer.class")) d=patch(d);
     zo.putNextEntry(new ZipEntry(e.getName())); zo.write(d); zo.closeEntry();
    }
   }
  }
 }
 static byte[] patch(byte[] in) throws Exception {
  ClassNode cn=new ClassNode(); new ClassReader(in).accept(cn,0);
  for(MethodNode m:cn.methods){
   if(m.name.equals("m_129885_") && m.desc.equals("(ZZZ)Z")){
    InsnList l=new InsnList(); l.add(new InsnNode(Opcodes.ICONST_0)); l.add(new InsnNode(Opcodes.IRETURN));
    m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables=null;
    m.instructions.add(l); m.maxStack=1; m.maxLocals=4;
    System.out.println("patched no-save");
   }
  }
  ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS); cn.accept(cw); return cw.toByteArray();
 }
}
