"""Extra morph and surface data share unused rows of the original palette."""
import math,io
import numpy as np
from PIL import Image

def tex(scene,ref,default):
    if not ref:return np.broadcast_to(np.array(default,float),(256,256,4)).copy()
    if ref.get('texCoord',0)!=0:raise ValueError('material needs TEXCOORD_0')
    src=scene.obj['images'][scene.obj['textures'][ref['index']]['source']]
    raw=scene.resource(src['uri']) if 'uri' in src else scene.view(src['bufferView'])
    with Image.open(io.BytesIO(raw)) as image:
        if image.width*image.height>16777216:raise ValueError('texture exceeds 16M pixels')
        rgba=np.asarray(image.convert('RGBA').resize((256,256),Image.Resampling.LANCZOS))/255.
    tr=ref.get('extensions',{}).get('KHR_texture_transform')
    if tr:
        if tr.get('texCoord',0)!=0:raise ValueError('transformed material needs TEXCOORD_0')
        a=float(tr.get('rotation',0.));c,s=math.cos(a),math.sin(a)
        uv=(np.indices((256,256))[::-1].transpose(1,2,0)+.5)/256
        xy=(uv*tr.get('scale',[1,1]))@np.array([[c,s],[-s,c]])+tr.get('offset',[0,0])
        x,y=np.floor((xy%1.)*256.).astype(int).transpose(2,0,1)
        rgba=rgba[y,x]
    return rgba

def material(scene,prim):
    key=prim.get('material',-1)
    mat=scene.obj['materials'][key] if key>=0 else {}
    m=mat.get('pbrMetallicRoughness',{})
    color=np.array(m.get('baseColorFactor',[1,1,1,1]))
    em=np.array(mat.get('emissiveFactor',[0,0,0]))*mat.get('extensions',{}).get('KHR_materials_emissive_strength',{}).get('emissiveStrength',1.)
    unlit='KHR_materials_unlit' in mat.get('extensions',{})
    mode=mat.get('alphaMode','OPAQUE')
    if mode not in ('OPAQUE','MASK','BLEND'):raise ValueError('invalid alpha mode')
    slot=0
    aux=any((mat.get('normalTexture'),m.get('metallicRoughnessTexture'),mat.get('occlusionTexture'),mat.get('emissiveTexture')))
    if m.get('baseColorTexture') or aux or mode!='OPAQUE':
        if key not in scene.maps:
            if len(scene.maps)>=4:raise ValueError('max 4 textured material sets per rig')
            base=tex(scene,m.get('baseColorTexture'),[1]*4)
            base[:,:,3]*=color[3]
            if mode=='MASK':base[:,:,3]=(base[:,:,3]>=mat.get('alphaCutoff',.5))
            if mode=='OPAQUE':base[:,:,3]=1.
            scene.maps[key]=np.rint(base.clip(0,1)*255).astype(np.uint8)
            slot=len(scene.maps)
            scene.flags[slot]=int(aux)+2*int(mode=='BLEND')+4*int(unlit)
            if aux:
                normal=tex(scene,mat.get('normalTexture'),[.5,.5,1,1])
                normal[:,:,:2]=.5+(normal[:,:,:2]-.5)*mat.get('normalTexture',{}).get('scale',1.)
                pbr=tex(scene,m.get('metallicRoughnessTexture'),[1]*4)
                ao=tex(scene,mat.get('occlusionTexture'),[1]*4)
                pbr[:,:,0]=1.-mat.get('occlusionTexture',{}).get('strength',1.)*(1.-ao[:,:,0])
                emit=tex(scene,mat.get('emissiveTexture'),[1]*4)
                emit[:,:,:3]=np.power(np.maximum(0,emit[:,:,:3]**2.2*em/4),1/2.2)
                for j,pix in enumerate([normal,pbr,emit]):
                    im=Image.fromarray(np.rint(pix.clip(0,1)*255).astype(np.uint8))
                    scene.pbr[(slot-1)*3+j]=np.asarray(im.resize((128,128),Image.Resampling.BOX))
        slot=list(scene.maps).index(key)+1
    vals=[m.get('roughnessFactor',1.),m.get('metallicFactor',1.),max(int(unlit),em.max() if not aux else 0)]
    rgb=color[:3] if aux else np.maximum(color[:3],em)
    return np.rint(np.clip(rgb,0,1)**(1/2.2)*255),np.rint(np.clip(vals,0,1)*255),slot,mat.get('doubleSided',False)

