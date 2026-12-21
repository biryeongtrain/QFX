package qfx;

import net.minecraft.resources.Identifier;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PolymerHostTest {
    @Test void externalFilenamesMatchPolymer(@TempDir Path folder)throws Exception{
        var id=Identifier.parse("polymer:resources");
        assertEquals(folder.resolve("polymer/resources+abc.zip"),HostFiles.destination(folder,id,"abc",true));
        assertEquals(folder.resolve("polymer/resources+pack.zip"),HostFiles.destination(folder,id,"abc",false));
    }
    @Test void exportReplacesOnlyPack(@TempDir Path folder)throws Exception{
        var config=folder.resolve("auto-host.json");
        Files.writeString(config,"unchanged");
        var dest=folder.resolve("polymer/resources+pack.zip");
        for(String payload:List.of("first","next")){
            HostFiles.publish(dest,new ByteArrayInputStream(payload.getBytes()));
            assertEquals(payload,Files.readString(dest));
            assertEquals("unchanged",Files.readString(config));
        }
    }
    @Test void contributeEveryAssetAndLicenseButNoPrivateIndexes()throws Exception{
        var path=Path.of("build/qfx-engine.zip");
        var names=new HashSet<String>();
        try(var archive=new ZipFile(path.toFile());var in=Files.newInputStream(path)){
            int total=Packs.merge(in,(name,bytes)->{
                assertTrue(names.add(name));
                assertTrue(name.startsWith("assets/")||name.startsWith("licenses/"));
                try(var entry=archive.getInputStream(archive.getEntry(name))){
                    assertArrayEquals(entry.readAllBytes(),bytes,name);
                }catch(IOException ex){throw new UncheckedIOException(ex);}
                return true;
            });
            assertEquals(archive.stream().filter(e->e.getName().startsWith("assets/")||e.getName().startsWith("licenses/")).count(),total);
        }
        assertTrue(names.containsAll(List.of("assets/qfx/post_effect/optical_live.json","assets/qfx/items/wave.json","licenses/chroma-MIT.txt")));
        assertFalse(names.contains("pack.mcmeta"));
        assertFalse(names.contains("qfx-rigs.json"));
    }

    @Test void failedAssetStopsGeneration()throws Exception{
        try(var in=Files.newInputStream(Path.of("build/qfx-engine.zip"))){
            assertThrows(IOException.class,()->Packs.merge(in,(name,bytes)->false));
        }
        assertThrows(IOException.class,()->Packs.merge(InputStream.nullInputStream(),(name,bytes)->true));
    }
    @Test void bothRigFormatsAreRegistered()throws Exception{
        var catalog=new RigCatalog();
        try(var in=getClass().getResourceAsStream("/qfx-engine.zip")){catalog.load(in.readAllBytes());}
        assertNull(catalog.find("missing","bad"));
        assertEquals(9,catalog.find("aster","hover").bones());
        assertEquals(3000,catalog.find("aster","surge").millis());
        assertEquals(5,catalog.find("orbit","turn").bones());
    }
}
