"""Vesper's raid-only belt: four hotkeys, two live gauges and a die-struck role seal.

All dimensions are logical GUI pixels. The action-bar font baseline is H-65.
The opaque field occupies H-61 through the bottom, including the nine native cells.
"""
from math import cos, sin, pi
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from lettering import Plate, face, diamond, star, mix, overlay, GOLD, IVORY, MINT, ICE, INK

WIDTH, HEIGHT, SCALE = 264, 62, 4
COPPER = (142, 94, 52)
UMBER = (66, 42, 28)
BLUE = (124, 192, 252)
BLOOD = (252, 95, 65)
ASH = (153, 146, 143)
ROLES = {
    'blade': ('칼날','서약의 장검','단죄',(255,151,86)),
    'guard': ('수문','종루의 철퇴','결계',(134,202,255)),
    'cantor': ('성가','새벽의 음차','화음',(103,238,202)),
}
KEYS = ('attack','roll','skill','flask')
CENTERS = (165,186,207,228)

def etch(p, x, y, r, light, dark=INK, thickness=2):
    """Split the circumference into lit and shaded arcs, like a chamfered bezel."""
    b=((x-r)*4,(y-r)*4,(x+r)*4,(y+r)*4)
    for a in range(0,360,15):
        t=.5+.5*cos((a+125)*pi/180)
        p.d.arc(b,a,a+16,mix(dark,light,t),thickness)

def ray(p,x,y,r0,r1,angle,col,w=1):
    u,v=cos(angle),sin(angle)
    p.stroke(col,(x+r0*u,y+r0*v),(x+r1*u,y+r1*v),w=w)

def lightmap(size,seed,metal):
    w,h=size
    y,x=np.indices((h,w))
    rng=np.random.default_rng(seed)
    grain=rng.normal(0,1.5,(h,w))+rng.normal(0,1.2,(h,1))
    # Very low-contrast damask and hammered slate in the shadow of the rails.
    grain+=np.sin(x*.086+y*.175)*np.sin(y*.175-x*.086)*2.9
    a=4+10*np.exp(-((y-72)/72)**2)+grain
    rgb=a[:,:,None]+np.array((14,11,14))+np.sin(y*.037)[:,:,None]*np.array((3,1,-2))
    for cx in (126,527,928):
        rgb+=np.exp(-((x-cx)**2+(y-135)**2)/13000)[:,:,None]*np.array(metal)*.062
    return Image.fromarray(rgb.clip(0,255).astype('uint8'))

