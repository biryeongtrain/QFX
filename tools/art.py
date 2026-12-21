"""Original geometry for Rainfall at the Meridian. Units are blocks. Y is up, +Z faces the gallery."""
import numpy as np
from math import pi,sin,cos,sqrt
from functools import lru_cache
V=lambda *p:np.array(p,dtype=float)
tau=2*pi
ink='102332';slate='284251';edge='56727b';bronze='ac713e';gold='ebb968';glow='ffcb72';aqua='75ffe9';cloth='6c2030'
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
def sky(m):
    for a,b,c,d in [
        ((-1,-1,-1),(1,-1,-1),(1,1,-1),(-1,1,-1)),
        ((-1,-1,1),(-1,-1,-1),(-1,1,-1),(-1,1,1)),
        ((1,-1,-1),(1,-1,1),(1,1,1),(1,1,-1)),
        ((1,-1,1),(-1,-1,1),(-1,1,1),(1,1,1)),
        ((-1,1,-1),(1,1,-1),(1,1,1),(-1,1,1)),
        ((-1,-1,1),(1,-1,1),(1,-1,-1),(-1,-1,-1))]:
        m.quad(a,b,c,d,'ffffff')
def water(m):
    # Keep water under the perimeter but avoid the large portion under the solid dais.
    for x1,x2,z1,z2 in [(-18,-2.92,-19,16),(2.92,18,-19,16),(-2.92,2.92,-19,-17.95),(-2.92,2.92,14.95,16)]:
        m.quad((x1,-.19,z2),(x2,-.19,z2),(x2,-.19,z1),(x1,-.19,z1),'163448')
def arena(m):
    for near,far in [(15,4.80),(-4.80,-18)]:
        m.quad((-3,.011,near),(3,.011,near),(3,.011,far),(-3,.011,far),'203642',4)
    for i in range(64):
        a=i*tau/64;b=(i+1)*tau/64
        m.quad((0,.019,0),(5.75*cos(a),.019,-5.75*sin(a)),(5.75*cos(b),.019,-5.75*sin(b)),(0,.019,0),'1f394a',4)
        m.quad((5.75*cos(a),-.6,-5.75*sin(a)),(5.75*cos(a),.02,-5.75*sin(a)),(5.75*cos(b),.02,-5.75*sin(b)),(5.75*cos(b),-.6,-5.75*sin(b)),bronze,0,twoside=True)
    for side in [-1,1]:
        for z in [5.5,8.8,12.1,-5.5,-8.8,-12.1]:
            x=side*3.16
            for y,r,h,col,shade in [(-.3,.41,.42,ink,0),(.12,.29,.15,bronze,0),(.27,.195,.64,ink,0),(.91,.31,.09,gold,0),(1,.23,.5,glow,1),(1.5,.37,.12,bronze,0),(1.62,.18,.17,ink,0)]:
                frustum(m,(x,y,z),r,r*.94,h,col,shade,n=6)
            for dx in [-.12,.12]:box(m,(x+dx,1.24,z+.17),(.034,.52,.04),ink)
