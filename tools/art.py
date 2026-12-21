"""Built-in warden rig. Units are blocks. Y is up, +Z is forward."""
import numpy as np
from math import pi,sin,cos,sqrt
from functools import lru_cache
V=lambda *p:np.array(p,dtype=float)
tau=2*pi
bronze='ac713e';gold='ebb968';aqua='75ffe9';cloth='6c2030'
def box(m,c,s,color,mat=0,b=0,rot=None,b2=0,w=0):
    xyz=np.array([[-1,-1,-1],[1,-1,-1],[1,1,-1],[-1,1,-1],[-1,-1,1],[1,-1,1],[1,1,1],[-1,1,1]])*(np.array(s)/2)
    if rot is not None:xyz=xyz@rot.T
    xyz+=c
    for idx in [[4,5,6,7],[1,0,3,2],[0,4,7,3],[5,1,2,6],[3,7,6,2],[0,1,5,4]]:
        m.quad(*xyz[idx],color,mat,b,b2,w)
def frustum(m,c,r1,r2,h,color,mat=0,b=0,n=8,ratio=1,cap=True):
    x,y,z=c
    def ring(r,Y):
        return [V(x+sin((i+.5)*tau/n)*r,Y,z+cos((i+.5)*tau/n)*r*ratio) for i in range(n)]
    a=ring(r1,y);d=ring(r2,y+h)
    for i in range(n):
        j=(i+1)%n
        m.quad(a[i],a[j],d[j],d[i],color,mat,b)
        if cap and i%2==0:
            m.quad(V(x,y+h,z),d[i],d[j],d[(i+2)%n],color,mat,b)
            m.quad(V(x,y,z),a[(i+2)%n],a[j],a[i],color,mat,b)
def band(m,c,r,width,color,mat=1,start=0,end=tau,n=64,plane='xy',b=0):
    def point(a,R):
        return np.array(c)+(V(cos(a)*R,sin(a)*R,0) if plane=='xy' else V(cos(a)*R,0,-sin(a)*R))
    for i in range(n):
        u=start+(end-start)*i/n;v=start+(end-start)*(i+1)/n
        m.quad(point(u,r-width),point(u,r),point(v,r),point(v,r-width),color,mat,b,twoside=plane=='xy')
def rz(a):
    return np.array([[cos(a),-sin(a),0],[sin(a),cos(a),0],[0,0,1.]])
def rx(a):
    return np.array([[1.,0,0],[0,cos(a),-sin(a)],[0,sin(a),cos(a)]])
def ry(a):
    return np.array([[cos(a),0,sin(a)],[0,1.,0],[-sin(a),0,cos(a)]])
# The sentinel. Bone 0 is the cuirass, bone 10 is the sword socket.
P=np.array([(0,1.48,0),(0,2.78,0),(-.67,2.53,0),(-.86,1.97,.08),(.67,2.53,0),(.86,1.97,.08),
    (-.31,1.5,0),(-.5,.79,.16),(.31,1.5,0),(.54,.79,-.15),(-.86,1.53,.42),
    (-.3,2.55,-.33),(.3,2.55,-.33),(-.43,1.52,0),(.43,1.52,0)])
