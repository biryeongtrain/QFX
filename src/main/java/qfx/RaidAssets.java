package qfx;

import com.google.gson.JsonParser;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Vesper-only timing and text tables. */
final class RaidAssets {
    private VesperUi ui;
    VesperUi ui(){return ui;}
    private int[][][] path;
    int[][][] path(){return path;}
    void load(byte[] bytes) throws IOException {
        VesperUi nextUi=null;
        try(var zip=new ZipInputStream(new ByteArrayInputStream(bytes))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                if(e.getName().equals("qfx-ui.json")){
                    nextUi=new VesperUi(zip.readAllBytes());
                    continue;
                }
                if(e.getName().equals("qfx-vesper.json")){
                    var doc=JsonParser.parseString(new String(zip.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    var lengths=doc.getAsJsonArray("length");
                    var impacts=doc.getAsJsonArray("impact");
                    var travel=doc.getAsJsonArray("travel");
                    var gson=new com.google.gson.Gson();
                    var clips=gson.fromJson(doc.get("path"),int[][][].class);
                    var running=gson.fromJson(doc.get("running"),int[][].class);
                    if(clips.length!=Requiem.RUN_CYCLE||running==null||running.length!=121)
                        throw new IOException("Vesper sprint table");
                    path=Arrays.copyOf(clips,clips.length+1);
                    path[Requiem.RUN_CYCLE]=running;
                    for(var move:Requiem.Move.values()){
                        int i=move.ordinal();
                        if(lengths.get(i).getAsInt()!=move.length||impacts.get(i).getAsInt()!=move.beat||travel.get(i).getAsInt()!=Requiem.TRAVEL[i]||path[i].length!=121)
                            throw new IOException("Vesper clip "+move);
                    }
                    continue;
                }
            }
        }
        if(nextUi==null || path==null)throw new IOException("Missing raid assets");
        ui=nextUi;
    }
}
