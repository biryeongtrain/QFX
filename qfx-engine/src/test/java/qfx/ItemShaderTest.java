package qfx;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;

class ItemShaderTest {
    @Test void usesTheInstalledHudAndOnlyOneWorldDispatcher()throws Exception{
        String hud="#include <minecraft:displayhud.glsl>\nvoid main() { bool h=displayhud_is_hud(Position); }";
        assertFalse(ItemShader.displayHud("void main() {}"));
        try(var zip=new ZipInputStream(getClass().getResourceAsStream("/qfx-engine.zip"))){
            for(var e=zip.getNextEntry();e!=null;e=zip.getNextEntry()){
                if(!e.getName().equals(ItemShader.VERTEX))continue;
                byte[] shader=zip.readAllBytes();
                String merged=new String(ItemShader.combine(hud,shader),UTF_8);
                assertTrue(merged.contains("void qfxHostItem() { bool h="));
                assertEquals(1,merged.split("void main\\(\\)",-1).length-1);
                assertTrue(merged.contains("if (!displayhud_is_hud(Position)) qVertex();"));
                assertThrows(IllegalArgumentException.class,()->ItemShader.combine(merged,shader));
                assertThrows(IllegalArgumentException.class,()->ItemShader.combine(hud,new byte[0]));
                return;
            }
        }
        fail("missing vertex shader");
    }
}
