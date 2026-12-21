"""Author an original articulated lantern bird as glTF, independent of the QFX baker."""
from pathlib import Path
import numpy as np
from math import sin,cos,pi
import sys,struct,json,base64
def make(dest):
    data=bytearray();views=[];acs=[]
    def add(arr,ty='VEC3',kind=5126):
        a=np.asarray(arr,{5126:'<f4',5123:'<u2',5121:'u1'}[kind])
        v=len(views);views.append(dict(buffer=0,byteOffset=len(data),byteLength=a.nbytes))
        data.extend(a.tobytes());data.extend(b'\0'*(-len(data)%4))
        entry=dict(bufferView=v,componentType=kind,count=len(a),type=ty)
        if kind==5126 and ty in ('VEC3','SCALAR'):
            entry.update(min=a.reshape(len(a),-1).min(0).tolist(),max=a.reshape(len(a),-1).max(0).tolist())
        acs.append(entry)
        return v
    # Body, two pairs of articulated wings, two tail ribs, head and crown.
    pivots=np.array([[0,2.26,0],[-.39,2.45,0],[-1.64,2.97,0],[.39,2.45,0],[1.64,2.97,0],
                     [-.32,1.96,-.13],[.32,1.96,-.13],[0,2.49,.15],[0,2.42,-.61]])
    parents=[-1,0,1,0,3,0,0,0,0]
    names=['keel','port','port_outer','starboard','starboard_outer','fin_L','fin_R','visor','orrery']
    nodes=[]
    for j,p in enumerate(parents):
        node=dict(name=names[j],translation=(pivots[j]-(pivots[p] if p>=0 else 0)).tolist())
        kids=[i for i,f in enumerate(parents) if f==j]
        if kids:node['children']=kids
        nodes.append(node)
    mats=[];raw=[]
    for name,col,rough,metal,em in [('obsidian','172841',.28,.62,0.),('brass','da8f38',.24,.83,0.),('pearl','ffe4a1',.26,.61,0.),('jade','1594a6',.31,.5,0.),('soul','64fff2',.17,.1,.9),('fire','ffc776',.34,.45,.85),('indigo','344572',.31,.61,0.)]:
        c=(np.array(list(bytes.fromhex(col)))/255.)**2.2
        mats.append(dict(name=name,pbrMetallicRoughness=dict(baseColorFactor=[*c.tolist(),1],roughnessFactor=rough,metallicFactor=metal),emissiveFactor=(c*em).tolist()))
        raw.append([])
    def tri(a,b,c,mat,j,blend=0):
        pts=np.array([a,b,c],float)
        normal=np.cross(pts[1]-pts[0],pts[2]-pts[0])
        if np.linalg.norm(normal)<1e-7:return
        normal/=np.linalg.norm(normal)
        for p in pts:
            w=blend*max(0.,min(1.,1-abs(abs(p[0])-1.64)/.6))
            raw[mat].append((p,normal,[j, max(0,parents[j]),0,0],[1-w,w,0,0]))
    def gem(mid,rad,mat,b,j=8):
        x,y,z=mid;w,h,d=rad
        for i in range(j):
            a=2*pi*i/j;c=2*pi*(i+1)/j
            u=(x+cos(a)*w,y+sin(a)*h,z);v=(x+cos(c)*w,y+sin(c)*h,z)
            tri(u,v,(x,y,z+d),mat,b);tri(v,u,(x,y,z-d),mat,b)
    def pin(a,b,w,mat,j,blend=0):
        a,b=np.array(a),np.array(b)
        n=np.array([a[1]-b[1],b[0]-a[0],0]);n=n*w/np.linalg.norm(n)
        c=a*.72+b*.28;d=np.array([0,0,w*.57])
        mid=[c+n,c+d,c-n,c-d]
        for i in range(4):
            e,f=mid[i],mid[(i+1)%4]
            tri(a,e,f,mat,j,blend);tri(b,f,e,mat,j,blend)
    for side in (-1,1):
        j=1 if side<0 else 3
        def p(x,y,z=0):return (x*side,y,z)
        pin(p(.16,2.44),p(1.84,3.16),.195,1,j)
        pin(p(.18,2.55,.17),p(1.82,3.17,.17),.043,5,j)
        pin(p(1.41,2.88),p(3.73,4.02),.134,2,j+1,.46)
        for i in range(12):
            u=i/11;x=.55+2.71*u;y=2.59+.99*u+.20*u*u
            b=j+int(i>4)
            endx=x+.59+u*.45;endy=y-1.16-.21*sin(u*pi)+1.39*u**2
            z=-.08*i
            pin(p(x,y,z),p(endx,endy,z-.19),.232,6 if i%2 else 3,b,.26)
            pin(p(x,y,z+.082),p(endx-.005,endy+.013,z-.139),.075,1 if i%3 else 2,b,.26)
            pin(p(x+.08,y-.04,z+.121),p(x*.30+endx*.70,y*.30+endy*.70,z-.036),.028,4,b,.24)
        for i in range(6):
            u=i/5
            pin(p(.48+u*1.28,2.67+.54*u,.1),p(.86+1.5*u,2.79+.96*u,.035),.109,2 if i%2 else 1,j)
        gem(p(1.61,3.005,.14),(.23,.225,.185),1,j)
        gem(p(1.61,3.005,.258),(.137,.133,.123),4,j)
        b=5 if side<0 else 6
        for i in range(4):
            pin(p(.2,2.36,-.21),p(.24+i*.31,.34+i*.39,-.25-i*.065),.17,1 if i==0 else 3,b)
            pin(p(.22,2.36,-.098),p(.24+i*.31,.45+i*.39,-.151-i*.065),.037,4,b)
        pin(p(.16,2.81,.27),p(.64,3.55,.13),.138,1,7)
        pin(p(.04,2.67,.65),p(.43,2.91,.51),.06,4,7)
    for y,w,h,d,z,mat in [(2.2,.69,1.14,.61,0,0),(2.21,.55,.91,.55,.17,1),(2.24,.42,.73,.45,.34,0),(2.26,.32,.56,.244,.609,2),(2.26,.227,.45,.19,.727,4)]:
        gem((0,y,z),(w,h,d),mat,0,6)
    gem((0,2.86,.36),(.45,.39,.33),0,7,6)
    gem((0,2.64,.711),(.124,.26,.23),2,7,4)
    for i in range(32):
        a=i*2*pi/32;b=a+2*pi/32
        def orbit(t,r,z=-.64):return (cos(t)*r,2.42+sin(t)*r,z)
        pin(orbit(a,1.35),orbit(b+.043,1.35),.04,5,8)
        pin(orbit(a,1.39),orbit(a,1.77 if i%4==0 else 1.48),.055,1,8)
    prim=[]
    for i,triangles in enumerate(raw):
        if not triangles:continue
        a,n,j,w=zip(*triangles)
        prim.append(dict(attributes={'POSITION':add(a),'NORMAL':add(n),'JOINTS_0':add(j,'VEC4',5121),'WEIGHTS_0':add(w,'VEC4')},indices=add(np.arange(len(a)),'SCALAR',5123),material=i))
    inv=np.repeat(np.eye(4)[None],len(nodes),axis=0);inv[:,:3,3]=-pivots
    skin=dict(joints=list(range(len(nodes))),skeleton=0,inverseBindMatrices=add(inv.transpose(0,2,1).reshape(-1,16),'MAT4'))
    nodes.append(dict(mesh=0,skin=0))
    animations=[]
    for name,amp in [('hover',.34),('surge',.78)]:
        chan=[];sam=[];times=np.linspace(0,3.,49);t=add(times,'SCALAR')
        def curve(i,prop,arr):
            chan.append(dict(sampler=len(sam),target=dict(node=i,path=prop)))
            sam.append(dict(input=t,output=add(arr,'VEC4' if prop=='rotation' else 'VEC3'),interpolation='LINEAR'))
        curve(0,'translation',[pivots[0]+[0,.19*sin(v*4*pi/3),.06*cos(v*2*pi/3)] for v in times])
        for j in range(1,9):
            sign=-1 if j in (1,2,5) else 1
            arr=[]
            for v in times:
                phase=(4*pi/3)*v
                a=sign*amp*sin(phase-(.65 if j in (2,4) else 0))*(.63 if j in (2,4) else 1.)
                if j in (5,6):a*=.33
                if j==7:a=.095*sin(.5*phase)
                if j==8:a=phase*.5
                arr.append([0,0,sin(a/2),cos(a/2)])
            curve(j,'rotation',arr)
        animations.append(dict(name=name,samplers=sam,channels=chan))
    g=dict(asset=dict(version='2.0',generator='QFX Workshop'),scene=0,scenes=[dict(nodes=[0,len(nodes)-1])],
           nodes=nodes,skins=[skin],animations=animations,meshes=[dict(primitives=prim)],materials=mats,
           buffers=[dict(byteLength=len(data))],bufferViews=views,accessors=acs)
    if dest.suffix=='.gltf':
        g['buffers'][0]['uri']='data:application/octet-stream;base64,'+base64.b64encode(data).decode()
        dest.write_text(json.dumps(g))
    else:
        doc=json.dumps(g,separators=(',',':')).encode()
        doc+=b' '*(-len(doc)%4)
        dest.write_bytes(struct.pack('<4sIIII',b'glTF',2,28+len(doc)+len(data),len(doc),0x4e4f534a)+doc+struct.pack('<I4s',len(data),b'BIN\0')+data)
if __name__=='__main__':make(Path(sys.argv[1]))
