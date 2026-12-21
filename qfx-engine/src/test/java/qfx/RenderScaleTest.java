package qfx;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;

class RenderScaleTest {
    @Test void adjacentWordsSurviveScaledTargets() {
        for (int pixels : new int[]{1920, 1009, 1080, 2560, 1440}) {
            for (double scale : new double[]{.5, .75, 1., 1.25}) {
                int source = (int)Math.round(pixels * scale);
                int previous = -1;
                for (int i = 0; i < pixels/2; ++i) {
                    int texel = (int)((2*i+1)*(float)source/pixels);
                    assertTrue(texel>previous && texel<source);
                    assertEquals(i,(int)((texel+.5)*pixels/source/2));
                    previous = texel;
                }
            }
        }
    }

    @Test void packContainsBothSidesOfTheTransport() throws Exception {
        var shaders = new HashMap<String,String>();
        try(var input = new ZipInputStream(getClass().getResourceAsStream("/qfx-engine.zip"))) {
            for(var e=input.getNextEntry();e!=null;e=input.getNextEntry())
                if(e.getName().endsWith(".fsh")||e.getName().endsWith(".vsh"))
                    shaders.put(e.getName(),new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
        assertTrue(shaders.get("assets/minecraft/shaders/core/blit_screen.fsh").contains("ivec3(217,127,42)"));
        for(String key : new String[]{"live","cast"}) {
            String base="assets/qfx/shaders/post/";
            assertTrue(shaders.get(base+key+".vsh").contains("ivec2(2*i,0)"));
            for(String prefix : new String[]{"","optical_"}) {
                String fragment=shaders.get(base+prefix+key+".fsh");
                assertTrue(fragment.contains("z=recoverDepth(ray,z)"));
                assertTrue(fragment.contains("shadeWord(204)!=0x1738ad"));
            }
        }
    }
}
