"""glTF 2.0 -> QFX skin palette. All parsing and hierarchy evaluation happens at pack build.
See https://github.com/KhronosGroup/glTF/blob/main/specification/2.0/Specification.adoc
"""
import json, base64, io, struct, math, re
from pathlib import Path
from urllib.parse import unquote
import numpy as np
import geometry,layers
from PIL import Image

TYPES={5120:'i1',5121:'u1',5122:'<i2',5123:'<u2',5125:'<u4',5126:'<f4'}
DIMS={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16}

def check(truth,msg):
    if not truth: raise ValueError(msg)

def slug(name):
    s=re.sub('[^a-z0-9_-]+','_',name.lower()).strip('_')
    check(s and len(s)<=56,'use a short Latin name for the rig and its clips')
    return s

def unit(a):
    n=np.linalg.norm(a,axis=-1,keepdims=True)
    check(np.all(n>1e-9) and np.isfinite(n).all(),'zero or invalid vector')
    return a/n

def trs(t,q,s):
    x,y,z,w=unit(q)
    a=np.eye(4)
    a[:3,:3]=np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],
        [2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],
        [2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])*s
    a[:3,3]=t
    return a

def sample(times,values,mode,t,rot):
    cubic=mode=='CUBICSPLINE'
    if cubic:values=values.reshape(len(times),3,-1)
    i=int(np.searchsorted(times,t,side='right'))-1
    if i<0 or i>=len(times)-1:
        j=0 if i<0 else -1
        return values[j,1] if cubic else values[j]
    if mode=='STEP':return values[i]
    dt=times[i+1]-times[i]
    u=(t-times[i])/dt
    if cubic:
        x=(1+2*u)*(1-u)**2*values[i,1]+u*(1-u)**2*dt*values[i,2]
        x+=u*u*(3-2*u)*values[i+1,1]+u*u*(u-1)*dt*values[i+1,0]
        return unit(x) if rot else x
    a,b=values[i:i+2]
    if not rot:return a+u*(b-a)
    a,b=unit(a),unit(b)
    d=float(a@b)
    if d<0:d,b=-d,-b
    if d>.9995:return unit(a+u*(b-a))
    theta=math.acos(d)
    return (math.sin((1-u)*theta)*a+math.sin(u*theta)*b)/math.sin(theta)

