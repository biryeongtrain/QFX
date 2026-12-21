"""The sunken districts. Modular elevation in actual world space, with long axis along local X."""
from math import sin,cos,pi
from art import V,rx,ry,rz,box,tau
from vesper import beam,lathe,GOLD,FIRE,CLOTH
import random
ASH='534652';DARK='2d2836';STONE='74635b';COPPER='94604b';RIM='b69165';SLATE='372e42';TILE='603e42'
MASON=10;LANCET=11;SHINGLE=12;LEAD=13;GLASS=14

class Site:
    def __init__(self,a,r,floor=0,tilt=0):
        self.o=V(r*sin(a),floor,r*cos(a));self.M=ry(a)@rz(tilt)
    def __call__(self,x,y,z=0):
        return self.o+self.M@V(x,y,z)
    def box(self,m,x,y,z,w,h,d,color,mat=MASON):
        box(m,self(x,y,z),(w,h,d),color,mat,0,self.M)
    def ridge(self,m,x,y,z,w,h,d,col):
        # Slate pitched roof capped by triangular masonry gables.
        def p(i,j,k):return self(x+i*.5*w,y+h*j,z+k*d*(.075 if j else .5))
        for s in (-1,1):
            m.quad(p(-s,0,s),p(s,0,s),p(s,1,s),p(-s,1,s),col,SHINGLE)
            m.quad(p(s,0,s),p(s,0,-s),p(s,1,-s),p(s,1,s),ASH,MASON)
        m.quad(p(-1,1,-1),p(-1,1,1),p(1,1,1),p(1,1,-1),STONE,SHINGLE)
    def crown(self,m,x,y,z,w,h,col,style=0):
        courses=[[(0,w*1.14),(.12*h,w*.96),(.81*h,w*.21),(h,.026)],
                 [(0,w),(.14*h,w*1.07),(.40*h,w*.89),(.62*h,w*.49),(.67*h,w*.19),(h,.025)],
                 [(0,w),(.36*h,w*.69),(.42*h,w*.79),(.91*h,w*.067),(h,.017)]]
        lathe(m,0,self(x,y,z),courses[style],col,SHINGLE,8,1,.055,self.M,False)

def district(m):
    g=random.Random(70621)
    for ring,(count,radius,base) in enumerate([(56,34,2.1),(79,46,5.4),(106,57,10)]):
        for i in range(count):
            a=(i+g.uniform(-.36,.36))*tau/count
            cut=.53+.27*sin(a*3+ring*.44)+.17*sin(a*9.2)+.12*cos(a*16)
            elevation=base+max(.45,cut)*(2.5+5.2*ring)+g.uniform(-1.6,3.45)
            t=Site(a+g.uniform(-.018,.018),radius+g.uniform(-2.8,2.8),0,g.uniform(-.055,.055))
            depth=g.uniform(3.,6.7);w=g.uniform(2.65,5.32);h=elevation
            stone=g.choice([ASH,'5c5355','413b48','564043','483746',STONE])
            roof=g.choice([SLATE,DARK,'272735',TILE,'473943'])
            t.box(m,0,h/2-2,0,w,h+4,depth,stone,LANCET)
            t.ridge(m,0,h-.09,0,w+.26,g.uniform(1.28,3.68),depth+.47,roof)
            if i%3==0 or ring==0:
                t.box(m,0,h-.22,0,w+.32,.28,depth+.39,STONE)
                t.box(m,w*.31,h+1.,.64,.52,4,.62,stone)
            if i%7==1:
                H=g.uniform(1.33,5.8)
                t.box(m,-.32*w,h,.61,1.84,2*H,1.84,stone,LANCET)
                t.crown(m,-.32*w,h+H,.61,1.64,3.5+H*.55,SLATE,i%3)
    # A continuous broken curtain wall behind the nave, with recessed city gates.
    for i in range(40):
        a=tau*(i+.5)/40
        if i in (4,10,11,19,24,27,34):continue
        t=Site(a,30.68)
        h=2.25+1.3*sin(a*3)+1.1*sin(a*7.2)+g.random()*1.8
        t.box(m,0,h/2-2,0,5.05,h+4,1.65,ASH,LANCET)
        t.box(m,0,h-.16,-.05,5.14,.27,1.97,STONE)
        for x in (-1.8,-.55,.65,1.81):t.box(m,x,h+.28,-.66,.63,.63,.48,STONE)
        if i%3:
            t.box(m,1.9,h*.5,-.8,.36,h+.49,.91,STONE)
            t.box(m,1.9,h*.74,-1.27,.12,.37,.1,'ffa245',FIRE)
    # Uppermost band: compress distant villages in the mesh; reconstructed at 1.72x in the shader.
    for i in range(103):
        a=(i+g.random()*.65)*tau/103
        t=Site(a,g.uniform(50.1,59))
        top=13.3+4.54*sin(3*a)+2.9*sin(10*a)+g.uniform(-3.7,3.02)
        if abs(a-2.87)<.2:top*=.58
        w=g.uniform(1.43,2.98)
        t.box(m,0,top*.5,0,w*1.64,top,w*1.65,DARK,21)
        lathe(m,0,t(0,top,0),[(0,1.36*w),(g.uniform(2.4,11),.014)],SLATE,22,6,1.,.1,t.M,False)

