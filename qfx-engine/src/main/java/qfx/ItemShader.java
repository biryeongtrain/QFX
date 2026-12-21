package qfx;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Preserve DisplayHud's own interface, projection and pointer math in the combined pack. */
final class ItemShader {
    static final String VERTEX="assets/minecraft/shaders/core/item.vsh";
    static final String FRAGMENT="assets/minecraft/shaders/core/item.fsh";
    private static final String ENTRY="void main()";
    private ItemShader(){}

    static boolean displayHud(String host){
        return host.contains("#include <minecraft:displayhud.glsl>")&&host.contains("displayhud_is_hud(Position)");
    }

    static byte[] combine(String host,byte[] qfx){
        if(!displayHud(host)||!host.contains(ENTRY)||host.indexOf(ENTRY)!=host.lastIndexOf(ENTRY)
                ||host.contains("void qVertex(")||host.contains("uniform sampler2D Sampler0;"))
            throw new IllegalArgumentException("Unsupported DisplayHud item shader layout");
        String src=new String(qfx,UTF_8);
        String vertex=section(src,"VERTEX");
        String dispatch=section(src,"DISPATCH").replace("qVertex();","if (!displayhud_is_hud(Position)) qVertex();");
        // Host varyings retain their explicit locations. Only QFX adds locations 7 to 15.
        return (host.replace(ENTRY,"void qfxHostItem()")+"\n"+vertex+
                "\nvoid main() {\n    qfxHostItem();\n    qMode=0;\n"+dispatch+"\n}\n").getBytes(UTF_8);
    }

    private static String section(String src,String section){
        String start="// QFX_"+section+"_BEGIN",end="// QFX_"+section+"_END";
        int a=src.indexOf(start),b=src.indexOf(end);
        if(a<0||b<=a)throw new IllegalArgumentException("Rebake with the matching QFX tools: "+section);
        return src.substring(a+start.length(),b);
    }
}
