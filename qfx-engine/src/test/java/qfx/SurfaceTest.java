package qfx;

import java.io.IOException;
import java.util.*;
import java.util.zip.ZipOutputStream;
import java.util.zip.ZipEntry;
import java.io.ByteArrayOutputStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class SurfaceTest {
    @Test void allWaterCellsAreAddressableAndThePacketOwnsItsContents() {
        int[] mask = new int[24];
        int header = (90 << 16) | (12 << 8) | 24;
        for (int column=0; column<24; column++) {
            for (int row=0; row<24; row++) mask[row]=1 << ((column+row)%24);
            var colors=LiveSurface.encode(header, mask);
            Arrays.fill(mask,0);
            assertEquals(25, colors.size());
            assertEquals(header, colors.getFirst());
            for (int row=0; row<24; row++) {
                int rgb=colors.get(row+1);
                int red=(rgb>>16)&255, green=(rgb>>8)&255, blue=rgb&255;
                assertEquals(1 << ((column+row)%24), blue+(green<<8)+(red<<16));
            }
        }
        Arrays.fill(mask,-1);
        assertEquals(0xffffff,LiveSurface.encode(header,mask).getLast());
        assertThrows(IllegalArgumentException.class,()->LiveSurface.encode(header,new int[23]));
    }

    @Test void heroAndAllImportedClipsHaveUniqueLightSpaceSlots() throws IOException {
        RigCatalog catalog=new RigCatalog();
        try (var input=getClass().getResourceAsStream("/qfx-engine.zip")) {
            assertNotNull(input);
            catalog.load(input.readAllBytes());
        }
        assertEquals(1536,catalog.find("solstice","flare").triangles());
        assertEquals(4000,catalog.find("helix","reach").millis());
        var keys=new HashSet<>(catalog.names());
        keys.add("warden");
        var ids=new HashSet<Integer>();
        for(String key:keys) {
            int id=catalog.shadowId(key);
            assertTrue(id>=0 && id<255 && ids.add(id),key);
        }
        assertEquals(255,catalog.shadowId("unknown"));
    }

    @Test void missingDepthTableRejectsReloadWithoutDiscardingTheLastGoodClips() throws IOException {
        var catalog=new RigCatalog();
        try (var input=getClass().getResourceAsStream("/qfx-engine.zip")) {
            assertNotNull(input);
            catalog.load(input.readAllBytes());
        }
        var original=catalog.find("helix","reach");
        var out=new ByteArrayOutputStream();
        try(var zip=new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("qfx-rigs.json"));
            zip.write("{}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        assertThrows(IOException.class,()->catalog.load(out.toByteArray()));
        assertSame(original,catalog.find("helix","reach"));
    }
}