def die(p,role):
    _,_,_,color=ROLES[role]
    x,y=132,33
    # Pierced outer band, individually graduated sun rays, stepped rim.
    p.ring(x,y,24.5,(16,13,18),COPPER,2)
    for index in range(96):
        a=index*pi/48
        ray(p,x,y,19.8,23.5 if index%4==0 else 22.5,a,GOLD if index%4==0 else COPPER,2 if index%4==0 else 1)
    for r,hi,lo,stroke in [(24.3,IVORY,COPPER,2),(23.5,COPPER,INK,2),(20.4,GOLD,UMBER,4),
                           (19.5,IVORY,COPPER,2),(18.25,COPPER,INK,2),(17.5,GOLD,UMBER,2)]:
        etch(p,x,y,r,hi,lo,stroke)
    for i in range(8):
        a=i*pi/4
        p.gem(x+22*cos(a),y+22*sin(a),1.35,1.35,IVORY if i%2==0 else GOLD,INK)
    for i in range(72):
        a=i*pi/36
        ray(p,x,y,9,16.4,a,mix(INK,color,.25 if i%3==0 else .12))
    p.ring(x,y,13.75,None,mix(INK,color,.38))
    p.ring(x,y,12.5,None,mix(INK,color,.19))
    for side in (-1,1):
        for i in range(6):
            a=(11+i*10)*pi/180
            u=x+side*14*cos(a)
            v=y+14*sin(a)
            p.poly(GOLD,(u,v),(u+side*2.2,v-2),(u+side*1.9,v),(u-side*1.0,v+1.9))
    # The three arms of the order are recognisable by silhouette as well as hue.
    emblem=Plate(WIDTH,HEIGHT)
    high=mix(color,IVORY,.78)
    if role=='guard':
        for factor,c in [(1,high),(.86,COPPER),(.76,INK)]:
            pts=[(0,-11),(-4,-9),(-10,-8),(-9,1),(-6,6),(0,11),(6,6),(9,1),(10,-8),(4,-9)]
            emblem.poly(c,*[(x+u*factor,y+v*factor) for u,v in pts])
        emblem.poly(color,(x,y-7.3),(x-6.5,y-5.3),(x-5.5,y+1),(x-3,y+4),(x,y+7))
        emblem.gem(x,y-1,2.75,8,high,INK)
        emblem.gem(x,y-1,5,1.4,IVORY)
    elif role=='blade':
        for s in (-1,1):
            emblem.poly(color,(x+2*s,y+2),(x+10*s,y-9),(x+9*s,y-4))
            emblem.poly(high,(x,y-13),(x+2.4*s,y-6),(x+1.5*s,y+3),(x,y+4))
            emblem.poly(GOLD,(x,y+4),(x+7*s,y+1),(x+5.8*s,y+4),(x,y+6))
        emblem.stroke(INK,(x,y-9),(x,y+2),w=2)
        emblem.stroke(high,(x,y+5),(x,y+10),w=6)
        emblem.gem(x,y+10,1.8,1.8,IVORY)
        emblem.gem(x,y+4,2.6,3,GOLD,INK)
    else:
        for s in (-1,1):
            emblem.poly(high,(x,y+9),(x+s*7,y+5),(x+s*10,y-6),(x+s*6,y-10),
                         (x+s*5,y-5),(x+s*7.5,y-5),(x+s*5,y+3),(x,y+7))
            emblem.stroke(color,(x+s*3.5,y-3),(x+s*3.5,y+5),w=3)
            emblem.gem(x+s*7.5,y-8.2,2.1,2.1,color,INK)
        emblem.gem(x,y-3,2,9,IVORY)
        emblem.gem(x,y+8,2.7,3.5,color,INK)
        star(emblem.d,4*x,4*(y-8),12,high)
    overlay(p.image,emblem.image.getchannel('A'),(*color,171),9)
    p.image.alpha_composite(emblem.image)
    p.cut(119,47,26,11,4,COPPER)
    p.cut(119.8,47.5,24.4,10,4,(21,16,19))
    p.phrase(ROLES[role][0],132,52.25,face('notosanskr',29,640),IVORY,3)
    for s in (-1,1):
        p.gem(x+s*11,52.5,1.2,1.6,GOLD)
    p.gem(x,59,3.1,1.65,GOLD,INK)

def belt(role):
    title,weapon,skill,color=ROLES[role]
    p=Plate(WIDTH,HEIGHT)
    # Silhouette narrows past the outer limits of the vanilla selection frame.
    mask=Image.new('L',p.image.size)
    d=ImageDraw.Draw(mask)
    side=[(132,1),(38,1),(32,7),(29,11),(6,21),(20,36),(17,42),(28,53),(36,62),(132,62)]
    d.polygon([(4*x,4*y) for x,y in side+[(WIDTH-x,y) for x,y in side[::-1]]],255)
    # A fully opaque interior is intentional. No UI sprite or shader is changed globally.
    p.image.paste(lightmap(p.image.size,871,color),(0,0),mask)
    for s in (-1,1):
        def x(offset):
            return 132+offset*s
        def path(c,pts,w=1):
            p.stroke(c,*[(x(u),v) for u,v in pts],w=w)
        path(COPPER,[(0,1.25),(94,1.25),(104,11.5),(125,21),(113,36),(115,42),(97,61.25),(0,61.25)],2)
        path(GOLD,[(93,2.25),(102,12),(120,21),(110,36),(112,42),(95,60),(0,60)],1)
        path(COPPER,[(24,56),(91,56),(108,44),(108,21),(97,12),(15,12)])
        path(GOLD,[(24,57.25),(89,57.25),(96,53)],1)
        path(GOLD,[(12,13.25),(90,13.25),(97,13.25),(104,20)],2)
        path(UMBER,[(24,14),(97,14),(104,21)],2)
        for i in range(6):
            u=122-i*2.45
            v=21.5+i*3.65
            p.poly(mix(COPPER,INK,.14*i),(x(108),v+6),(x(u+4),v-1),(x(108),v+3))
            path(GOLD,[(108,v+3),(u+4,v-1)])
        p.gem(x(108),33,4.5,15,COPPER,INK)
        p.gem(x(108),33,2.4,8,GOLD,UMBER)
        p.gem(x(108),33,1.3,3.5,IVORY)
        for u in (27,87):
            p.gem(x(u),57.25,2,1.25,GOLD,INK)
        p.gem(x(48),7,2,3,COPPER,INK)
        p.gem(x(48),7,1,1.6,GOLD)
        path(COPPER,[(46,7),(42,3),(25,3)])
        path(COPPER,[(46,7),(42,11),(28,11)])
    # Top ribbon stays available for directional and contextual calls.
    p.phrase(weapon,62,7,face('nanummyeongjo',29),IVORY,2)
    p.phrase('불씨',201,7,face('notosanskr',27,590),GOLD,3)
    p.gem(188,7,2,3.4,GOLD,INK)
    p.gem(188,7,.85,2,IVORY)
    for label,y,c,h in [('생명',26,BLOOD,5),('기력',43,MINT,4)]:
        p.phrase(label,42,y-5.8,face('notosanskr',28,620),mix(c,IVORY,.51),2)
        p.cut(29,y-1,78,h+1.75,3,COPPER)
        p.cut(30,y-.55,76,h+.9,2.6,(10,9,13))
        p.cut(31,y-.1,74,h,1.6,mix(INK,c,.22))
        p.gem(30.5,y+(h-1)*.5,1.5,2.2,GOLD,INK)
        p.gem(105,y+(h-1)*.5,1.25,2,GOLD,INK)
    for x in (46,68,90):
        p.cut(x-10,50.9,20,2.5,1.5,(115,80,53))
        p.cut(x-9.5,51.25,19,1.7,1.3,(28,20,23))
    for x,k,action in zip(CENTERS,['LMB','Shift','F','Q'],['공격','회피',skill,'성수']):
        p.phrase(k,x,19,face('notosanskr',24,670),GOLD,1)
        p.phrase(action,x,50.9,face('notosanskr',26,610),IVORY,1)
    for x in (175.5,196.5,217.5):
        p.stroke(UMBER,(x,18),(x,52))
        p.gem(x,34.5,.85,2.25,GOLD,INK)
    die(p,role)
    # A dark inset keeps the message legible where it meets the upper edge of the seal.
    p.cut(89,2,86,10,4,(21,16,21))
    p.stroke(GOLD,(106,12),(158,12),w=1)
    p.gem(132,12,2,1.1,GOLD,INK)
    return p.image


