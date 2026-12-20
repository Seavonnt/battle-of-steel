import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*; import java.util.zip.*; import java.io.*;
public class PatchClientTick {
 public static void main(String[] a) throws Exception {
  Path src=Path.of(a[0]), dst=Path.of(a[1]);
  try(ZipInputStream zi=new ZipInputStream(Files.newInputStream(src)); ZipOutputStream zo=new ZipOutputStream(Files.newOutputStream(dst))){
   ZipEntry e; byte[] buf=new byte[65536];
   while((e=zi.getNextEntry())!=null){ ByteArrayOutputStream bo=new ByteArrayOutputStream(); int n; while((n=zi.read(buf))>0)bo.write(buf,0,n); byte[] d=bo.toByteArray();
    if(e.getName().equals("net/minecraft/client/Minecraft.class")) d=patch(d);
    zo.putNextEntry(new ZipEntry(e.getName())); zo.write(d); zo.closeEntry();
   }
  }
 }
 static byte[] patch(byte[] in) throws Exception {
  ClassNode cn=new ClassNode(); new ClassReader(in).accept(cn,0);
  for(MethodNode m:cn.methods){
   if((m.name.equals("m_91398_")||m.name.equals("m_91399_")) && m.desc.equals("()V")){
    boolean has=false; for(AbstractInsnNode i:m.instructions) if(i instanceof MethodInsnNode && ((MethodInsnNode)i).name.equals("clientTick")) has=true;
    if(!has){
     InsnList l=new InsnList();
     l.add(new VarInsnNode(Opcodes.ALOAD,0));
     l.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"steel/client/BattleStarter","clientTick","(Lnet/minecraft/client/Minecraft;)V",false));
     m.instructions.insert(l);
     System.out.println("patched "+m.name);
    }
   }
  }
  ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS); cn.accept(cw); return cw.toByteArray();
 }
}
