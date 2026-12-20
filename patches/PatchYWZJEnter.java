import org.objectweb.asm.*; import org.objectweb.asm.tree.*; import java.nio.file.*; import java.util.zip.*; import java.io.*;
public class PatchYWZJEnter {
 public static void main(String[] a) throws Exception {
  Path src=Path.of(a[0]), dst=Path.of(a[1]);
  try(ZipInputStream zi=new ZipInputStream(Files.newInputStream(src)); ZipOutputStream zo=new ZipOutputStream(Files.newOutputStream(dst))){
   ZipEntry e; byte[] buf=new byte[65536];
   while((e=zi.getNextEntry())!=null){ ByteArrayOutputStream bo=new ByteArrayOutputStream(); int n; while((n=zi.read(buf))>0)bo.write(buf,0,n); byte[] d=bo.toByteArray();
    if(e.getName().equals("org/ywzj/vehicle/entity/vehicle/AbstractVehicle.class")) d=patch(d);
    zo.putNextEntry(new ZipEntry(e.getName())); zo.write(d); zo.closeEntry();
   }
  }
 }
 static byte[] patch(byte[] in) throws Exception {
  ClassNode cn=new ClassNode(); new ClassReader(in).accept(cn,0);
  for(MethodNode m:cn.methods){
   if(m.name.equals("m_6096_") && m.desc.equals("(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;")){
    InsnList l=new InsnList();
    l.add(new VarInsnNode(Opcodes.ALOAD,1));
    l.add(new VarInsnNode(Opcodes.ALOAD,0));
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,"net/minecraft/world/entity/player/Player","m_20329_","(Lnet/minecraft/world/entity/Entity;)Z",false));
    l.add(new InsnNode(Opcodes.POP));
    l.add(new VarInsnNode(Opcodes.ALOAD,0));
    l.add(new VarInsnNode(Opcodes.ALOAD,1));
    l.add(new InsnNode(Opcodes.ICONST_0));
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,"org/ywzj/vehicle/entity/vehicle/AbstractVehicle","changeSeat","(Lnet/minecraft/world/entity/LivingEntity;I)Z",false));
    l.add(new InsnNode(Opcodes.POP));
    l.add(new VarInsnNode(Opcodes.ALOAD,0));
    l.add(new VarInsnNode(Opcodes.ALOAD,1));
    l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,"org/ywzj/vehicle/entity/vehicle/AbstractVehicle","onEnterVehicle","(Lnet/minecraft/world/entity/LivingEntity;)V",false));
    l.add(new FieldInsnNode(Opcodes.GETSTATIC,"net/minecraft/world/InteractionResult","SUCCESS","Lnet/minecraft/world/InteractionResult;"));
    l.add(new InsnNode(Opcodes.ARETURN));
    m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables=null;
    m.instructions.add(l); m.maxStack=8; m.maxLocals=3;
    System.out.println("patched YWZJ enter");
   }
  }
  ClassWriter cw=new ClassWriter(ClassWriter.COMPUTE_MAXS); cn.accept(cw); return cw.toByteArray();
 }
}
