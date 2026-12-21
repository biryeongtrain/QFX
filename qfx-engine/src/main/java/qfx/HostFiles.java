package qfx;

import eu.pb4.polymer.autohost.api.AutoHostUtils;
import eu.pb4.polymer.autohost.api.ResourcePackDataProvider;
import eu.pb4.polymer.autohost.impl.AutoHost;
import eu.pb4.polymer.autohost.impl.providers.ExternalProvider;
import eu.pb4.polymer.resourcepack.api.OutputGenerator;
import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import net.minecraft.resources.Identifier;

/** Polymer 0.18 external uses an address prefix and appends the hosted file key.
 * Stage the generated files in the corresponding web root. Never set the provider,
 * manufacture a download URL or start a web server. */
final class HostFiles {
    private static boolean external(){
        return ResourcePackDataProvider.getActive() instanceof ExternalProvider;
    }
    static Path destination(Path root,Identifier key,String sha1,boolean hashed){
        return root.resolve(AutoHostUtils.getPathFromId(key)+"+"+(hashed?sha1:"pack")+".zip");
    }
    private static Path destination(Identifier key,String sha1){
        Path root=Path.of(System.getProperty("qfx.polymerExportDir","polymer/qfx-export"));
        return destination(root,key,sha1,AutoHost.config.includeHashInName);
    }
    static void publish(Path target,InputStream input)throws IOException{
        Files.createDirectories(target.getParent());
        Path tmp=target.resolveSibling("."+UUID.randomUUID()+".tmp");
        try{
            Files.copy(input,tmp);
            try{Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException ex){Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(tmp);}
    }
    static void exportMain(OutputGenerator.Result result){
        if(!external())return;
        var target=destination(AutoHostUtils.DEFAULT_PACK_ID,result.hash());
        try(var input=Files.newInputStream(result.path())){
            publish(target,input);
            Qfx.LOG.info("QFX Polymer external export {}",target);
        }catch(IOException ex){throw new UncheckedIOException("Cannot export Polymer pack to "+target,ex);}
    }
    record Snapshot(Identifier key,Path path,boolean external){
        void register(){
            if(!external)AutoHostUtils.registerHostedFile(key,path);
        }
        void remove(){
            // Polymer 0.18 has no public counterpart to registerHostedFile.
            if(!external)AutoHost.FILES.remove(AutoHostUtils.getPathFromId(key),path);
            delete();
        }
        void delete(){
            try{Files.deleteIfExists(path);}catch(IOException e){Qfx.LOG.warn("Failed to remove temporary reflection",e);}
        }
    }
    static Snapshot stage(byte[] bytes,String sha1)throws IOException{
        var key=Identifier.fromNamespaceAndPath("qfx","snapshot/"+UUID.randomUUID());
        boolean external=external();
        var path=external?destination(key,sha1):Path.of(System.getProperty("java.io.tmpdir"),"qfx-"+UUID.randomUUID()+".zip");
        publish(path,new ByteArrayInputStream(bytes));
        return new Snapshot(key,path,external);
    }
}