def button(action,state):
    """Use the same footprint for ready, active and unavailable states."""
    tint={'attack':(253,161,97),'roll':MINT,'flask':ICE,**{k:v[3] for k,v in ROLES.items()}}[action]
    dim=state=='spent'
    lit=state=='lit'
    c=ASH if dim else tint
    high=mix(c,IVORY,.6) if not dim else mix(INK,ASH,.46)
    p=Plate(20,22)
    p.ring(10,11,9.6,INK,COPPER,2)
    p.ring(10,11,8.9,mix(INK,c,.30 if lit else .105),INK)
    etch(p,10,11,9.45,ASH if dim else IVORY,COPPER if lit else UMBER,3)
    etch(p,10,11,8.45,c,INK,1)
    if not dim:
        for i in (0,1):
            a=i*180
            p.d.arc((6,10,74,78),12+a,75+a,c,3 if lit else 2)
        for s in (-1,1):
            p.gem(10,11+s*9,1.4,1.6,IVORY if lit else c,INK)
    icon=Plate(20,22)
    main=mix(INK,c,.31) if dim else c
    if action=='attack':
        icon.poly(high,(5,13),(13,4.5),(16,4),(15,7),(7,15))
        icon.poly(main,(6,14),(16,4),(15,7),(7,15))
        icon.stroke(high,(3.5,11.5),(8.5,16.5),w=4)
        icon.stroke(main,(3.5,16.5),(6,14),w=5)
        icon.d.arc((13,24,63,67),-28,63,high,3)
        icon.d.arc((8,15,69,76),-13,47,main,2)
    elif action=='roll':
        for i in range(3):
            x=3.2+i*3
            y=14.5+i
            icon.poly(high if i==0 else main,(x,y),(x+4,y-8+i),(x+8,y-8+i),(x+6.5,y-6.5+i),(x+8,y-3.5+i),(x+4.8,y-3.5+i))
    elif action=='guard':
        icon.poly(high,(4,6),(10,4.5),(16,6),(15,13),(10,18),(5,13))
        icon.poly(INK,(5.4,7),(10,6),(14.6,7),(13.8,12),(10,16),(6.2,12))
        icon.poly(main,(10,6),(14.6,7),(13.8,12),(10,16))
        icon.gem(10,10,1.6,4,high)
        icon.gem(10,10,4,1.25,high)
    elif action=='blade':
        for s in (-1,1):
            icon.poly(main,(10+s*4,14),(10-s*5,4),(10-s*5,7))
            icon.stroke(high,(10+5*s,12),(10+1*s,16),w=4)
            icon.stroke(high,(10+5*s,16),(10+3*s,14),w=4)
        star(icon.d,40,32,11,high)
    elif action=='cantor':
        for s in (-1,1):
            icon.stroke(high,(10+s*5,7),(10+s*4,13),(10,16),w=5)
            icon.gem(10+s*5,7,1.5,2.3,main)
        icon.gem(10,10,2,6.5,main)
        icon.gem(10,10,5,1.55,high)
    else:
        icon.ring(8,12,4.9,mix(INK,main,.42),main,3)
        icon.d.pieslice((14,30,50,66),4,176,main)
        icon.stroke(high,(6.4,9),(6.4,5),(9.5,5),(9.5,9),w=4)
        icon.stroke(high,(5.6,5),(10.5,5),w=5)
        icon.stroke(high,(5.7,11),(4.8,13),w=3)
    if not dim:
        overlay(p.image,icon.image.getchannel('A'),(*main,245 if lit else 130),6 if lit else 3)
    p.image.alpha_composite(icon.image)
    if lit:
        star(p.d,65,20,9,IVORY)
        p.d.arc((4,8,76,80),23,138,IVORY,3)
    if action=='flask':
        p.ring(15.5,16,4.85,(9,12,20),COPPER)
    return p.image

