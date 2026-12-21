package qfx;

import eu.pb4.polymer.autohost.api.AutoHostUtils;
import net.fabricmc.fabric.api.networking.v1.context.PacketContextProvider;
import eu.pb4.polymer.autohost.api.ResourcePackDataProvider;
import eu.pb4.polymer.resourcepack.api.OutputGenerator;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import eu.pb4.polymer.resourcepack.api.ResourcePackBuilder;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import net.minecraft.network.protocol.common.*;
import net.minecraft.server.level.ServerPlayer;

/** Only Polymer builds and serves the player-facing pack. The embedded archive is
 * immutable input, including server-only indexes which must not enter the download. */
final class Packs implements AutoCloseable {
    final RigCatalog rigs=new RigCatalog();
    // This flag only prevents sending a URL before the server-side export is published.
    private volatile boolean published;
    private static byte[] custom;
    private static InputStream resource() throws IOException{
        String key="/qfx-engine.zip";
        if(custom!=null)return new ByteArrayInputStream(custom);
        InputStream stream=Packs.class.getResourceAsStream(key);
        if(stream==null)throw new FileNotFoundException("QFX archive missing "+key);
        return stream;
    }
    void register(){
        // Freeze an optional locally baked rig set for both the server catalog and Polymer.
        String path=System.getProperty("qfx.enginePack");
        if(path!=null){
            try{
                byte[] bytes=java.nio.file.Files.readAllBytes(java.nio.file.Path.of(path));
                requireShadowAssets(bytes);
                custom=bytes;
            }
            catch(IOException ex){throw new UncheckedIOException("QFX enginePack",ex);}
        }
        // Provider, URL and acceptance policy belong exclusively to Polymer.
        PolymerResourcePackUtils.RESOURCE_PACK_INITIALIZED_EVENT.register(()->published=false);
        AutoHostUtils.RESOURCE_PACKS_READY.register((provider,context)->published);
        PolymerResourcePackUtils.RESOURCE_PACK_AFTER_INITIAL_CREATION_EVENT.register(Packs::contribute);
        PolymerResourcePackUtils.RESOURCE_PACK_FINISHED_EVENT.register(output->{
            if(output instanceof OutputGenerator.Result result){
                HostFiles.exportMain(result);
                published=true;
                Qfx.LOG.info("QFX Polymer AutoHost generated {} sha1={} issues={}",result.path().getFileName(),result.hash(),result.hadIssues());
            }
        });
    }
    // The local authoring archive must agree with the server-side item encoding.
    static void requireShadowAssets(byte[] bytes)throws IOException{
        var missing=new HashSet<>(List.of("assets/qfx/items/shade_grid.json","assets/qfx/items/shade_bodies.json",
            "assets/qfx/items/occlusion/63.json","assets/qfx/textures/effect/chroma_pose.png",
            "assets/qfx/items/optical_frame.json","assets/qfx/items/optical_mask.json","assets/qfx/items/optical_rays.json",
            "assets/qfx/post_effect/optical_cast.json","assets/qfx/post_effect/optical_live.json"));
        try(var zip=new ZipInputStream(new ByteArrayInputStream(bytes))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null&&!missing.isEmpty();)
                if(!e.isDirectory())missing.remove(e.getName());
        }
        if(!missing.isEmpty())throw new IOException("Rebake -Dqfx.enginePack with QFX 0.18 tools. Missing "+missing);
    }
    private static void contribute(ResourcePackBuilder builder){
        try(var input=resource();var template=Packs.class.getResourceAsStream("/minigamelib/shaders/displayhud.vsh")){
            String hud=new String(Objects.requireNonNull(template).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
            for(String notice:List.of("minigame-lib-AGPL-3.0.txt","minigame-lib-NOTICES.md")){
                try(var stream=Packs.class.getResourceAsStream("/META-INF/licenses/"+notice)){
                    if(stream==null || !builder.addData("licenses/"+notice,stream.readAllBytes()))
                        throw new IOException("Cannot include "+notice);
                }
            }
            for(String font:List.of("OFL-LibreBaskerville.txt","OFL-Pretendard.txt")){
                try(var stream=Packs.class.getResourceAsStream("/minigamelib/fonts/"+font)){
                    if(stream==null || !builder.addData("licenses/"+font,stream.readAllBytes()))
                        throw new IOException("Cannot include "+font);
                }
            }
            int count=merge(input,(path,data)->{
                if(path.equals(ItemShader.VERTEX)){
                    String previous=builder.getStringData(path);
                    data=ItemShader.combine(previous==null?hud:previous,data);
                    Qfx.LOG.info("QFX composed DisplayHud and world item shaders");
                }
                return builder.addData(path,data);
            });
            Qfx.LOG.info("QFX contributed {} files to Polymer",count);
        }catch(IOException e){throw new UncheckedIOException("Cannot merge QFX assets into Polymer",e);}
    }
    static int merge(InputStream input,java.util.function.BiPredicate<String,byte[]> emit)throws IOException{
        int count=0;
        try(var zip=new ZipInputStream(input)){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                String path=e.getName();
                if(e.isDirectory()||!(path.startsWith("assets/")||path.startsWith("licenses/")))continue;
                if(path.contains("..")||path.contains("\\")||!emit.test(path,zip.readAllBytes()))
                    throw new IOException("Polymer rejected "+path);
                count++;
            }
        }
        if(count==0)throw new IOException("Empty QFX resource archive");
        return count;
    }
    void open(){
        try(var in=resource()){
            byte[] bytes=in.readAllBytes();
            rigs.load(bytes);TerrainMaterials.load(bytes);
        }catch(IOException e){throw new UncheckedIOException("Invalid QFX resource archive",e);}
    }
    // Only called for an explicit request. AutoHost handles the login offer.
    boolean offer(ServerPlayer p){
        var provider=ResourcePackDataProvider.getActive();
        var context=((PacketContextProvider)p.connection).getPacketContext();
        for(var info:provider.getProperties(context)){
            if(!info.id().equals(PolymerResourcePackUtils.getMainUuid()))continue;
            p.connection.send(new ClientboundResourcePackPushPacket(info.id(),info.url(),info.hash(),
                info.isRequired(),Optional.ofNullable(info.prompt())));
            return true;
        }
        return false;
    }
    public void close(){
        published=false;
    }
}
