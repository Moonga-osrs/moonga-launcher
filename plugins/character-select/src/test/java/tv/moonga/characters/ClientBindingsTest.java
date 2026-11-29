package tv.moonga.characters;

import static org.junit.Assert.*;
import org.junit.Test;
import org.objectweb.asm.*;

public class ClientBindingsTest {
  @Test public void recognisesLegacyInitAndMovedStartupHelper() {
    String[] expected={"session","character","access","refresh","properties","client","display"};
    assertArrayEquals(expected,ClientBindings.discover(client("init",false,false)));
    assertArrayEquals(expected,ClientBindings.discover(client("startup",true,false)));
  }

  @Test(expected=IllegalStateException.class)
  public void rejectsConflictingInitialisers() {
    ClientBindings.discover(client("startup",true,true));
  }

  @Test(expected=IllegalStateException.class)
  public void rejectsMissingInitialisers() {
    ClassWriter c=base();
    method(c,"init","()V").visitInsn(Opcodes.RETURN);
    c.visitEnd();
    ClientBindings.discover(c.toByteArray());
  }

  private static ClassWriter base() {
    ClassWriter c=new ClassWriter(0);
    c.visit(Opcodes.V11,Opcodes.ACC_PUBLIC,"client",null,"java/lang/Object",null);
    return c;
  }
  private static MethodVisitor method(ClassWriter c,String name,String desc) {
    MethodVisitor m=c.visitMethod(Opcodes.ACC_PUBLIC|Opcodes.ACC_STATIC,name,desc,null,null);
    m.visitCode();return m;
  }
  private static void finish(MethodVisitor m) {
    m.visitInsn(Opcodes.RETURN);m.visitMaxs(4,2);m.visitEnd();
  }
  private static byte[] client(String initialiser,boolean duplicate,boolean conflict) {
    ClassWriter c=base();
    for(String name:new String[]{"session","character","access","refresh","other","properties"}) {
      String type=name.equals("properties")?"Ljava/util/Properties;":"Ljava/lang/String;";
      MethodVisitor m=method(c,name,"("+type+")V");
      m.visitVarInsn(Opcodes.ALOAD,0);
      m.visitFieldInsn(Opcodes.PUTSTATIC,"client",name+"Value",type);finish(m);
    }
    initialise(c,initialiser,"session");
    if(duplicate)initialise(c,"copy",conflict?"other":"session");
    // A partial reference elsewhere must not become a credential binding.
    MethodVisitor decoy=method(c,"decoy","()V");
    decoy.visitLdcInsn("JX_SESSION_ID");
    decoy.visitMethodInsn(Opcodes.INVOKESTATIC,"java/lang/System","getenv","(Ljava/lang/String;)Ljava/lang/String;",false);
    decoy.visitMethodInsn(Opcodes.INVOKESTATIC,"client","other","(Ljava/lang/String;)V",false);
    finish(decoy);
    c.visitEnd();return c.toByteArray();
  }
  private static void initialise(ClassWriter c,String name,String session) {
    MethodVisitor m=method(c,name,"()V");
    String[] keys={"SESSION_ID","CHARACTER_ID","ACCESS_TOKEN","REFRESH_TOKEN","DISPLAY_NAME"};
    String[] setters={session,"character","access","refresh"};
    for(int i=0;i<keys.length;i++) {
      m.visitLdcInsn("JX_"+keys[i]);
      m.visitMethodInsn(Opcodes.INVOKESTATIC,"java/lang/System","getenv","(Ljava/lang/String;)Ljava/lang/String;",false);
      if(i<4)m.visitMethodInsn(Opcodes.INVOKESTATIC,"client",setters[i],"(Ljava/lang/String;)V",false);
      else m.visitFieldInsn(Opcodes.PUTSTATIC,"client","display","Ljava/lang/String;");
    }
    finish(m);
  }
}
