package qfx;

import com.google.gson.JsonParser;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Read the actual generated pack, so registration cannot outlive a pack rebuild. */
final class RigCatalog {
    record Clip(String model,int bones,int triangles,int millis) {}
    private Map<String,Integer> shadows=Map.of();
    int shadowId(String key){return shadows.getOrDefault(key,255);}
    private Map<String,Clip> clips=Map.of();
    void load(byte[] bytes) throws IOException {
        Map<String,Integer> maps=new TreeMap<>();
        Map<String,Clip> next=new TreeMap<>();
        try(var zip=new ZipInputStream(new ByteArrayInputStream(bytes))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                if(e.getName().equals("qfx-shadow.json")){
                    var table=JsonParser.parseString(new String(zip.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    for(var row:table.entrySet())maps.put(row.getKey(),row.getValue().getAsJsonObject().get("id").getAsInt());
                    continue;
                }
                if(!e.getName().equals("qfx-rigs.json"))continue;
                var root=JsonParser.parseString(new String(zip.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                for(var entry:root.entrySet()){
                    String key=entry.getKey();
                    if(!key.matches("[a-z0-9_-]+/[a-z0-9_-]+"))throw new IOException("Rig key "+key);
                    var v=entry.getValue().getAsJsonObject();
                    next.put(key,new Clip("rig/"+key,v.get("bones").getAsInt(),v.get("triangles").getAsInt(),v.get("durationMs").getAsInt()));
                }
                continue;
            }
        }
        if(!maps.containsKey("warden")||!maps.keySet().containsAll(next.keySet()))throw new IOException("Missing light-space data");
        shadows=Map.copyOf(maps);clips=Map.copyOf(next);
    }
    Set<String> names(){return clips.keySet();}
    Clip find(String rig,String clip){return clips.get(rig+"/"+clip);}
}