def fill(n,c,h):
    # Every length has an identical vertical profile, including one-unit last slivers.
    p=Plate(n,h)
    for y in range(h*4):
        t=y/(h*4-1)
        val=.49+.46*sin(pi*(t**.67))
        rgb=mix(INK,c,val)
        if y<3:
            rgb=mix(c,IVORY,.68-y*.23)
        if y==h*4-2:
            rgb=mix(c,INK,.28)
        p.d.line((0,y,n*4,y),rgb)
    return p.image

def timer(step):
    # The outer ring remains readable while the ward icon and its glow are lit.
    p=Plate(16,16)
    p.ring(8,8,7.85,(15,14,21),UMBER,2)
    p.d.arc((2,2,62,62),-90,-90+30*step,GOLD,4)
    a=(30*step-90)*pi/180
    p.gem(8+7*cos(a),8+7*sin(a),1,1,IVORY)
    return p.image

def chain():
    p=Plate(20,4)
    p.gem(10,2,9.75,1.45,GOLD)
    p.gem(10,2,4,1.2,IVORY)
    return p.image

def summary():
    p=Plate(188,12)
    p.d.rectangle((0,0,751,47),(21,16,20))
    p.stroke(GOLD,(0,.25),(188,.25))
    for i in (4,184):
        p.gem(i,6,1.6,2,GOLD,INK)
    return p.image

def parapet():
    # Raised only when the player's bonus rows would escape above the top ribbon.
    p=Plate(96,21)
    p.cut(0,0,96,21,6,(13,11,16))
    p.cut(1,.5,94,20,6,COPPER)
    p.cut(1.7,1,92.6,19,5.5,(29,23,24))
    p.d.rectangle((14,40,371,83),(29,23,24))
    p.phrase('VESPER',48,10,face('cinzel',30,630),IVORY,8)
    for s in (-1,1):
        p.gem(48+s*27,10,2.8,3.8,GOLD,INK)
        for i in range(4):
            p.stroke(GOLD if i==0 else COPPER,(48+s*30,9+i),(48+s*(42-i*2),6+i*2))
    return p.image

def compile(add):
    # H-65-ascent = H-62+y for every sprite. The tiny readouts share existing atlases.
    for role in ROLES:
        add('belt/'+role,belt(role),4,-3)
    for action in ('attack','roll','flask',*ROLES):
        for state in ('ready','spent','lit'):
            add(action+'/'+state,button(action,state),4,-26)
    for k,y,c,h in [('life',26,BLOOD,5),('energy',43,MINT,4)]:
        for n in (1,2,4,8,16,24):
            add(k+str(n),fill(n,c,h),4,-3-y)
    for step in range(1,13):
        add('clock'+str(step),timer(step),4,-29)
    add('chain',chain(),4,-53)
    add('summary',summary(),4,-4)
    add('parapet',parapet(),4,16)
    # Above 220 vanilla hit points the client stacks even more rows. Extend only
    # the left guard, in 24px sections, up to the maximum bitmap ascent.
    for i in range(1,11):
        segment=Image.new('RGBA',(90,26),(29,23,24,255))
        d=ImageDraw.Draw(segment)
        for x in (0,89):
            d.line((x,0,x,25),COPPER)
        d.line((0,0,89,0),COPPER)
        add('extension'+str(i),segment,1,14+24*i)
