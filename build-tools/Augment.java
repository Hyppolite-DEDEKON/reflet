import java.io.*; import java.util.*; import java.util.zip.*; import org.objectweb.asm.*;
/** Ajoute à android.jar (API 23) les signatures publiques plus récentes utilisées par l'app. Sert à la compilation seulement. */
public class Augment {
  static final String[][] ADD = {
    {"android/app/Service","startForeground","(ILandroid/app/Notification;I)V","f"},
    {"android/content/ContextWrapper","startForegroundService","(Landroid/content/Intent;)Landroid/content/ComponentName;",""},
    {"android/app/Activity","getOnBackInvokedDispatcher","()Landroid/window/OnBackInvokedDispatcher;",""},
    {"android/app/NotificationManager","createNotificationChannel","(Landroid/app/NotificationChannel;)V",""},
    {"android/app/Notification$Builder","<init>","(Landroid/content/Context;Ljava/lang/String;)V",""},
    {"android/app/Notification$Builder","setTimeoutAfter","(J)Landroid/app/Notification$Builder;",""},
    {"android/widget/TextView","setAutoSizeTextTypeUniformWithConfiguration","(IIII)V",""},
    {"android/view/View","setAccessibilityHeading","(Z)V",""},
    {"android/media/AudioRecord$Builder","setAudioPlaybackCaptureConfig","(Landroid/media/AudioPlaybackCaptureConfiguration;)Landroid/media/AudioRecord$Builder;",""},
    {"android/media/projection/MediaProjectionManager","createScreenCaptureIntent","(Landroid/media/projection/MediaProjectionConfig;)Landroid/content/Intent;",""}};
  static final Object[][] CONST = {{"android/app/NotificationManager","IMPORTANCE_LOW",2},{"android/app/NotificationManager","IMPORTANCE_HIGH",4},{"android/view/View","SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR",16}};
  public static void main(String[] a) throws Exception {
    ZipInputStream in = new ZipInputStream(new FileInputStream(a[0])); ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1])); ZipEntry e;
    while ((e = in.getNextEntry()) != null) { if (!e.getName().endsWith(".class")) continue; byte[] d = in.readAllBytes(); final String n = e.getName().replace(".class","");
      boolean hit=false; for (String[] m : ADD) hit |= m[0].equals(n); for (Object[] m : CONST) hit |= m[0].equals(n);
      if (hit) { ClassWriter w = new ClassWriter(0); new ClassReader(d).accept(new ClassVisitor(Opcodes.ASM9, w) { public void visitEnd() {
        for (Object[] m : CONST) if (m[0].equals(n)) super.visitField(25,(String)m[1],"I",null,m[2]);
        for (String[] m : ADD) if (m[0].equals(n)) { MethodVisitor v = super.visitMethod(1 | (m[3].equals("f") ? 16 : 0), m[1], m[2], null, null); v.visitCode(); v.visitInsn(Opcodes.ACONST_NULL); v.visitInsn(Opcodes.ATHROW); v.visitMaxs(1, 8); v.visitEnd(); }
        super.visitEnd(); } }, 0); d = w.toByteArray(); }
      out.putNextEntry(new ZipEntry(e.getName())); out.write(d); }
    out.close(); } }