class Scene:
    def __init__(self,path,scale=1.,offset=(0.,0.,0.),ik=()):
        self.path=Path(path).resolve()
        self.name=slug(self.path.stem)
        raw=self.path.read_bytes()
        self.bin=None
        if raw[:4]==b'glTF':
            check(len(raw)>=20 and struct.unpack_from('<II',raw,4)==(2,len(raw)),'GLB header')
            pos=12;obj=None
            while pos<len(raw):
                length,kind=struct.unpack_from('<I4s',raw,pos);pos+=8
                check(pos+length<=len(raw) and length%4==0,'GLB bounds')
                chunk=raw[pos:pos+length];pos+=length
                if kind==b'JSON':obj=json.loads(chunk)
                elif kind==b'BIN\0':self.bin=chunk
            check(obj is not None,'missing GLB JSON')
        else:obj=json.loads(raw)
        check(obj['asset']['version']=='2.0','only glTF 2.0 is supported')
        check(not set(obj.get('extensionsRequired',[]))-{'KHR_materials_unlit','KHR_materials_emissive_strength','KHR_mesh_quantization','KHR_draco_mesh_compression','EXT_meshopt_compression','KHR_texture_transform'},'unsupported required extension')
        self.obj=obj
        self.buf=[]
        for item in obj.get('buffers',[]):
            b=self.resource(item['uri']) if 'uri' in item else self.bin
            if b is None and 'EXT_meshopt_compression' in obj.get('extensionsRequired',[]):b=b''
            if b==b'' and 'uri' not in item and 'EXT_meshopt_compression' in obj.get('extensionsRequired',[]):
                self.buf.append(b);continue
            check(b is not None and len(b)>=item['byteLength'],'missing buffer')
            self.buf.append(b[:item['byteLength']])
        geometry.compressed_views(obj,self.buf)
        self.decoded={};self.pbr={};self.flags={};self.slots={};self.channels=0;self.morph={}
        self.nodes=obj['nodes'];self.parents={};self.order=[];self.bindings={};self.maps={}
        self.max_loss=0.;self.scale=float(scale);self.offset=np.asarray(offset,float)
        check(self.scale>0 and self.offset.shape==(3,) and np.isfinite(self.offset).all(),'invalid root transform')
        for i,n in enumerate(self.nodes):
            for j in n.get('children',[]):
                check(0<=j<len(self.nodes) and j not in self.parents,'node has invalid or multiple parents')
                self.parents[j]=i
        roots=[i for i in range(len(self.nodes)) if i not in self.parents]
        todo=roots.copy()
        while todo:
            i=todo.pop();self.order.append(i);todo.extend(self.nodes[i].get('children',[]))
        check(len(self.order)==len(self.nodes),'cyclic nodes')
        todo=list(obj['scenes'][obj.get('scene',0)]['nodes']) if 'scenes' in obj else roots
        active=set()
        while todo:
            i=todo.pop()
            if i not in active:active.add(i);todo.extend(self.nodes[i].get('children',[]))
        self.ik=geometry.constraints(ik,[n.get('name',str(i)) for i,n in enumerate(self.nodes)],self.parents)
        self.triangles=[]
        for i in sorted(active):
            if 'mesh' in self.nodes[i]:self.mesh(i)
        check(0<len(self.triangles)<=8192,'split mesh into 1..8192 triangles per asset')
        check(len(self.bindings)<=64,'more than 64 joints')
        self.clips={}
        for i,anim in enumerate(obj.get('animations',[]) or [{}]):
            name=slug(anim.get('name','clip_'+str(i) if anim else 'rest'))
            check(name not in self.clips,'duplicate clip name '+name)
            tracks={};duration=0.
            for ch in anim.get('channels',[]):
                target=ch['target'];k=target['node'];field=target['path']
                check(0<=k<len(self.nodes) and ((field in ('translation','rotation','scale') and 'matrix' not in self.nodes[k]) or (field=='weights' and k in self.slots)),'unsupported animation channel')
                sampler=anim['samplers'][ch['sampler']]
                mode=sampler.get('interpolation','LINEAR')
                x=self.access(sampler['input']).reshape(-1);y=self.access(sampler['output'])
                check(mode in ['STEP','LINEAR','CUBICSPLINE'] and len(x)>0 and np.all(np.diff(x)>0) and x[0]>=0,'animation time or interpolation')
                dim=len(self.slots[k][1]) if field=='weights' else (4 if field=='rotation' else 3)
                if field=='weights':y=y.reshape(-1,dim)
                check(y.shape==(len(x)*(3 if mode=='CUBICSPLINE' else 1),dim),'animation dimensions')
                check((k,field) not in tracks,'duplicate animation channel')
                tracks[k,field]=(x,y,mode)
                duration=max(duration,float(x[-1]))
            self.clips[name]=(duration or 1.,tracks)
    def resource(self,uri):
        if uri.startswith('data:'):
            header,body=uri.split(',',1)
            check(header.endswith(';base64'),'only base64 data URIs are supported')
            return base64.b64decode(body,validate=True)
        f=(self.path.parent/unquote(uri)).resolve()
        check(f.is_relative_to(self.path.parent) and '://' not in uri,'external resource outside rig directory')
        return f.read_bytes()
    def view(self,i):
        v=self.obj['bufferViews'][i];src=self.buf[v['buffer']]
        off=v.get('byteOffset',0);n=v['byteLength']
        check(0<=off<=off+n<=len(src),'bufferView bounds')
        return memoryview(src)[off:off+n]
    def access(self,i):
        a=self.obj['accessors'][i];n=a['count'];dtype=np.dtype(TYPES[a['componentType']])
        d=DIMS[a['type']];size=d*dtype.itemsize
        check(0<n<=2000000,'accessor count')
        if i in self.decoded:
            ar=np.asarray(self.decoded[i],float)
            check(ar.shape==(n,d),'Draco dimensions')
        elif 'bufferView' in a:
            v=a['bufferView'];stride=self.obj['bufferViews'][v].get('byteStride',size)
            check(stride>=size and a.get('byteOffset',0)>=0,'stride or offset')
            ar=np.ndarray((n,d),dtype,buffer=self.view(v),offset=a.get('byteOffset',0),strides=(stride,dtype.itemsize)).astype(float)
        else:ar=np.zeros((n,d))
        if 'sparse' in a:
            sp=a['sparse'];m=sp['count'];idx=sp['indices'];val=sp['values']
            check(0<m<=n and idx['componentType'] in (5121,5123,5125),'sparse format')
            ids=np.frombuffer(self.view(idx['bufferView']),TYPES[idx['componentType']],m,idx.get('byteOffset',0))
            check(np.all(ids[1:]>ids[:-1]) and ids[-1]<n,'sparse indices')
            ar[ids]=np.frombuffer(self.view(val['bufferView']),dtype,m*d,val.get('byteOffset',0)).reshape(-1,d)
        if a.get('normalized'):ar=np.maximum(-1,ar/np.iinfo(dtype).max)
        check(np.isfinite(ar).all(),'invalid numbers')
        return ar
    def material(self,p):return layers.material(self,p)
    def deform(self,clip,t,xyz):
        if not self.channels:return xyz
        weights=layers.weights(self,clip,t)
        result=xyz.copy()
        for index,(node,dp,dn) in self.morph.items():
            offset=self.slots[node][0]
            result[index]+=np.einsum('vij,i->vj',dp,weights[offset:offset+dp.shape[1]])
        return result
    def mesh(self,node):
        n=self.nodes[node]
        lookup=[]
        if 'skin' in n:
            skin=self.obj['skins'][n['skin']]
            joints=skin['joints']
            mats=self.access(skin['inverseBindMatrices']).reshape(-1,4,4).transpose(0,2,1) if 'inverseBindMatrices' in skin else np.repeat(np.eye(4)[None],len(joints),axis=0)
            check(len(joints)==len(mats) and len(joints)>0,'missing inverse bind')
        else:joints=[node];mats=[np.eye(4)]
        for j,inv in zip(joints,mats):
            check(0<=j<len(self.nodes),'joint missing')
            key=(j,inv.tobytes())
            if key not in self.bindings:self.bindings[key]=(len(self.bindings),inv)
            lookup.append(self.bindings[key][0])
        for p in self.obj['meshes'][n['mesh']]['primitives']:
            check(p.get('mode',4) in (4,5,6),'requires triangles, strips or fans')
            geometry.draco(self,p)
            morph=layers.target(self,node,p,self.scale)
            attrs=p['attributes']
            xyz=self.access(attrs['POSITION']);count=len(xyz)
            ids=self.access(p['indices']).reshape(-1) if 'indices' in p else np.arange(count)
            if p.get('mode',4)!=4:
                ix=np.arange(len(ids)-2)
                ids=np.column_stack((ids[ix+ix%2],ids[ix+1-ix%2],ids[ix+2])).reshape(-1) if p['mode']==5 else np.column_stack((np.repeat(ids[0],len(ix)),ids[1:-1],ids[2:])).reshape(-1)
            check(len(ids)%3==0 and np.all(ids>=0) and np.all(ids<count) and np.all(ids==np.floor(ids)),'index bounds')
            norm=unit(self.access(attrs['NORMAL'])) if 'NORMAL' in attrs else None
            uv=self.access(attrs['TEXCOORD_0']) if 'TEXCOORD_0' in attrs else np.zeros((count,2))
            if 'skin' in n:
                sets=sorted(k.split('_')[1] for k in attrs if k.startswith('JOINTS_'))
                check(sets and sets[0]=='0','skin attributes missing')
                raw=np.concatenate([self.access(attrs['JOINTS_'+k]) for k in sets],axis=1)
                scores=np.concatenate([self.access(attrs['WEIGHTS_'+k]) for k in sets],axis=1)
                check(raw.shape==scores.shape and raw.shape[0]==count and raw.max()<len(lookup) and raw.min()>=0 and np.all(scores>=0) and np.all(raw==np.floor(raw)),'invalid joints or weights')
                check(np.all(scores.sum(1)>0),'zero weight vertex')
                scores/=scores.sum(1)[:,None]
                order=np.argsort(-scores,axis=1,kind='stable')[:,:4]
                bi=np.array(lookup)[np.take_along_axis(raw.astype(int),order,1)]
                weights=np.take_along_axis(scores,order,1)
                self.max_loss=max(self.max_loss,float(1-weights.sum(1).min()))
                weights/=weights.sum(1)[:,None]
            else:
                bi=np.full((count,4),lookup[0]);weights=np.zeros((count,4));weights[:,0]=1
            q=np.rint(weights*255).astype(int);q[:,0]+=255-q.sum(1)
            color,mr,slot,two=self.material(p)
            for tri in ids.reshape(-1,3).astype(int):
                v=xyz[tri];face=np.cross(v[1]-v[0],v[2]-v[0])
                if np.linalg.norm(face)<1e-10:continue
                for ix in ([tri,tri[::-1]] if two else [tri]):
                    nr=norm[ix] if norm is not None else np.tile(unit(face),(3,1))
                    if ix is not tri:nr=-nr
                    if morph is not None:
                        dp,dn=morph
                        self.morph[len(self.triangles)]=(node,dp[ix],dn[ix] if ix is tri else -dn[ix])
                    self.triangles.append((xyz[ix]*self.scale,nr,bi[ix],q[ix],uv[ix],color,mr,slot))
    def matrices(self,clip,t):
        tracks=self.clips[clip][1];world={}
        for i in self.order:
            node=self.nodes[i]
            if 'matrix' in node:local=np.asarray(node['matrix'],float).reshape(4,4).T
            else:
                def channel(prop,default):
                    if (i,prop) in tracks:return sample(*tracks[i,prop],t,prop=='rotation')
                    return np.array(node.get(prop,default),float)
                local=trs(channel('translation',[0,0,0]),channel('rotation',[0,0,0,1]),channel('scale',[1,1,1]))
            world[i]=world[self.parents[i]]@local if i in self.parents else local
        geometry.apply(world,self.parents,self.ik)
        out=np.empty((len(self.bindings),3,4))
        for (node,_),(i,bind) in self.bindings.items():
            out[i]=(world[node]@bind)[:3]
            out[i,:,3]=out[i,:,3]*self.scale+self.offset
        return out
    def bake(self,atlas,clip):
        # One triangle per Minecraft carrier. Corner 3 repeats vertex 2, forming a degenerate second triangle.
        for i,(p,n,j,w,uv,albedo,mr,tex) in enumerate(self.triangles):
            rec=atlas[128+i//32,32*(i%32):32*(i%32+1),:3]
            xyz=np.rint(p*512+32768).astype(int)
            check(xyz.min()>=0 and xyz.max()<65536,'rest mesh outside +/-64 blocks')
            for k,v in enumerate([0,2,1,2]):
                base=7*k
                rec[base]=xyz[v]>>8;rec[base+1]=xyz[v]&255
                rec[base+2]=np.rint(n[v]*127+128)
                rec[base+3:base+6]=np.r_[j[v],w[v],0].reshape(3,3)
                rec[base+6,:2]=np.rint(np.clip(uv[v],0,1)*255)
            rec[28]=albedo;rec[29]=mr;rec[30,0]=tex
            rec[30,1]=getattr(self,'flags',{}).get(tex,0)
        for i,pixels in enumerate(self.maps.values()):atlas[768:1024,i*256:i*256+256]=pixels
        bones=len(self.bindings)
        dur=self.clips[clip][0];count=math.ceil(dur*40)
        stride=128//bones
        check(1<=count<=min(65534,384*stride-1) and dur<=600,'clip too long for palette')
        ms=max(1,round(dur*1000))
        atlas[0,512,:3]=[bones,count>>8,count&255]
        atlas[0,513,:3]=[ms>>16,(ms>>8)&255,ms&255]
        for f in range(count+1):
            m=self.matrices(clip,f*dur/count)
            q=np.rint(m*np.array([8192,8192,8192,1024])+32768)
            check(q.max()<65536 and q.min()>=0,'palette overflow, rescale the input model')
            q=q.astype(int).transpose(0,2,1)
            x=(f%stride)*bones*8
            atlas[384+f//stride,x:x+8*bones,:3]=np.stack([q>>8,q&255],axis=2).reshape(-1,3)
        layers.store(self,atlas,clip,count,stride)
        return dict(morphChannels=getattr(self,'channels',0),ikChains=len(getattr(self,'ik',[])),pbrSets=len(getattr(self,'pbr',{}))//3,bones=bones,triangles=len(self.triangles),frames=count+1,durationMs=ms,
                    textures=len(self.maps),discardedWeightMax=round(self.max_loss,6))

