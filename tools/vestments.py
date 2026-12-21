"""Processional order. Costume maps and hand props generated in the pack, never in an inventory."""
import io
from PIL import Image
import numpy as np

def png(a):
    b=io.BytesIO()
    Image.fromarray(a).save(b,format='PNG')
    return b.getvalue()

def compile(emit):
    noise=np.random.default_rng(1386).uniform(-10,10,(128,256,1))
    y,x=np.mgrid[:128,:256]/4
    gold=np.array([219,163,91]);bright=np.array([255,218,149])
    metal=np.array([81,80,97]);ink=np.array([24,22,35])
    for role,color,visor in [('blade',[148,36,33],[255,120,48]),('guard',[55,63,89],[254,203,110]),('cantor',[20,112,111],[112,252,234])]:
        dye=np.array(color)
        c=np.zeros((128,256,3))+metal
        # Tapered plates and rivets. Shared arm, boot and cuirass UVs.
        c[:]=metal+14*np.cos(x[:,:,None]*2.)
        c[(y>16)&(y%2.5<.35)]=ink
        c[(y>16)&(y%2.5>.35)&(y%2.5<.68)]=metal*1.62
        c[(y>16)&(x%4<.32)]=ink
        c[(y>16)&((y>30.6)|(abs(y-22.7)<.31))]=gold
        c[(x>=40)&(y>23.3)&(y<27.85)]=ink*1.3
        c[(x>=40)&(y>19.65)&(y<22.46)]=dye
        torso=(x>19.9)&(x<40)&(y>=20)
        q=abs((x-18)%12-6)
        c[torso&(q<2.82)]=dye
        c[torso&(abs(q-2.8)<.25)]=gold
        c[torso&(abs(y-21.-q*.52)<.26)]=bright
        c[torso&(y>27.65)&(y<29.27)]=ink
        c[torso&(abs(y-28.56)<.68)&(q<.91)]=gold
        d=np.hypot(q,y-24.76)
        c[torso&(d<1.84)]=bright
        c[torso&(d<1.44)]=ink
        c[torso&(d<.73)]=visor
        c[torso&(q<.22)&(d<3.06)]=bright
        # Fluted closed helm and a slit of votive light.
        q=abs(x-12)
        c[y<16]=metal*.71
        c[(y>8)&(y<16)&(x%2<.27)]=ink*1.14
        c[(y>8)&(y<16)&(q<4.1)]=ink
        c[(y>8)&(y<16)&(q<3.6)&(abs(y-11.64+.1*q)<.29)]=visor
        c[(y>8)&(y<16)&(abs(y-10.9+.127*q)<.32)&(q<=4.)]=gold
        c[(y>=8)&(y<16)&((q<.34)|(abs(y-15)<.33))]=gold
        c[(y<9.44)&(q<1.19)]=dye
        c[(y<10.83)&(q<.22)]=bright
        texture=png((c+noise).clip(0,255).astype(np.uint8))
        label='vesper_'+role
        kinds=['humanoid','humanoid_leggings']
        for k in kinds:emit('assets/qfx/textures/entity/equipment/'+k+'/'+label+'.png',texture)
        emit('assets/qfx/equipment/'+label+'.json',{'layers':{k:[{'texture':'qfx:'+label}] for k in kinds}})
        # A broad estoc, a cruciform censer and a tuning fork.
        elements=[]
        def box(x,y,z,w,h,d,i):
            elements.append({'from':[x-w/2,y-h/2,z-d/2],'to':[x+w/2,y+h/2,z+d/2],
                'faces':{k:{'texture':'#t','uv':[i*2+.1,.1,i*2+1.9,15.9]} for k in ('up','down','west','east','north','south')}})
        box(8,7,8,1.18,14,1.18,2)
        box(8,.86,8,2,1.22,2,1)
        box(8,10,8,2.4,1.23,2.4,1)
        if role=='blade':
            box(8,11,8,10,1.,1.67,1)
            box(8,18,8,2.98,13.5,.92,5)
            box(8,19,8,1.05,15.,1.11,1)
            box(8,18,8,.51,12.6,1.34,4)
            for x0 in (3.21,12.79):box(x0,11.82,8,.61,2.53,1.,1)
        elif role=='guard':
            box(8,16,8,9,5.3,4.65,0)
            for x0 in (3.34,12.66):
                box(x0,16,8,1.45,6.55,5.58,1)
                box(x0,16,8,1.52,1.4,5.64,4)
            box(8,16,8,1.42,10.1,4.77,1)
        else:
            box(8,16,8,.86,13,.86,1)
            for x0 in (5.81,10.19):box(x0,20,8,.91,8.54,1.14,1)
            box(8,17,8,5.27,1.12,1.21,1)
            box(8,22.56,8,1.99,3.64,1.95,4)
        # Closed guard, concentric bezel and paired quillons. Thin relief
        # strips catch light in first person without covering the reticle.
        for t in (1.7,3.25,4.85,6.45,8.18,9.27):
            box(8,t,8,1.37,.29,1.37,1 if t in (1.7,9.27) else 3)
        box(8,10.08,8,3.18,.27,3.14,5)
        box(8,10.56,8,2.66,.19,2.66,2)
        def jewel(y,z,side,size):
            for width,dz,material in [(1.,.11,1),(.82,.26,2),(.56,.41,4),(.25,.51,5)]:
                box(8,y,8+side*(z+dz),size*width,size*width,.22,material)
            for sign in (-1,1):
                box(8+sign*size*.47,y,8+side*(z+.25),.18,size*.8,.22,5)
                box(8,y+sign*size*.47,8+side*(z+.25),size*.8,.18,.22,5)
        for side in (-1,1):
            if role=='guard':
                jewel(16,2.4,side,3.25)
                for y0 in (13.56,18.44):
                    box(8,y0,8+side*2.39,7.15,.48,.45,1)
                    box(8,y0,8+side*2.64,6.78,.12,.21,5)
                for sgn in (-1,1):
                    box(8+sgn*3.3,16,8+side*2.53,.52,5.8,.7,1)
                    box(8+sgn*3.3,16,8+side*2.92,.26,3.8,.18,4)
                    box(8+sgn*2.17,16,8+side*2.37,.32,4.96,.34,3)
                    for y0 in (14.42,17.58):
                        box(8+sgn*2.12,y0,8+side*2.55,.52,.52,.15,5)
                for x0 in (3.14,12.86):
                    box(x0,16,8+side*2.05,1.51,5.55,.7,2)
                    box(x0,16,8+side*2.55,1.42,4.92,.46,1)
            elif role=='blade':
                jewel(11.58,1.15,side,2.84)
                for sgn in (-1,1):
                    box(8+sgn*1.12,18.28,8+side*.49,.14,11.4,.13,0)
                    box(8+sgn*2.03,11.9,8+side*.83,.41,3.2,.29,5)
                box(8,24.92,8,1.87,1.34,.71,5)
            else:
                jewel(15.06,.83,side,2.47)
                for x0 in (5.81,10.19):
                    box(x0,20.06,8+side*.72,.66,4.53,.23,4)
                    box(x0,23.25,8,1.92,.49,1.92,5)
        colors=np.array([metal,gold,ink,dye,np.array(visor),bright,metal,ink])
        bands=np.array([1.,1.31,1.04,.95,.88,.85,.92,1.17,1.02,.91,.82,.83,.91,1.,1.22,.97])
        pixels=(bands[:,None,None]*colors[None,:,:]).clip(0,255).astype(np.uint8).repeat(2,axis=1)
        emit('assets/qfx/textures/item/'+label+'.png',png(pixels))
        hand={'rotation':[0,0,0],'translation':[0,3,0],'scale':[.88,.88,.88]}
        # Pose the weapon outside the reticle with a raised edge and visible grip.
        size=.48 if role=='guard' else .57
        fp={'rotation':[0,-108,16],'translation':[.56,.27,.25],'scale':[size]*3}
        icon={'rotation':[0,20,-38],'translation':[-1,-2,0],'scale':[.54,.54,.54]}
        emit('assets/qfx/models/item/'+label+'.json',{'textures':{'t':'qfx:item/'+label,'particle':'#t'},
             'display':{'thirdperson_righthand':hand,'thirdperson_lefthand':hand,'firstperson_righthand':fp,'firstperson_lefthand':fp,'gui':icon},'elements':elements})
        emit('assets/qfx/items/order/'+role+'.json',{'model':{'type':'minecraft:model','model':'qfx:item/'+label}})
