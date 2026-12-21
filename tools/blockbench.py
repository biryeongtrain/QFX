"""Cube rig adapter for numeric, local Blockbench projects. No script evaluation."""
import json,io,math
from pathlib import Path
import numpy as np
import geometry
from PIL import Image
from rig import Scene,check,slug

def euler(angles):
    x,y,z=np.radians(angles)
    sx,sy,sz=np.sin([x,y,z]);cx,cy,cz=np.cos([x,y,z])
    return np.array([[cz*cy,cz*sy*sx-sz*cx,cz*sy*cx+sz*sx],
        [sz*cy,sz*sy*sx+cz*cx,sz*sy*cx-cz*sx],[-sy,cy*sx,cy*cx]])

def numeric(points,t,default):
    if not points:return np.asarray(default,float)
    for i,(end,value,_,right) in enumerate(points):
        if t>=end:continue
        if i==0:return value
        start,src,mode,left=points[i-1]
        if mode=='step':return src
        u=(t-start)/(end-start)
        if mode=='linear':return src+(value-src)*u
        if mode=='bezier':
            width=end-start
            def ctrl(x,key,default):
                result=np.broadcast_to(np.asarray(x.get(key,default),float),(3,))
                check(np.isfinite(result).all(),'invalid control point')
                return result
            x1=np.clip(ctrl(left,'bezier_right_time',width/3)/width,0,1)
            x2=np.clip(1.+ctrl(right,'bezier_left_time',-width/3)/width,0,1)
            y1=src+ctrl(left,'bezier_right_value',(value-src)/3)
            y2=value+ctrl(right,'bezier_left_value',(src-value)/3)
            lo=np.zeros(3);hi=np.ones(3)
            for _ in range(18):
                s=(lo+hi)/2;z=1.-s
                a=(3*z*z*x1+3*z*s*x2+s*s)*s
                lo=np.where(a<u,s,lo);hi=np.where(a>=u,s,hi)
            return z**3*src+3*z*z*s*y1+3*z*s*s*y2+s**3*value
        a=points[max(0,i-2)][1];d=points[min(len(points)-1,i+1)][1]
        return .5*((2*src)+(-a+value)*u+(2*a-5*src+4*value-d)*u*u+(-a+3*src-3*value+d)*u*u*u)
    return points[-1][1]

