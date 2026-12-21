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
        var probe=Identifier.parse("qfx:snapshot/abc");
        assertEquals(folder.resolve("qfx/snapshot/abc+def.zip"),HostFiles.destination(folder,probe,"def",true));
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
        var path=Path.of("build/qfx.zip");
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
        assertTrue(names.containsAll(List.of("assets/qfx/font/vesper.json","assets/qfx/sounds/vesper/act1.ogg","licenses/cinzel-OFL.txt")));
        assertFalse(names.contains("pack.mcmeta"));
        assertFalse(names.contains("qfx-rigs.json"));
    }

    @Test void failedAssetStopsGeneration()throws Exception{
        try(var in=Files.newInputStream(Path.of("build/qfx.zip"))){
            assertThrows(IOException.class,()->Packs.merge(in,(name,bytes)->false));
        }
        assertThrows(IOException.class,()->Packs.merge(InputStream.nullInputStream(),(name,bytes)->true));
    }
}
