package tv.moonga.characters;

import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Recognises credential initialisation by behaviour, without executing client bytecode. */
final class ClientBindings {
  static String[] discover(byte[] bytes) { return discover(bytes, name->null); }
  static String[] discover(byte[] bytes,java.util.function.Function<String,byte[]> classes) {
    ClassNode c=new ClassNode();
    new ClassReader(bytes).accept(c,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
    String[] keys={"JX_SESSION_ID","JX_CHARACTER_ID","JX_ACCESS_TOKEN","JX_REFRESH_TOKEN"};
    String[] names=new String[7];
    // The client can move authentication out of Applet.init into a startup helper.
    // Inspect only complete credential initialisers; duplicate obfuscation copies must agree.
    List<AbstractInsnNode> code=new ArrayList<>();
    for(MethodNode method:c.methods) {
      List<AbstractInsnNode> body=instructions(method);
      boolean complete=true;
      for(String key:keys) if(body.stream().noneMatch(n->literal(n,key)))complete=false;
      if(body.stream().noneMatch(n->literal(n,"JX_DISPLAY_NAME")))complete=false;
      if(complete)code.addAll(body);
    }
    for(int k=0;k<keys.length;k++) {
      Set<String> found=new HashSet<>();
      for(int i=0;i<code.size();i++) if(literal(code.get(i),keys[k])&&i+2<code.size()) {
        AbstractInsnNode read=code.get(i+1),write=code.get(i+2);
        if(read instanceof MethodInsnNode && write instanceof MethodInsnNode) {
          MethodInsnNode r=(MethodInsnNode)read,w=(MethodInsnNode)write;
          if(r.getOpcode()==Opcodes.INVOKESTATIC&&r.desc.equals("(Ljava/lang/String;)Ljava/lang/String;")
              &&w.getOpcode()==Opcodes.INVOKESTATIC&&w.owner.equals(c.name)&&w.desc.equals("(Ljava/lang/String;)V")) {
            MethodNode method=unique(c.methods.stream().filter(m->m.name.equals(w.name)&&m.desc.equals(w.desc)).toArray(MethodNode[]::new));
            if(simpleSetter(method))found.add(w.name);
          }
        }
      }
      names[k]=one(found);
    }
    Set<String> displays=new HashSet<>();
    for(int i=0;i<code.size();i++) if(literal(code.get(i),"JX_DISPLAY_NAME")) {
      for(int j=i+1;j<Math.min(code.size(),i+12);j++) {
        AbstractInsnNode n=code.get(j);
        if(n instanceof LdcInsnNode&&((LdcInsnNode)n).cst instanceof String&&((String)((LdcInsnNode)n).cst).startsWith("JX_"))break;
        if(n instanceof FieldInsnNode&&n.getOpcode()==Opcodes.PUTSTATIC) {
          FieldInsnNode field=(FieldInsnNode)n;
          if(field.desc.equals("Ljava/lang/String;"))displays.add(field.owner+"#"+field.name);
          break;
        }
        if(n instanceof MethodInsnNode&&j>i+1){
          MethodInsnNode call=(MethodInsnNode)n;
          if(call.getOpcode()==Opcodes.INVOKESTATIC&&call.desc.startsWith("(Ljava/lang/String;")&&call.desc.endsWith(")V")){
            byte[] helper=classes.apply(call.owner);if(helper==null)break;
            ClassNode owner=new ClassNode();new ClassReader(helper).accept(owner,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
            MethodNode method=unique(owner.methods.stream().filter(m->m.name.equals(call.name)&&m.desc.equals(call.desc)).toArray(MethodNode[]::new));
            Set<String> writes=new HashSet<>();boolean readsName=false;
            for(AbstractInsnNode instruction:instructions(method)){
              if(instruction instanceof VarInsnNode&&instruction.getOpcode()==Opcodes.ALOAD&&((VarInsnNode)instruction).var==0)readsName=true;
              if(instruction instanceof FieldInsnNode&&instruction.getOpcode()==Opcodes.PUTSTATIC){FieldInsnNode field=(FieldInsnNode)instruction;if(field.desc.equals("Ljava/lang/String;"))writes.add(field.owner+"#"+field.name);}
            }
            if(readsName&&writes.size()==1)displays.add(one(writes));
            break;
          }
        }
      }
    }
    String[] display=one(displays).split("#");names[5]=display[0].replace('/','.');names[6]=display[1];
    Set<String> properties=new HashSet<>();
    for(MethodNode m:c.methods) if(m.desc.equals("(Ljava/util/Properties;)V")&&simpleSetter(m))properties.add(m.name);
    names[4]=one(properties);
    if(new HashSet<>(Arrays.asList(names).subList(0,5)).size()!=5)throw new IllegalStateException("Ambiguous credential bindings");
    return names;
  }
  private static boolean simpleSetter(MethodNode m) {
    if((m.access&Opcodes.ACC_STATIC)==0 || !m.tryCatchBlocks.isEmpty())return false;
    List<AbstractInsnNode> code=instructions(m);
    if(code.size()<3||code.size()>8||code.get(code.size()-1).getOpcode()!=Opcodes.RETURN)return false;
    int writes=0,arguments=0;
    for(AbstractInsnNode n:code) {
      int op=n.getOpcode();
      if(op==Opcodes.ALOAD&&((VarInsnNode)n).var==0)arguments++;
      else if(op==Opcodes.PUTSTATIC||op==Opcodes.AASTORE)writes++;
      else if(op!=Opcodes.LDC&&op!=Opcodes.GETSTATIC&&op!=Opcodes.ICONST_0&&op!=Opcodes.RETURN)return false;
    }
    return writes==1&&arguments==1;
  }
  private static boolean literal(AbstractInsnNode n,String value) { return n instanceof LdcInsnNode&&value.equals(((LdcInsnNode)n).cst); }
  private static List<AbstractInsnNode> instructions(MethodNode m) {
    List<AbstractInsnNode> list=new ArrayList<>();for(AbstractInsnNode n:m.instructions)if(n.getOpcode()>=0)list.add(n);return list;
  }
  private static MethodNode unique(MethodNode[] values) { if(values.length!=1)throw new IllegalStateException("Unsupported client initialisation");return values[0]; }
  private static String one(Set<String> values) { if(values.size()!=1)throw new IllegalStateException("Cannot unambiguously recognise client credentials");return values.iterator().next(); }
}