class CubeScene(Scene):
    def __init__(self,path,scale=1.,offset=(0.,0.,0.),ik=()):
        self.path=Path(path).resolve()
        self.name=slug(self.path.stem)
        self.obj=o=json.loads(self.path.read_text(encoding='utf-8-sig'))
        self.scale=float(scale)/16.
        self.offset=np.array(offset,float)
        check(self.scale>0 and np.isfinite(self.offset).all() and self.offset.shape==(3,),'invalid root transform')
        self.bindings={};self.max_loss=0.;self.maps={};self.triangles=[]
        self.texture_ids={}
        for i,tex in enumerate(o.get('textures',[])):
            ref=tex.get('source') or tex.get('relative_path') or tex.get('path')
            if not ref:continue
            check(len(self.maps)<4,'more than 4 textures')
            with Image.open(io.BytesIO(self.resource(ref))) as im:
                check(im.width*im.height<=16777216,'texture too large')
                self.maps[i]=np.asarray(im.convert('RGBA').resize((256,256),Image.Resampling.NEAREST))
            for key in (str(i),str(tex.get('id',i)),str(tex.get('uuid',i))):self.texture_ids[key]=len(self.maps)
        self.tracks={}
        self.joints=[];self.labels=[];nulls=[]
        elems={e['uuid']:e for e in o.get('elements',[])}
        groups={g['uuid']:g for g in o.get('groups',[])}
        taken=set()
        def add(g,parent):
            name=g['uuid']
            check(name not in self.bindings and len(self.joints)<64,'duplicate or too many bones')
            i=len(self.joints);self.bindings[name]=i;self.labels.append(g.get("name",name))
            self.joints.append((parent,name,self.pos(g.get('origin',[0,0,0])),np.array(g.get('rotation',[0,0,0]),float)))
            return i
        root=add({'uuid':'@root'},-1)
        def visit(x,parent):
            if isinstance(x,str) and x in elems:
                check(x not in taken,'duplicate cube')
                taken.add(x)
                e=elems[x]
                if e.get('type')=='null_object':
                    add({**e,'origin':e.get('position',e.get('origin',[0]*3))},parent)
                    if e.get('ik_target'):nulls.append(e)
                elif e.get('visibility',True) and e.get('export',True):
                    if e.get('type')=='mesh':self.polygon(e,parent)
                    else:self.cube(e,parent)
                return
            if isinstance(x,str):x=groups[x]
            key=x['uuid']
            g={**groups.get(key,{}),**x}
            if not g.get('visibility',True) or not g.get('export',True):return
            j=add(g,parent)
            for child in g.get('children',[]):visit(child,j)
        for child in o.get('outliner',list(elems)):visit(child,root)
        check(0<len(self.triangles)<=8192,'cube rig mesh limits')
        self.parents={i:r[0] for i,r in enumerate(self.joints)}
        requests=list(ik)
        for e in nulls:
            end=self.bindings[e['ik_target']]
            root=self.bindings.get(e.get('ik_source'))
            if root is None:
                root=end
                while self.parents[root]>0:root=self.parents[root]
            requests.append(dict(root=root,end=end,target=self.bindings[e['uuid']],iterations=24))
        self.ik=geometry.constraints(requests,self.labels,self.parents)
        self.channels=0;self.slots={};self.morph={}
        self.clips={}
        for anim in o.get('animations',[]) or [{'name':'rest'}]:
            name=slug(anim['name']);check(name not in self.clips,'duplicate clip')
            length=float(anim.get('length',0));tracks={}
            for key,a in anim.get('animators',{}).items():
                if not a.get('keyframes'):continue
                check(key in self.bindings and not a.get('rotation_global'),'unknown bone or global rotation')
                for f in a['keyframes']:
                    channel=f['channel'];time=float(f['time']);points=f['data_points']
                    mode=f.get('interpolation','linear')
                    check(channel in ('position','rotation','scale') and mode in ('step','linear','catmullrom','bezier') and len(points)==1 and time>=0,'unsupported Blockbench key or expression')
                    pt=points[0]
                    val=np.array([float(pt.get(k,pt.get('x',1.) if channel=='scale' else 0.)) for k in 'xyz'])
                    check(np.isfinite(val).all(),'invalid key')
                    tracks.setdefault((key,channel),[]).append((time,val,mode,f))
                    length=max(length,time)
            for points in tracks.values():
                points.sort(key=lambda p:p[0]);check(all(b[0]>a[0] for a,b in zip(points,points[1:])),'duplicate keyframe')
            self.clips[name]=(length or 1.,tracks)
    def pos(self,v):return np.array(v,float)*self.scale
    def polygon(self,e,joint):
        origin=self.pos(e.get('origin',[0,0,0]))
        rot=euler(e.get('rotation',[0]*3))
        pts={k:origin+rot@self.pos(v) for k,v in e['vertices'].items()}
        color=tuple(bytes.fromhex(e.get('qfx_color','cdd5d6').lstrip('#')))
        material=[int(255*e.get('qfx_roughness',.47)),int(255*e.get('qfx_metallic',.15)),int(255*e.get('qfx_emission',0.))]
        size=self.obj.get('resolution',dict(width=16,height=16))
        for face in e['faces'].values():
            ids=face['vertices']
            if len(ids)<3 or face.get('texture',False) is None:continue
            check(len(ids) in (3,4) and len(set(ids))==len(ids),'triangulate n-gons or duplicate vertices')
            tex=face.get('texture',False)
            slot=0 if tex is False else self.texture_ids[str(tex).lstrip('#')]
            v=np.array([pts[key] for key in ids])
            uv=np.array([face.get('uv',{}).get(key,[0,0]) for key in ids],float)/[size['width'],size['height']]
            if len(ids)==4:
                # Some Blockbench exports use a bow-tie vertex order.
                a=np.cross(v[1]-v[0],v[2]-v[0]);b=np.cross(v[2]-v[0],v[3]-v[0])
                if a@b<0:
                    order=[0,1,3,2] if np.cross(v[1]-v[0],v[3]-v[0])@a>0 else [0,3,1,2]
                    v=v[order];uv=uv[order]
            for i in range(1,len(ids)-1):
                ix=[0,i,i+1]
                tri=v[ix]
                n=np.cross(tri[1]-tri[0],tri[2]-tri[0])
                if np.linalg.norm(n)<1e-9:continue
                self.triangles.append((tri,np.tile(n/np.linalg.norm(n),(3,1)),np.tile([joint,0,0,0],(3,1)),np.tile([255,0,0,0],(3,1)),uv[ix],color,material,slot))
    def cube(self,e,joint):
        check(e.get('type','cube')=='cube','only cube elements can be baked')
        lo=self.pos(e['from'])-e.get('inflate',0)*self.scale
        hi=self.pos(e['to'])+e.get('inflate',0)*self.scale
        p=np.array([[0,0,0],[1,0,0],[1,1,0],[0,1,0],[0,0,1],[1,0,1],[1,1,1],[0,1,1]])*(hi-lo)+lo
        origin=self.pos(e.get('origin',[0,0,0]))
        p=(p-origin)@euler(e.get('rotation',[0]*3)).T+origin
        sizes=self.obj.get('resolution',{'width':16,'height':16})
        color=tuple(bytes.fromhex(e.get('qfx_color','cdd5d6').lstrip('#')))
        material=[int(255*e.get('qfx_roughness',.47)),int(255*e.get('qfx_metallic',.15)),int(255*e.get('qfx_emission',0.))]
        check(len(color)==3 and min(material)>=0 and max(material)<=255,'material range')
        for side,ids in zip(('south','north','west','east','up','down'),((4,5,6,7),(1,0,3,2),(0,4,7,3),(5,1,2,6),(3,7,6,2),(0,1,5,4))):
            f=e.get('faces',{}).get(side,{})
            if e.get('faces') and (not f or f.get('texture',False) is None):continue
            tex=f.get('texture',False)
            slot=0 if tex is False else self.texture_ids[str(tex).lstrip('#')]
            a,b,c,d=f.get('uv',[0,0,16,16])
            uv=np.array([[a,d],[c,d],[c,b],[a,b]],float)/[sizes['width'],sizes['height']]
            uv=np.roll(uv,int(f.get('rotation',0))//90,axis=0)
            for points in [[0,1,2],[0,2,3]]:
                v=p[[ids[k] for k in points]]
                n=np.cross(v[1]-v[0],v[2]-v[0]);length=np.linalg.norm(n)
                if length<1e-9:continue
                self.triangles.append((v,np.tile(n/length,(3,1)),np.tile([joint,0,0,0],(3,1)),np.tile([255,0,0,0],(3,1)),uv[points],color,material,slot))
    def matrices(self,clip,t):
        tracks=self.clips[clip][1];world=[]
        for parent,key,pivot,rest in self.joints:
            r=rest+numeric(tracks.get((key,'rotation')),t,[0,0,0])
            s=numeric(tracks.get((key,'scale')),t,[1,1,1])
            d=numeric(tracks.get((key,'position')),t,[0,0,0])*self.scale
            transform=np.eye(4);transform[:3,:3]=euler(r)*s
            transform[:3,3]=pivot+d-transform[:3,:3]@pivot
            if parent<0:transform[:3,3]+=self.offset
            world.append(transform if parent<0 else world[parent]@transform)
        if self.ik:
            # CCD endpoints use bone pivots. Convert back to absolute vertex coordinates afterwards.
            for matrix,(_,_,pivot,_) in zip(world,self.joints):matrix[:3,3]+=matrix[:3,:3]@pivot
            geometry.apply(world,self.parents,self.ik)
            for matrix,(_,_,pivot,_) in zip(world,self.joints):matrix[:3,3]-=matrix[:3,:3]@pivot
        return np.array(world)[:,:3]