def target(scene,node,p,scale):
    entries=p.get('targets',[])
    if not entries:return None
    if len(entries)>8:raise ValueError('max 8 morph targets per primitive')
    if node not in scene.slots:
        n=scene.nodes[node]
        mesh=scene.obj['meshes'][n['mesh']]
        base=np.array(n.get('weights',mesh.get('weights',[0.]*len(entries))),float)
        if len(base)!=len(entries) or not np.isfinite(base).all():raise ValueError('morph weight count')
        scene.slots[node]=(scene.channels,base);scene.channels+=len(entries)
        if scene.channels>255:raise ValueError('too many morph channels')
    if len(entries)!=len(scene.slots[node][1]):raise ValueError('inconsistent morph target count')
    count=scene.obj['accessors'][p['attributes']['POSITION']]['count']
    def read(m,k):return scene.access(m[k]) if k in m else np.zeros((count,3))
    pos=np.stack([read(m,'POSITION')*scale for m in entries],axis=1)
    norm=np.stack([read(m,'NORMAL') for m in entries],axis=1)
    if pos.shape!=(count,len(entries),3) or norm.shape!=pos.shape:raise ValueError('target dimensions')
    return pos,norm

def weights(scene,clip,t):
    from rig import sample
    tracks=scene.clips[clip][1]
    out=np.empty(scene.channels)
    for node,(start,base) in scene.slots.items():
        track=tracks.get((node,'weights'))
        out[start:start+len(base)]=base if track is None else sample(*track,t,False)
    return out

def store(scene,atlas,clip,count,stride):
    cursor=384+math.ceil((count+1)/stride)
    end=512 if getattr(scene,'pbr',None) else 768
    if cursor>end:raise ValueError('palette and PBR tiles overlap, split clip')
    for slot,pix in getattr(scene,'pbr',{}).items():
        x=slot%8*128;y=512+slot//8*128
        atlas[y:y+128,x:x+128]=pix
    if not getattr(scene,'channels',0):return
    n=scene.channels
    curve=np.stack([weights(scene,clip,i*scene.clips[clip][0]/count) for i in range(count+1)])
    q=np.rint(curve*4096.+32768).astype(int)
    if q.max()>65535 or q.min()<0:raise ValueError('morph weight overflow')
    start=cursor+math.ceil(q.size/1024)
    if start>=end:raise ValueError('morph track capacity')
    atlas[0,514,:3]=[cursor>>8,cursor&255,n];atlas[0,515,:2]=[start>>8,start&255]
    atlas[cursor:start].reshape(-1,4)[:q.size,:2]=np.column_stack((q.ravel()>>8,q.ravel()&255))
    unique={}
    for i,(node,dp,dn) in scene.morph.items():
        for k,v in enumerate([0,2,1,2]):
            if not dp[v].any() and not dn[v].any():continue
            code=np.rint(dp[v]*2048+32768).astype(int)
            if code.max()>65535 or code.min()<0:raise ValueError('morph delta outside 16 blocks')
            normal=np.rint(dn[v]*63+128).clip(0,255).astype(int)
            key=(node,code.tobytes(),normal.tobytes())
            if key not in unique:
                index=len(unique)
                if start+index//32>=end:raise ValueError('morph records exceed sheet')
                unique[key]=index+1
                x=(index%32)*32
                block=atlas[start+index//32,x:x+32,:3]
                block[0]=[scene.slots[node][0],len(code),0]
                block[1:1+3*len(code)]=np.stack((code>>8,code&255,normal),axis=1).reshape(-1,3)
            serial=unique[key]
            x=32*(i%32)+k*7
            atlas[128+i//32,x+5:x+7,2]=[serial>>8,serial&255]