def hall(m):
    # The circular astrolabe and asymmetrical radial ticks at the far end.
    for z in [-12.3,13.7]:
        for r,w,col,mat in [(6.96,.41,ink,0),(6.61,.075,gold,1),(6.39,.13,bronze,0),(6.1,.028,glow,1),(5.52,.022,gold,1),(5.38,.05,gold,0)]:
            band(m,(0,3.15,z),r,w,col,mat,0,tau,72)
        for i in range(64):
            a=i*pi/32
            length=.68 if i%8==0 else .34 if i%2==0 else .13
            box(m,(5.83*cos(a),3.15+5.83*sin(a),z+.03), (length,.038 if i%8 else .12,.08),gold,1,rot=rz(a))
    for side in [-1,1]:
        for z in [-14,-8,-2,4,10]:
            x=side*9.4
            for y,r1,r2,h,col,shade in [(-.6,1.7,1.53,1.22,ink,0),(.62,1.48,1.35,.18,gold,0),(.8,1.36,1.13,.68,slate,0),(1.48,1.15,1.1,.12,bronze,1),(1.6,1,.82,6.4,ink,0),(8,1.16,1.27,.32,bronze,0),(8.32,1.28,1.8,1.16,slate,0),(9.48,1.8,1.79,.16,gold,0),(9.64,1.74,1.12,1.5,ink,0),(11.14,1.12,.08,4.2,slate,0)]:
                frustum(m,(x,y,z),r1,r2,h,col,shade,n=8,cap=h<1)
            for dx in [-.49,.49]:
                box(m,(x+dx,4.8,z+.83),(.09,6.3,.1),bronze)
                box(m,(x+dx,4.8,z+.89),(.036,5.94,.05),glow,1)
            box(m,(x,5,z+.94),(.47,4.42,.15),'ff9d42',1)
            for yy in [2.8,3.0,4.91,5.08,7.08,7.24]:box(m,(x,yy,z+1.0),(.62,.08,.13),ink)
            box(m,(x,9.8,z+2.9),(1.5,1.3,6.2),slate)
            box(m,(x-side*.8,9.25,z+2.9),(.085,.1,6.2),gold,1)
            # Long, ragged cloth with pendant gold sigil
            u=x-side*2.03
            box(m,(u,8.25,z),(2.9,.12,.14),bronze)
            for k in range(9):
                x0=u-.67+k*.15;x1=x0+.15
                bot=3.7+.12*abs(k-4)+.08*sin(k*4)
                m.quad((x0,bot,z),(x1,bot,z),(x1,8.2,z),(x0,8.2,z),cloth if k not in(0,8) else bronze,2,twoside=True)
            box(m,(u,6.7,z+.18),(.56,.56,.05),gold,1,rot=rz(pi/4))
            box(m,(u,6.7,z+.21),(.43,.43,.06),ink,0,rot=rz(pi/4))
            box(m,(u,6.7,z+.25),(.075,1.36,.04),glow,1)
        for z in [-16.3,14.6]:
            x=side*6.4
            box(m,(x,5,z),(2.3,11,2.4),ink)
            for w,y in [(2.7,1),(2.45,2),(2.65,9.5),(3.1,10.1)]:
                box(m,(x,y,z),(w,.23,w),bronze)
            for dx in [-.63,0,.63]:box(m,(x+dx,6,z+1.22),(.19,6,.16),'ffac52',1)
            frustum(m,(x,10.5,z),2,.02,7,slate,n=8)
            for dx in [-1.16,1.16]:frustum(m,(x+dx,10.34,z+1),.54,.018,3.71,bronze,n=6)
    for z in [-15.8,14.9]:
        box(m,(0,.46,z),(12,.9,2.4),ink)
        box(m,(0,.96,z),(12,.095,2.45),gold,1)
        for x in [-4.2,-2.7,2.7,4.2]:
            box(m,(x,2,z),(.31,4,.32),bronze)
            frustum(m,(x,4,z),.45,.03,1.3,glow,1,n=6)
    # Arcade behind the pillars screens the physical perimeter, while an open clerestory frames the sky.
    for s in [-1,1]:
        for x in range(-14,15,2):
            box(m,(x,1.28,14.13*s),(1.97,3.8,.61),ink)
            box(m,(x,3.17,14.13*s),(2,.075,.66),bronze)
            box(m,(x,1.26,14.13*s),(.126,3.85,.86),slate)
            if x%4==0:box(m,(x,2.34,14.13*s),(.23,1.36,.93),glow,1)
        for z in range(-14,15,2):
            box(m,(s*12.57,1.32,z),(.52,3.5,1.96),ink)
            box(m,(s*12.57,3.1,z),(.62,.08,2),bronze)
            box(m,(s*12.57,5.54,z),(.7,6.83,.31),slate)
    # Sparse low relief, multiple silhouette layers in the distance
    rng=np.random.default_rng(45)
    for i in range(42):
        a=(i+.1)*tau/42
        r=rng.uniform(23,38);x=r*cos(a);z=r*sin(a)
        h=rng.uniform(5,16)
        if abs(x)<6: h=3
        box(m,(x,h/2-1,z),(3,h,3),slate)
        frustum(m,(x,h-1,z),2.25,.04,rng.uniform(2,7),ink,n=5,cap=False)
        for dx in [-.65,.1,.85]:
            box(m,(x+dx,h-3,z+1.52),(.11,1.8,.11),glow,1)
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

