package qfx;

import com.google.gson.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/** Face references only. The client's block sprites remain in its own resource manager. */
final class TerrainMaterials {
    record Face(String texture, int turn, boolean tinted) {}
    record Material(List<Face> faces,int geometry,boolean merge,int emission,int weight) {}
    record Rule(Map<String,String> match,List<Material> choices) {}
    static final int TYPES=192, TILES=128;
    static final Map<String,List<Rule>> rules=new HashMap<>();
    private static final IdentityHashMap<BlockState,Selection> selections=new IdentityHashMap<>();
    private record Selection(Material[] options,int total) {
        Material pick(long seed) {
            if(options.length<2)return options.length==0?null:options[0];
            int pick=new java.util.Random(seed).nextInt(total);
            for(Material m:options)if((pick-=m.weight)<0)return m;
            throw new IllegalStateException("material weight");
        }
    }
    private static final Selection NONE=new Selection(new Material[0],0);
    static void load(byte[] pack) throws IOException {
        try(var zip=new ZipInputStream(new ByteArrayInputStream(pack))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                if(!e.getName().equals("qfx-faces.json"))continue;
                var entries=JsonParser.parseString(new String(zip.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                rules.clear();selections.clear();
                for(var entry:entries.entrySet()){
                    String name=entry.getKey();
                    List<Rule> rows=new ArrayList<>();
                    for(var v:entry.getValue().getAsJsonObject().entrySet()){
                        var match=new HashMap<String,String>();
                        if(!v.getKey().isEmpty())for(String pair:v.getKey().split(",")){
                            var kv=pair.split("=",2);match.put(kv[0],kv[1]);
                        }
                        ArrayList<Material> choices=new ArrayList<>();
                        for(var choice:v.getValue().getAsJsonArray()){
                            var a=choice.getAsJsonArray();
                            var faces=new ArrayList<Face>();
                            for(var face:a.get(1).getAsJsonArray()){
                                var f=face.getAsJsonArray();
                                faces.add(new Face(f.get(0).getAsString(),f.get(1).getAsInt(),f.get(2).getAsInt()!=0));
                            }
                            if(faces.size()!=6)throw new IOException("face count "+name);
                            boolean merge=name.contains("glass")||name.equals("ice")||name.equals("slime_block")||name.equals("honey_block");
                            choices.add(new Material(List.copyOf(faces),a.get(0).getAsInt(),merge,0,a.get(2).getAsInt()));
                        }
                        rows.add(new Rule(match,choices));
                    }
                    rules.put(name,rows);
                }
                return;
            }
        }
        throw new IOException("Missing qfx-faces.json");
    }
    private static <T extends Comparable<T>> String prop(BlockState state,Property<T> property){
        return property.getName(state.getValue(property));
    }
    static int arms(Map<String,String> properties){
        int mask=0;
        for(String name:List.of("north","south","west","east"))
            mask=(mask<<1)|("true".equals(properties.get(name))?1:0);
        return mask;
    }
    private static Selection resolve(BlockState state){
        var id=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        var list=id.getNamespace().equals("minecraft")?rules.get(id.getPath()):null;
        if(list==null)return NONE;
        var properties=new HashMap<String,String>();
        for(var p:state.getProperties())properties.put(p.getName(),prop(state,p));
        for(Rule rule:list)if(properties.entrySet().containsAll(rule.match.entrySet())){
            Material[] choices=new Material[rule.choices.size()];
            int n=0,total=0;
            for(var m:rule.choices){
                int geometry=m.geometry==3?3|(arms(properties)<<2):m.geometry;
                choices[n++]=new Material(m.faces,geometry,m.merge,state.getLightEmission(),m.weight);
                total+=m.weight;
            }
            return new Selection(choices,total);
        }
        return NONE;
    }
    static Material select(BlockState state,BlockPos pos){
        var s=selections.computeIfAbsent(state,TerrainMaterials::resolve);
        return s.pick(s.options.length>1?state.getSeed(pos):0L);
    }

    /** Codes 1..191 index active face sets. 192..255 carry explicit map-color fallback.
     * New entries can evict only materials no longer referenced by any resident page. */
    static final class Palette {
        final String[] textures=new String[TILES];
        final int[] words=new int[TYPES*4], users=new int[TYPES], refs=new int[TILES];
        private final Material[] source=new Material[TYPES];
        private final Map<String,Integer> slots=new HashMap<>();
        private final IdentityHashMap<Material,Integer> ids=new IdentityHashMap<>();
        int high,changes,misses;
        private int free(){
            for(int i=1;i<TYPES;i++)if(source[i]==null)return i;
            for(int i=1;i<TYPES;i++)if(users[i]==0){evict(i);return i;}
            return 0;
        }
        private void evict(int code){
            ids.remove(source[code]);source[code]=null;
            for(int i=0;i<6;i++){
                int slot=(words[code*4+i/2]>>(i%2*12))&127;
                if(--refs[slot]==0){slots.remove(textures[slot]);textures[slot]=null;}
            }
            Arrays.fill(words,code*4,code*4+4,0);
            while(high>0&&textures[high-1]==null)high--;
            changes++;
        }
        int intern(Material m,int map){
            Integer known=ids.get(m);if(known!=null)return known;
            int index=free();
            if(index==0){misses++;return 192+map;}
            if(slots.size()+6>TILES){
                var missing=new HashSet<String>();
                for(Face f:m.faces)if(!slots.containsKey(f.texture))missing.add(f.texture);
                if(missing.size()+slots.size()>TILES){
                    for(int i=1;i<TYPES;i++)if(source[i]!=null&&users[i]==0)evict(i);
                    missing.clear();
                    for(Face f:m.faces)if(!slots.containsKey(f.texture))missing.add(f.texture);
                    if(missing.size()+slots.size()>TILES){misses++;return 192+map;}
                }
            }
            for(int i=0;i<6;i++){
                Face face=m.faces.get(i);
                Integer slot=slots.get(face.texture);
                if(slot==null){
                    int j=0;while(textures[j]!=null)j++;
                    textures[j]=face.texture;slot=j;slots.put(face.texture,j);
                    high=Math.max(high,j+1);
                }
                refs[slot]++;
                int data=slot|(face.turn<<7)|(face.tinted?512:0);
                words[4*index+i/2]|=data<<(12*(i%2));
            }
            words[4*index+3]=m.geometry|(m.emission<<6)|(m.merge?1024:0)|(map<<12);
            source[index]=m;ids.put(m,index);changes++;
            return index;
        }
        void release(int[] page){
            for(int word:page)for(int n=0;n<24;n+=8){
                int code=(word>>>n)&255;
                if(code!=0&&code<TYPES)users[code]--;
            }
        }
    }
}
