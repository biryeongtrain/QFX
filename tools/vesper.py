"""Vesper, sextant of the dying sun. All meshes generated in bind space, +Z forward."""
import math,random
from math import pi,sin,cos,sqrt
from functools import lru_cache
import numpy as np
from art import V,rx,ry,rz,sky,box,band,frustum,tau

# Clock values must agree with Requiem.Move. A sample in each beat is a real joint transform.
LENGTH=[16,74,62,86,88,92,200,100,104,88,124,94,140,150,108,76]
IMPACT=[0,42,30,51,54,58,170,0,65,28,40,62,116,44,70,44]
IRON=0; FIRE=1; CLOTH=2; GOLD=3; MAIL=4; IVORY=5; DUST=6; INSET=7; SMOKE=8; BLACK=9
iron='444453';steel='737076';deep='211e2a';bone='c3ac8c';gold='ac7546';polish='d09e60';warm='ff6434';white='ffe8b0';red='82242a'
# Pelvis, breastplate, face, upper arms, forearms, mace, hips, legs, mantle and reliquary.
P=[(0,2.68,0),(0,3.38,0),(0,5.18,.04),
   (-1.14,4.58,0),(-1.43,3.49,.12),(-1.54,2.49,.42),
   (1.14,4.58,0),(1.52,3.5,.11),(1.62,2.56,.4),
   (-.50,2.66,0),(-.75,1.50,.13),(.50,2.66,0),(.84,1.51,-.18),
   (.40,4.96,-.58),(.85,3.78,-.95),(1.3,2.64,-1.28),(1.72,1.52,-1.75),
   (0,5.29,-.84),(0,2.91,.72),(0,1.66,.78),(-1.54,2.49,.42),(-.75,.26,.13),(.84,.26,-.18)]
P=np.asarray(P,float)
PARENT=[-1,0,1,1,3,4,1,6,7,0,9,0,11,1,13,14,15,1,0,18,5,10,12]

from choreography import pose,strides,sprint

def animate(action,t):return pose(P,PARENT,action,t,LENGTH[action],IMPACT[action])

def rotpixels(R):
    trace=np.trace(R)
    if trace>0:
        w=math.sqrt(1+trace)/2
        q=np.array([(R[2,1]-R[1,2])/(4*w),(R[0,2]-R[2,0])/(4*w),(R[1,0]-R[0,1])/(4*w),w])
    else:
        k=np.argmax(np.diag(R));i=(k+1)%3;j=(k+2)%3
        q=np.zeros(4);q[k]=sqrt(1+R[k,k]-R[i,i]-R[j,j])/2
        q[i]=(R[k,i]+R[i,k])/(4*q[k]);q[j]=(R[k,j]+R[j,k])/(4*q[k])
        q[3]=(R[j,i]-R[i,j])/(4*q[k])
    k=np.argmax(abs(q))
    if q[k]<0:q=-q
    # Full turns should encode like zero. Keep roundoff off the half-texel boundary.
    q[abs(q)<1.e-12]=0.
    a,b,c=map(int,np.rint((np.delete(q,k)*sqrt(2)+1)*16383.5).clip(0,32767))
    bits=a|(b<<15)|(c<<30)|(int(k)<<45)
    return np.array(list(bits.to_bytes(6,'little')),np.uint8).reshape(2,3)

@lru_cache(None)
def motion():
    out=np.zeros((8*121+1,192,3),np.uint8)
    def place(row,b,x,bank=0):
        b+=bank*24
        v=np.rint(x*2048.+32768).astype(int)
        assert v.min()>=0 and v.max()<65536
        out[row,b*4+2]=v>>8;out[row,b*4+3]=v&255
    for b,v in enumerate(P):place(0,b,v)
    for code,length in enumerate(LENGTH):
        for frame in range(121):
            rot,d=animate(code,frame*length/120.)
            row=1+(code%8)*121+frame
            bank=code//8
            for b in range(len(P)):
                x=bank*96+b*4
                out[row,x:x+2]=rotpixels(rot[b])
                place(row,b,d[b],bank)
    return out