@lru_cache
def bake_sky(probe=False):
    # Six radial captures. Derive the distant peaks, water reflections, lantern lanes and eclipse sky procedurally.
    side=320
    out=np.zeros((640,960,4),np.uint8)
    Y,X=np.mgrid[:side,:side];u=(X+.5)/side*2-1;v=(Y+.5)/side*2-1
    one=np.ones_like(u)
    rng=np.random.default_rng(263)
    lut=rng.random((256,256))
    def sat(x):return np.clip(x,0,1)
    def noise(x,y):
        a=np.floor(x).astype(int);b=np.floor(y).astype(int)
        dx=x-a;dy=y-b;dx=dx*dx*(3-2*dx);dy=dy*dy*(3-2*dy)
        return (1-dy)*(lut[b%256,a%256]*(1-dx)+lut[b%256,(a+1)%256]*dx)+dy*(lut[(b+1)%256,a%256]*(1-dx)+lut[(b+1)%256,(a+1)%256]*dx)
    for face,vec in enumerate([(one,-v,-u),(-one,-v,u),(u,one,v),(u,-one,-v),(u,-v,one),(-u,-v,-one)]):
        x,y,z=vec/np.sqrt(1+u*u+v*v)
        el=y
        ax=np.arctan2(x,-z);az=32*(ax/pi+1)
        cloud=sum((.55**i)*noise(az*.8*2**i,(el*7+.21*np.cos(az))*2**i) for i in range(6))
        horizon=sat((.86-abs(el-.06))*1.19)
        s=sat(.13+cloud*.83-.53)
        rgb=V(6,13,33)+horizon[...,None]**2*V(29,85,113)
        rgb+=((s-.4)*horizon)[...,None]*V(62,84,99)
        rgb+=np.exp(-((el-.1)*9)**2)[...,None]*V(38,35,18)
        radial=np.sqrt((x-.0)**2+(y-.323)**2+(z+.9464)**2)
        rgb+=np.exp(-radial*5.1)[...,None]*V(45,66,62)
        rgb+=np.exp(-abs(radial-.128)*56)[...,None]*V(131,137,107)
        rgb[radial<.12]=V(17,39,59)+(cloud[radial<.12])[:,None]*V(20,24,34)
        stars=(rng.random(x.shape)>.997)&(el>.3)
        rgb[stars]+=V(72,87,88)
        for layer in range(3):
            crest=.235-layer*.078+.16*(noise(az*(1+layer*.53),el*.41+layer*7)-.42)+.065*noise(az*5,el*2+layer*5)+.035*noise(az*23,el)
            crest-=.273*np.exp(-(ax/.48)**2)
            m=el<crest
            col=V(49,92,109)-layer*V(13,19,20)
            rgb[m]=col+np.exp(-abs(el[m]-.034)*7)[:,None]*V(37,54,53)
        sl=out[(face//3)*side:(face//3+1)*side,(face%3)*side:(face%3+1)*side]
        sl[:,:,:3]=rgb.clip(0,255).astype('uint8')
        sl[:,:,3]=255
    return out
def environment(atlas):
    atlas[176:816,:960]=bake_sky(False)