def vault(m,t,x,y,z,width,height,col,thick):
    # Pointed archivolt: two cubic ribs converge at the keystone.
    for sign in (-1,1):
        def point(k):return t(x+sign*width*(1.-k*k)*.5,y+height*(k*1.14-.14*k*k),z)
        for j in range(6):
            a=point(j/6);b=point((j+1)/6)
            beam(m,a,b,thick,col,MASON,0,1.57)

def abbey(m,t,style):
    # Cruciform hall with oculus, porch, uneven lantern towers and flying braces.
    h=[13.,15.,10.,17.][style]
    t.box(m,0,h/2-2,0,13,h+4,8,ASH,LANCET)
    t.ridge(m,0,h-.17,0,13.5,5.3,8.7,SLATE)
    t.box(m,0,6.,-4.15,6.45,17.,.71,DARK,LEAD)
    t.box(m,0,6.08,-4.63,4.5,12.08,.31,SLATE,LANCET)
    t.box(m,0,9.44,-4.87,4.92,4.96,.19,'96423b',GLASS)
    vault(m,t,0,10.,-4.96,6.33,5.93,STONE,.44)
    for s in (-1,1):
        x=s*5.2
        H=h+[1.8,3.7,6.3,2.2][style]+s*2.29
        t.box(m,x,H/2-2,-3.26,3.56,H+4,4.3,ASH,LANCET)
        for j in (-1,1):
            u=x+j*1.64
            t.box(m,u,H*.5,-5.48,.48,H+.66,.73,STONE)
            t.crown(m,u,H+.26,-5.5,.46,4.11,SLATE)
        for y in (.59*H,.84*H,H):
            t.box(m,x,y,-3.13,4.24,.53,5.13,STONE)
        t.crown(m,x,H+.23,-3.26,2.72,6.68+style,SLATE,(style+1)%3)
        t.box(m,x,H+7.12+style,-3.26,.115,3.4,.14,COPPER,GOLD)
        t.box(m,x,H+7.85+style,-3.26,1.26,.115,.16,RIM,GOLD)
        for z in [-3.,2.1]:
            k=s*10.8
            t.box(m,k,h*.33,z,1.36,h*.66+1.,1.46,ASH)
            t.crown(m,k,h*.66+.5,z,1.16,5.11,DARK)
            beam(m,t(k,h*.66,z),t(x,h*.95,z),.71,STONE,MASON,0,1.24)
            vault(m,t,s*8.7,h*.34,z,3.88,h*.38,ASH,.55)
    t.box(m,0,10,2.03,7.,20.,8.,ASH,LANCET)
    t.crown(m,0,20,2.03,5.55,12.75,SLATE,style%3)
    for s in [-1,1]:
        t.box(m,3.14*s,16,1.1,1.18,12.,1.12,STONE,LANCET)
        t.crown(m,3.14*s,22.,1.1,1.17,5.33,SLATE)

def citadel(m):
    for i,(a,r) in enumerate([(2.26,39.8),(3.72,42.6),(.72,40.9),(4.98,40.1)]):
        abbey(m,Site(a,r,0,(-.047 if i==2 else .009)),i)
    # An elevated broken viaduct links the districts and frames the black sun.
    for i in range(26):
        if i in (0,1,2,7,8,9,15,19,20,21):continue
        a=(i+.5)*tau/26.
        t=Site(a,42.7)
        y=6.6+2.54*sin(a*2.)
        for sign in [-1,1]:
            t.box(m,sign*5.13,(y-2)*.5,0,1.46,y+4.,2.5,ASH)
            t.box(m,sign*5.13,y,0,1.89,.5,2.91,STONE)
        vault(m,t,0,y,0,10.,4.66,STONE,1.05)
        t.box(m,0,y+5.18,0,10.81,.64,3.32,ASH)
        t.box(m,0,y+5.66,-1.53,10.73,.34,.29,COPPER)
        for dx in (-5.,-2.5,0.,2.5,5.):
            t.box(m,dx,y+6.25,-1.5,.36,1.32,.42,STONE)
    # Lighthouse, lunar observatory, and sections of the fallen wall.
    for i,a in enumerate((.05,1.41,3.25,4.32,5.71)):
        t=Site(a,50.32,-2.,(-.084 if i==3 else .039))
        h=[22,30,16,24,31][i]
        lathe(m,0,t.o,[(0,4.32),(h-7,3.33),(h-6.6,4.23),(h-6.,4.4),(h-5.,3.89),(h,3.5)],ASH,LANCET,12,1,.11,t.M,False)
        t.crown(m,0,h,0,4.62,11.37,SLATE,1)
        for z in (h-6.43,h-.29):
            lathe(m,0,t(0,z,0),[(0,4.26),(.27,4.38)],RIM,GOLD,12,1.,0.,t.M,False)
        for k in range(6):
            x=3.5*sin(k*tau/6);z=3.5*cos(k*tau/6)
            t.box(m,x,h-2.9,z,.42,7.33,.5,STONE)
            t.crown(m,x,h+.71,z,.7,3.,DARK)