@lru_cache(None)
def path():
    a=motion()
    def decode(i,j,offset=0):
        row=a[1+(i%8)*121+j,(i//8)*96+2+offset:(i//8)*96+4+offset].astype(int)
        return list(map(int,row[0]*256+row[1]-32768))
    def sample(i,j):
        r,d=animate(i,LENGTH[i]*j/120.)
        rim=d[5]+r[5]@V(0,-4.45,0)
        return decode(i,j)+list(map(int,np.rint(rim*2048)))
    return [[sample(i,j) for j in range(121)] for i in range(16)]

# Leg windows in the free area immediately above the noise tile. Each distance
# has six joints x four RGB texels, and the same frame rate as the main clip.
GAIT=(9,10,11,12,21,22)
@lru_cache(None)
def stride_table(linked=False):
    out=np.zeros((363,288,3),np.uint8)
    for frame in range(121):
        t=16.*frame/120.
        R,D=sprint(P,PARENT,t,linked)
        for units in range(31):
            strides(P,D,R,t,units,linked)
            row=frame+(units//12)*121
            for j,b in enumerate(GAIT):
                x=24*(units%12)+j*4
                out[row,x:x+2]=rotpixels(R[b])
                v=np.rint(D[b]*2048.+32768).astype(int)
                assert v.min()>=0 and v.max()<65536
                out[row,x+2]=v>>8;out[row,x+3]=v&255
    return out

@lru_cache(None)
def running():
    # Shared cycle torso. Rows 400..520, columns 0..91 are below all
    # scene mesh records and outside the blue-noise/leg/bind tables.
    out=np.zeros((121,92,3),np.uint8)
    path=[]
    for i in range(121):
        R,D=sprint(P,PARENT,i*16./120,True)
        q=np.rint(D*2048.+32768).astype(int)
        assert q.min()>=0 and q.max()<65536
        for b in range(len(P)):
            out[i,b*4:b*4+2]=rotpixels(R[b])
        out[i,2::4]=q>>8;out[i,3::4]=q&255
        rim=D[5]+R[5]@V(0,-4.45,0)
        path.append(list(map(int,q[0]-32768))+list(map(int,np.rint(rim*2048))))
    return out,path

def signed(atlas):
    a=motion()
    atlas[0:a.shape[0],512:512+a.shape[1],:3]=a
    atlas[:363,704:992,:3]=stride_table()
    atlas[656:1019,704:992,:3]=stride_table(True)
    atlas[400:521,:92,:3]=running()[0]
    atlas[980,512:528,0]=LENGTH
    atlas[980,512:528,1]=IMPACT
    noise(atlas)
def noise(atlas):
    rng=np.random.default_rng(251)
    size=256
    y,x=np.mgrid[:size,:size]
    n=np.zeros((size,size,3))
    for f in (2,4,8,16,32,64,128,256):
        s=rng.random((f,f,3))
        xx=x*f/size;yy=y*f/size
        ix=xx.astype(int);iy=yy.astype(int)
        fx=(xx-ix)[...,None];fy=(yy-iy)[...,None]
        fx=fx*fx*(3-2*fx);fy=fy*fy*(3-2*fy)
        a=s[iy,ix]*(1-fx)+s[iy,(ix+1)%f]*fx
        b=s[(iy+1)%f,ix]*(1-fx)+s[(iy+1)%f,(ix+1)%f]*fx
        n+=(a*(1-fy)+b*fy)*f**np.array([-.68,-.36,-.08])
    n=(n-n.mean((0,1)))/n.std((0,1))
    atlas[400:656,704:960,:3]=np.clip(128+n*47,0,255).astype(np.uint8)

def lathe(m,b,c,rings,color,mat=IRON,sides=12,ratio=1,groove=0.,M=None,cap=True):
    rows=[]
    for h,r in rings:
        def point(i):
            a=tau*i/sides
            k=r*(1+groove*(i%2))
            p=V(sin(a)*k,h,cos(a)*k*ratio)
            return np.array(c)+(p if M is None else M@p)
        rows.append([point(i) for i in range(sides)])
    for u,v in zip(rows,rows[1:]):
        for i in range(sides):
            j=(i+1)%sides
            m.quad(u[i],u[j],v[j],v[i],color,mat,b)
    if cap:
        for i in range(0,sides,2):
            j=(i+1)%sides;k=(i+2)%sides
            for row,rev in [(rows[0],True),(rows[-1],False)]:
                a=[row[i],row[j],row[k]]
                if rev:a.reverse()
                m.quad(np.mean(row,axis=0),*a,color,mat,b)

def beam(m,a,b,r,col,mat=IRON,boneId=0,depth=1):
    a=np.array(a);b=np.array(b)
    u=b-a;h=np.linalg.norm(u);u/=h
    lateral=np.cross(u,V(1,0,0) if abs(u[0])<.88 else V(0,0,1))
    lateral/=np.linalg.norm(lateral)
    box(m,(a+b)*.5,(r,h,r*depth),col,mat,boneId,np.stack([lateral,u,np.cross(lateral,u)],axis=1))

def regent(m):
    rng=random.Random(810)
    # Leg armour floats over a separate dark textile layer and individual sollerets.
    for s,j in [(-1,9),(1,11)]:
        x=-.75 if s<0 else .84;z=.13 if s<0 else -.18
        lathe(m,j,(x*.88,0,z),[(1.28,.26),(1.77,.36),(2.52,.48),(2.8,.34)],deep,MAIL,10)
        lathe(m,j+1,(x,0,z),[(.23,.24),(.42,.29),(1.13,.35),(1.39,.27),(1.53,.39)],iron,IRON,12,1.12,.05)
        for y,r in [(.33,.31),(1.19,.35),(1.45,.386)]:
            lathe(m,j+1,(x,y,z),[(0,r),(.055,r+.014)],gold,GOLD,12,1.16,cap=False)
        lathe(m,j+1,(x,1.43,z+.26),[(-.30,.035),(-.04,.327),(.13,.30),(.42,.05)],steel,IRON,8,.74,.1)
        beam(m,(x,.38,z+.31),(x,1.49,z+.54),.055,polish,GOLD,j+1)
        for i in range(4):
            box(m,(x,.168-i*.013,z+.02+i*.206),(.611-i*.061,.31-i*.022,.5),steel if i%2 else iron,IRON,21+(s>0),rx(.11))
        for k in range(4):
            box(m,(x+s*.27,2.68-k*.19,z+.05),(.73,.32,.97),steel if k==0 else iron,IRON,j,rz(s*.12))
            box(m,(x+s*.27,2.57-k*.19,z+.05),(.748,.045,.99),gold,GOLD,j,rz(s*.12))
    lathe(m,0,(0,0,0),[(2.48,.74),(2.95,.91),(3.44,.68),(3.83,.78)],deep,MAIL,14,.78)
    for i in range(4):
        r=.86-.036*i
        lathe(m,0,(0,2.86+.16*i,0),[(0,r),(.17,r-.036),(.208,r+.006)],iron if i else gold,IRON if i else GOLD,12,.8,.08,cap=False)
    # The breast is a hollow reliquary, with paired ribs opening toward a small solar furnace.
    lathe(m,1,(0,0,0),[(3.31,.71),(3.75,.91),(4.47,1.12),(4.84,1.07),(5.08,.48)],iron,IRON,16,.67,.065)
    for s in [-1,1]:
        for i in range(5):
            h=3.58+i*.245
            points=[V(s*(.12+.038*i),h,.68+.032*i),V(s*.51,h+.13,.71),V(s*(.86+.05*i),h+.29,.36)]
            for a,b in zip(points,points[1:]):
                beam(m,a,b,.151,steel,IRON,1,1.22)
                beam(m,a+V(0,.071,.073),b+V(0,.071,.073),.034,gold,GOLD,1)
            if i<4:beam(m,points[0]+V(0,-.064,.056),points[1]+V(0,-.064,.056),.037,warm,FIRE,1)
    for radius,col,mat in [(.42,deep,BLACK),(.364,polish,GOLD),(.283,warm,FIRE),(.22,deep,BLACK),(.12,white,FIRE)]:
        lathe(m,1,(0,4.24,1.04-radius*.4),[(0,radius),(.065,radius*.95)],col,mat,14,.86,.05,rx(pi/2))
    for i in range(12):
        a=i*tau/12
        beam(m,(.38*sin(a),4.24+.38*cos(a),.952),(.58*sin(a),4.24+.58*cos(a),.85),.033,polish,GOLD,1)
    # Layered collar, pointed fluted sallet and a long porcelain face divided by a luminous slit.
    lathe(m,1,(0,5.02,0),[(-.25,.48),(-.1,.67),(.075,.73),(.24,.68)],deep,MAIL,16,.92)
    lathe(m,1,(0,5.13,0),[(0,.743),(.095,.715)],gold,GOLD,16,.92,cap=False)
    lathe(m,2,(0,5.56,.035),[(-.5,.24),(-.30,.41),(.19,.455),(.43,.35),(.715,.06)],deep,IRON,16,1.09,.08)
    for s in [-1,1]:
        for i in range(4):
            l=.034+i*.084;u=l+.084
            def cheek(x,y):return V(x*s,5.19+y+.59*x,.62-x*1.13+.055*sin(3*y))
            m.quad(cheek(l,0),cheek(u,0),cheek(u,.681-.12*i),cheek(l,.78-.12*i),bone if i<2 else steel,IVORY,2,twoside=True)
        beam(m,(s*.045,5.79,.596),(s*.47,5.91,.2),.082,polish,GOLD,2)
        beam(m,(s*.046,5.72,.608),(s*.35,5.79,.31),.051,white,FIRE,2)
        for i in range(3):
            x=.32+i*.063;z=.18-.19*i
            lathe(m,2,(s*x,5.68,z),[(0,.114),(.46,.068),(.79+.17*(2-i),.006)],gold,GOLD,6,.8,0,rz(-s*(.16+.089*i)))
    beam(m,(0,5.25,.624),(0,5.92,.642),.058,white,FIRE,2)
    beam(m,(0,5.88,.544),(0,6.48,.03),.11,gold,GOLD,2)
    # A fractured astrolabe with a missing wedge: its orbit is independent of the helmet.
    for k in range(13):
        a=k*tau/14
        for rad,col,mat,width in [(1.36,gold,GOLD,.078),(1.25,polish,GOLD,.021),(1.41,warm,FIRE,.018)]:
            band(m,(0,5.38,-.87),rad,width,col,mat,a+.012,a+.416,4,'xy',17)
        p=V(sin(a),cos(a),0)
        beam(m,p*1.27+V(0,5.38,-.87),p*(1.74 if k%2 else 1.53)+V(0,5.38,-.87),.046,polish,GOLD,17)
    for s,j in ((-1,3),(1,6)):
        # One cathedral-like shoulder is considerably larger than the other.
        size=1.15 if s<0 else .90
        lathe(m,j,(s*1.23,4.55,.02),[(-.92,.29),(-.4,.47),(.22,.48),(.53,.10)],deep,MAIL,12)
        for i in range(4):
            r=(.57+.096*i)*size
            off=(s*(1.29+.081*i),5.01-i*.217,0.)
            lathe(m,j,off,[(-.22,r),(-.04,.95*r),(.19,.57*r),(.24,.15*r)],iron if i%2 else steel,IRON,14,1,.06,rz(-s*.23),False)
            lathe(m,j,off,[(-.235,r+.03),(-.172,r+.025)],gold,GOLD,14,1,.062,rz(-s*.23),False)
        for k in range(5):
            z=.41-.21*k
            a=(1.48+.31*sin(.7*k))*s
            lathe(m,j,(a,4.96,z),[(0,.109),(.36,.056),(.70-.063*abs(k-2),.003)],polish,GOLD,6,1,0,rz(-s*.59))
        x=(-1.51 if s<0 else 1.59)
        lathe(m,j+1,(x,3.36,.23),[(-.84,.21),(-.42,.323),(.04,.38),(.27,.32)],iron,IRON,12,1.06,.085)
        for i in range(4):
            r=.25+.041*i
            lathe(m,j+1,(x,2.59+.238*i,.23),[(0,r),(.05,r+.028)],gold,GOLD,12,1.12,.05,cap=False)
        a=P[j+2]
        lathe(m,j+1,a,[(-.32,.14),(-.13,.309),(.16,.31),(.31,.17)],deep,MAIL,10)
        for i in range(4):
            box(m,a+V(-.17+.12*i,-.045,.223),(.103,.34,.145),steel,IRON,j+1,rx(.35))
    # Tapering and torn mantle strips, bound to a four-joint secondary chain.
    for strip in range(19):
        def point(u,t):
            x=(u/19-.5)*(1.96+2.22*t)+1.95*t
            return V(x,5.08-4.59*t,-.6-1.48*t-.21*cos(1.53*u)-.17*t*sin(u+t*2.4))
        end=.924+rng.random()*.146
        for i in range(12):
            v=i/12;w=(i+1)/12 if i!=11 else end
            b=13+min(3,i//3);j=min(16,b+1)
            mat=GOLD if strip in (1,17) else CLOTH
            col=gold if mat==GOLD else ('63202a' if strip%2 else '431c2d')
            m.quad(point(strip,v),point(strip+1,v),point(strip+1,w),point(strip,w),col,mat,b,j,i%3/3.,True)
    for i in range(9):
        def point(u,y):return V((u-4.5)*(.108+.062*y)+.12*y,2.96-2.49*y,.74+.08*sin(u*2.)+.11*y)
        for k in range(8):
            v=k/8;w=(k+1)/8 if k<7 else .93+.14*rng.random()
            m.quad(point(i,v),point(i+1,v),point(i+1,w),point(i,w),gold if i in (1,7) else red,GOLD if i in (1,7) else CLOTH,18+k//4,twoside=True)
    # Bell hammer. A split bronze bell cage with a white-hot hanging core.
    x,y,z=P[5]
    lathe(m,5,(x,y,z),[(-3.75,.09),(-.50,.095),(1.06,.103),(1.34,.035)],iron,IRON,10)
    for t in [-2.41,-2.23,-1.6,-.57,.41,.85,1.17]:
        lathe(m,5,(x,y+t,z),[(0,.14),(.085,.146)],gold,GOLD,10,cap=False)
    for ll,rr,mat,col in [(-4.2,.87,GOLD,polish),(-4.09,.79,IRON,iron),(-3.98,.76,FIRE,warm),(-3.02,.58,GOLD,gold),(-2.91,.50,FIRE,warm)]:
        lathe(m,5,(x,y+ll,z),[(0,rr),(.105,rr*.97)],col,mat,16,cap=False)
    lathe(m,5,(x,y,z),[(-4.02,.76),(-3.83,.62),(-3.33,.48),(-3.,.47),(-2.63,.14)],deep,IRON,16,1,.07,cap=False)
    for k in range(12):
        a=k*tau/12;u=V(sin(a),0,cos(a))
        beam(m,P[5]+u*.505+V(0,-3.,0),P[5]+u*.86+V(0,-4.2,0),.087,gold,GOLD,5)
        beam(m,P[5]+u*.85+V(0,-4.2,0),P[5]+u*.93+V(0,-4.52,0),.075,steel,IRON,5)
    lathe(m,20,P[5],[(-4.55,.06),(-4.25,.39),(-3.85,.42),(-3.74,.14)],white,FIRE,14)
    # Individual links fall from the free gauntlet.
    for i in range(14):
        c=P[8]+V(.16*sin(i*.25),-.22-i*.103,0)
        band(m,c,.094,.028,gold,GOLD,0,tau,7,'xy',8)
    lathe(m,8,P[8],[(-2.27,.023),(-1.90,.29),(-1.71,.31),(-1.49,.04)],gold,GOLD,10)
    lathe(m,8,P[8],[(-2.0,.31),(-1.80,.32)],warm,FIRE,10,cap=False)

def ground(m):
    # Radial topography is continuous at the playable lip. Outer ash dunes are purely visual.
    N=100
    def pt(i,r):
        a=i*tau/N
        h=0 if r<=22 else (r-22)*(.16*sin(a*8)+.09*cos(a*19+1.)+.075*sin(a*3)+.039*sin(r*2+a*23))
        return V(r*sin(a),.016+h,r*cos(a))
    for i in range(N):
        for u,v in zip([0,19.9,22,24,28,34,39,47,55],[19.9,22,24,28,34,39,47,55,61]):
            m.quad(pt(i,u),pt(i,v),pt(i+1,v),pt(i+1,u),'999999',DUST)
def marks(m):
    m.quad((-22,.044,22),(22,.044,22),(22,.044,-22),(-22,.044,-22),'ffffff')

def ruins(m):
    rng=random.Random(9125)
    def tint():return rng.choice(['3d3640','463e46','4f4647','373341','695953'])
    for i in range(20):
        a=(i+.5)*tau/20
        u=V(sin(a),0,cos(a));side=V(cos(a),0,-sin(a))
        anchor=(23.9+rng.random()*2.4)*u
        # Broken processional nave. Leave a sightline from spawn toward the black sun.
        h=rng.uniform(3.,13.)
        if i in (9,10):h=2.6
        if i==8:h=6.33
        if i in (7,12,2,17):h=16.
        def p(x,y,z=0):return anchor+x*side+V(0,y,0)+z*u
        for x in [-1,1]:
            lathe(m,0,p(x,-1),[(0,1.28),(1.63,1.25),(2.22,.9),(h+1,.657),(h+1.27,.898)],tint(),IRON,8,groove=.21)
            for y in [.8,1.3,h*.82,h]:
                lathe(m,0,p(x,y),[(0,1.02),(.24,1.0)],'827061',IRON,8,cap=False)
            if h>5:
                lathe(m,0,p(x,h+.19),[(0,.74),(.76,.56),(1.2,.42),(3+rng.random()*2,.025)],tint(),IRON,6)
                beam(m,p(x,1.15,-1.12),p(x,h*.82,-.81),.09,gold,GOLD)
                if i%3:beam(m,p(x,2.06,-.954),p(x,h*.79,-.76),.041,'f98442',FIRE)
        if i%2 and h>4.5:
            # Torn votive pennants and crosspieces.
            beam(m,p(-1.48,h-.29,-.9),p(1.48,h-.29,-.9),.18,gold,GOLD)
            for k in range(6):
                x=-.93+.31*k
                m.quad(p(x,h-.32,-.96),p(x+.31,h-.32,-.96),p(x+.31,h*.25+rng.random(),-1.1),p(x,h*.24+rng.random(),-1.1),red,CLOTH,twoside=True)
        if i in (1,5,8,11,14,18):
            for r in [2.08,2.43]:
                for k in range(24):
                    lo=(k+.03)*tau/24;hi=(k+.97)*tau/24
                    def dial(t,R):return p(R*sin(t),h*.68+R*cos(t),-1.35)
                    m.quad(dial(lo,r-.11),dial(hi,r-.11),dial(hi,r),dial(lo,r),polish,GOLD,twoside=True)
        for k in range(4):
            box(m,p(rng.uniform(-3,3),rng.uniform(-.05,.23),-1.4),(1.31,.55,.97),tint(),IRON,0,ry(a)@rz(rng.uniform(-.39,.39)))
    for k in range(90):
        a=rng.random()*tau;radius=rng.uniform(21.8,33.)
        c=V(radius*sin(a),-.51,radius*cos(a))
        M=ry(a+.4)@rz(rng.uniform(-.7,.7));h=rng.uniform(.9,3.1)
        box(m,c+M@V(0,h*.5,0),(.16,h,.064),steel,IRON,0,M)
        box(m,c+M@V(0,h-.46,0),(.79,.095,.125),gold,GOLD,0,M)
        box(m,c+M@V(0,h,0),(.21,.176,.165),bone,IVORY,0,M)
    for i in range(54):
        a=rng.random()*tau;r=rng.uniform(6.3,21.)
        p=V(r*sin(a),-.028,r*cos(a))
        box(m,p,(rng.uniform(.19,.81),.10,rng.uniform(.08,.42)),tint(),DUST,0,ry(a)@rz(.09))

def outer(m):
    # Tilted buttresses and the distant walls of an exhausted calendar city.
    rng=random.Random(1295)
    for i in range(58):
        a=i*tau/58
        r=rng.uniform(39,56)
        center=V(sin(a)*r,-4.,cos(a)*r)
        H=8+13*rng.random()+6*sin(a*7.2)
        if abs(a-pi)<.235:H=9+rng.random()*2
        M=ry(a)@rz(rng.uniform(-.37,.37))
        def at(x,y,z=0):return center+M@V(x,y,z)
        col=rng.choice(['443741','393340','554644','312939'])
        w=rng.uniform(1.19,2.39)
        lathe(m,0,center,[(0,w*1.31),(.77*H,w*1.2),(.85*H,w),(H,w),(H+.19,w*1.18),(H+w*2,.04)],col,BLACK,8,.95,.13,M)
        for s in [-1,1]:
            box(m,at(s*w,H*.43),(.54,H*1.08,1.12),col,BLACK,0,M)
            if H>15:
                lathe(m,0,at(s*w,H*.90),[(0,.46),(H*.35,.01)],col,BLACK,6,1,0.,M)
            if i%3==0:
                beam(m,at(s*w*.34,H*.66,-w*1.2),at(s*w*.34,H*.88,-w*1.09),.11,'ff9e49',FIRE)
    # Broken arch spans frame the vista.
    for a in [1.94,4.34,.13,5.5]:
        M=ry(a);origin=M@V(0,0,34)
        for sign in [-1,1]:
            foot=origin+M@V(sign*10.,-2.,0)
            lathe(m,0,foot,[(0,1.98),(3,1.63),(3.32,1.23),(8.72,.91),(9.1,1.33),(10,1.34)],'493d41',IRON,8,.95,.14,M)
            for y in (3.21,8.99,9.82):
                lathe(m,0,foot+V(0,y,0),[(0,1.37),(.085,1.36)],gold,GOLD,8,1,0,M,False)
            for s in [-1,1]:
                at=foot+M@V(0,4,s*1.5)
                box(m,at,(1.,9.,1.3),'473942',IRON,0,M@rx(-s*.23))
                lathe(m,0,foot+M@V(0,10,s*.85),[(0,.58),(.83,.46),(3.19,.02)],'362931',IRON,6)
        for k in range(24):
            if (k+int(a*10))%18 in (1,2,3):continue
            u=(k+.5)*pi/24
            T=M@rz(u)
            at=origin+M@V(cos(u)*10.,8+sin(u)*10,0)
            box(m,at,(1.36,1.25,1.1),'4f4043',IRON,0,T)
            box(m,at+T@V(-.59,0,-.54),(.11,1.18,.18),gold,GOLD,0,T)
    for k in range(114):
        a=rng.random()*tau
        if abs(a-pi)<.259:continue
        p=V(31*sin(a),rng.uniform(4,25),31*cos(a))
        size=rng.uniform(.09,.69)**2
        box(m,p,(size,size*1.6,size*2.7),'412e39',SMOKE,0,ry(a+1)@rx(k))

def seal(m):
    # Brass prayer standard. The chandelier moves above head height.
    for r in [1.10,1.27]:
        band(m,(0,.067,0),r,.045,white,1,n=32,plane='xz')
    for j in range(4):
        a=j*pi/2
        beam(m,V(cos(a)*1.31,.139,sin(a)*1.31),V(cos(a)*1.31,.58,sin(a)*1.31),.068,polish,GOLD)
    lathe(m,0,(0,0,0),[(2.91,.57),(3.20,.38),(3.71,.27),(3.92,.048)],gold,GOLD,10)
    lathe(m,0,(0,0,0),[(2.83,.59),(2.98,.59)],white,FIRE,10)
    lathe(m,0,(0,0,0),[(2.60,.076),(2.81,.205),(3.20,.05)],white,FIRE,8)
    for i in range(3):
        band(m,(0,3.45,0),1.05,.044,gold,3,i*tau/3+.20,i*tau/3+1.96,12,'xy')
    beam(m,(0,4.09,0),(0,7.6,0),.031,white,FIRE)



# The origin of the inner shock is the bell rim, not the boss pivot.
TRAVEL=[0,9,12,14,14,14,0,0,0,7,9,7,0,0,0,12]
@lru_cache(None)
def slam():
    row=path()[3]
    f=120*IMPACT[3]/LENGTH[3];i=int(f)
    return [round((row[i][k]*(i+1-f)+row[i+1][k]*(f-i))/2048.,6) for k in (3,5)]
def wave_constants():
    return ('const int E_TIMING[16]=int[16]('+','.join(map(str,IMPACT))+');\n'
            'const int E_TRAVEL[16]=int[16]('+','.join(map(str,TRAVEL))+');\n'
            'const vec2 E_SLAM=vec2('+','.join(map(str,slam()))+');\n')