parent=[-1,0,0,2,0,4,-1,6,-1,8,3,0,0,0,0]
def actor(m):
    metal='28465a';pale='86a6ae';silk='123849';dark='0e1929';trim='d59948';light='f8ce83'
    def plate(y,r1,r2,h,c,b=0,mat=0,x=0,z=0,ratio=.71,n=8):
        frustum(m,(x,y,z),r1,r2,h,c,mat,b,n,ratio)
    plate(1.36,.47,.43,.56,dark)
    for i in range(4):plate(1.48+i*.142,.5+i*.031,.45+i*.031,.145,metal)
    plate(2,.57,.88,.58,metal,ratio=.64)
    plate(2.58,.86,.47,.18,pale,ratio=.64)
    plate(2.72,.48,.43,.15,trim)
    for side in [-1,1]:
        for i in range(3):
            box(m,(side*(.32-i*.035),2.44-i*.16,.503-i*.041),(.62,.071,.082),light if i==0 else trim,0,0,rz(side*.48))
        box(m,(side*.31,1.61,.335),(.36,.13,.15),trim,0,0,rz(side*.15))
    for y,s,col,depth in [(2.28,.386,trim,.554),(2.28,.294,dark,.587),(2.28,.194,aqua,.621),(1.64,.19,light,.41)]:
        box(m,(0,y,depth),(s,s,.07),col,int(col==aqua),0,rz(pi/4))
    # helmet: a narrow luminous visor under a gold-edged crown
    plate(2.8,.3,.445,.39,dark,1,ratio=.95)
    plate(3.19,.468,.36,.36,metal,1,ratio=.96)
    plate(3.54,.36,.06,.18,trim,1,ratio=.96)
    plate(3.15,.461,.473,.07,trim,1,ratio=.97)
    box(m,(0,3.12,.394),(.6,.053,.084),aqua,1,1)
    box(m,(0,3.32,.43),(.085,.46,.084),light,0,1)
    for s in [-1,1]:
        box(m,(s*.285,3.003,.324),(.146,.36,.15),metal,0,1,rz(-s*.19))
        box(m,(s*.217,3.28,.42),(.45,.092,.09),light,0,1,rz(s*.32))
        for i in range(5):
            w=.18-i*.029
            box(m,(s*(.4+.075*i),3.38+.117*i,-.04-.085*i),(w,.21,w*1.21),trim if i<3 else light,0,1,rz(-s*(.62-i*.11))@rx(-.58))
        # pauldron scales, gloves and flared greaves
        b=2 if s<0 else 4
        for i in range(3):
            plate(2.22+i*.16,.37-i*.013,.33-i*.03,.196,metal if i<2 else pale,b,x=s*(.81-.032*i),ratio=.99)
            plate(2.23+i*.16,.385-i*.014,.38-i*.014,.045,trim,b,x=s*(.81-.032*i),ratio=1)
        for i in range(3):
            box(m,(s*(.7+.13*i),2.75-i*.042,-.076),(.099,.43,.19),light if i==0 else trim,0,b,rz(-s*(.3+i*.24)))
        box(m,(s*.8,2.158,.035),(.34,.52,.35),dark,0,b)
        box(m,(s*.854,1.756,.245),(.39,.615,.396),metal,0,b+1,rx(-.62),b,.1)
        box(m,(s*.86,1.57,.386),(.409,.098,.432),trim,0,b+1,rx(-.62))
        box(m,(s*.86,1.49,.435),(.3,.29,.32),dark,0,b+1)
        b=6 if s<0 else 8
        x,y,z=P[b+1]
        box(m,(s*.412,1.1,z*.54),(.43,.83,.48),dark,0,b)
        box(m,(x,.49,z),(.41,.73,.43),metal,0,b+1)
        for y in [.22,.64,.83]:box(m,(x,y,z),(.46,.068,.476),trim,0,b+1)
        box(m,(x,.77,z+.24),(.28,.28,.085),pale,0,b+1,rz(pi*.25))
        box(m,(x,.163,z+.107),(.48,.27,.74),dark,0,b+1)
        box(m,(x,.204,z+.346),(.47,.15,.31),bronze,0,b+1)
        for i in range(3):
            box(m,(s*(.612-i*.039),.94+i*.20,.01),(.158,.31,.69),metal,0,13+(s>0),rz(s*.24))
            box(m,(s*(.64-i*.039),.829+i*.20,.015),(.18,.049,.731),trim,0,13+(s>0),rz(s*.24))
        for i in range(4):
            u0=s*(.02+.184*i);u1=u0+s*.188
            m.quad((u0*1.52,.31+i*.095,-.886),(u1*1.52,.32+i*.09,-.91),(u1,2.62,-.3),(u0,2.62,-.3),cloth if i<3 else trim,2,11+(s>0),twoside=True)
    for i in range(3):plate(2.69+i*.076,.59-i*.036,.55-i*.035,.095,cloth)
    a=P[10]
    def blade(offset,scale,c,mat=0):box(m,a+np.array(offset)*[1,1,.874103793],np.array(scale)*[1,1,.874103793],c,mat,10)
    blade((0,0,0),(.106,.106,1.24),dark)
    blade((0,0,-.55),(.166,.166,.165),light)
    blade((0,0,.26),(.86,.137,.162),trim)
    blade((0,0,.291),(.25,.222,.25),aqua,1)
    blade((0,0,1.5),(.243,.095,2.35),pale)
    blade((0,0,1.5),(.093,.14,2.4),aqua,1)
    for sign in [-1,1]:
        blade((sign*.127,0,1.52),(.037,.068,2.41),'e4ffff',1)
        blade((sign*.342,0,.366),(.08,.105,.331),gold)
    for j in range(5):
        blade((0,0,2.67+.061*j),(.283-.054*j,.102-.019*j,.07),aqua,1)
def smooth(a,b,t):
    u=max(0,min(1,(t-a)/(b-a)));return u*u*(3-2*u)
def pose(t):
    inhale=sin(t*tau/60)
    wind=smooth(47,63,t)-smooth(63,68,t)
    follow=smooth(62,69,t)-smooth(72,92,t)
    hit=smooth(63,68,t)-smooth(68,76,t)
    R=[np.eye(3) for _ in P]
    R[0]=ry(.14-.62*wind+.58*follow)@rx(.04*inhale-.11*wind+.16*follow)
    R[1]=ry(-.13+.39*wind-.28*follow)@rx(.055+.022*inhale)
    R[2]=rz(-.18-.69*wind+.73*follow)@rx(-.38-.96*wind-.63*follow)
    R[3]=rx(-.15-.57*wind-.12*follow)
    R[4]=rz(.21+.74*wind)@rx(-.08+.42*follow)
    R[5]=rx(-.45-.43*wind)
    R[11]=rx(.135+.09*inhale+.34*follow)@rz(-.19)
    R[12]=rx(.245-.06*inhale+.24*wind)@rz(.22)
    R[13]=rz(-.14*wind)
    R[14]=rz(.13*follow)
    B=P.copy()
    B[0,1]+=.027*inhale-.121*wind-.1*follow
    for i,p in enumerate(parent):
        if p>=0:
            B[i]=B[p]+R[p]@(P[i]-P[p])
            R[i]=R[p]@R[i]
    # World-space sword socket. The point of impact comes from the same pose as the blade.
    aim=ry(-1.05-1.22*wind+1.62*follow)@rx(.34-1.82*wind+.12*follow)
    target=V(1.55,.06,2.1)-B[10];target/=np.linalg.norm(target)
    d=aim[:,2]*(1-hit)+target*hit
    d/=np.linalg.norm(d)
    right=np.cross(V(0,1,0),d);right/=np.linalg.norm(right)
    R[10]=np.stack([right,np.cross(d,right),d],axis=1)@rz(.75)
    # A hit alignment curve accounts for the different lengths of the final extension.
    return np.array(R),B
def quat(M):
    x,y,z=M
    vals=np.array([1+x[0]-y[1]-z[2],1-x[0]+y[1]-z[2],1-x[0]-y[1]+z[2],1+x[0]+y[1]+z[2]])
    k=vals.argmax()
    Q=np.array([[vals[0],x[1]+y[0],x[2]+z[0],z[1]-y[2]],[x[1]+y[0],vals[1],y[2]+z[1],x[2]-z[0]],[x[2]+z[0],y[2]+z[1],vals[2],y[0]-x[1]],[z[1]-y[2],x[2]-z[0],y[0]-x[1],vals[3]]])[k]
    Q/=np.linalg.norm(Q)
    v=np.rint((np.delete(Q,k)*sqrt(2)+1)*16383.5).clip(0,32767).astype(np.int64)
    bits=int(v[0]|(v[1]<<15)|(v[2]<<30))|(int(k)<<45)
    return np.array([(bits>>(8*i))&255 for i in range(6)]).reshape(2,3)
@lru_cache
def timeline():
    out=np.zeros((242,64,3),np.uint8)
    for f in range(242):
        R,B=pose(max(0,(f-1)*.5))
        for i,r in enumerate(R):
            if f:out[f,4*i:4*i+2]=quat(r)
            xyz=np.rint((B[i] if f else P[i])*4096+32768).astype(int)
            out[f,4*i+2]=xyz>>8;out[f,4*i+3]=xyz&255
    return out
def animate(atlas):
    atlas[240:482,:64,:3]=timeline()
