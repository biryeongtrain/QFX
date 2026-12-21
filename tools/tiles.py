"""Generate references to client sprites and face transforms. Never bundle block textures."""
import json, zipfile
from functools import lru_cache
from math import cos, sin, pi
import numpy as np

# Order in field, shader and geometry tests. Local +v points down the PNG.
FACES=['east','west','up','down','south','north']
BASIS=[((1,0,0),(0,0,-1),(0,-1,0)),((-1,0,0),(0,0,1),(0,-1,0)),
       ((0,1,0),(1,0,0),(0,0,1)),((0,-1,0),(1,0,0),(0,0,-1)),
       ((0,0,1),(1,0,0),(0,-1,0)),((0,0,-1),(-1,0,0),(0,-1,0))]
NORMALS=[b[0] for b in BASIS]

def directions(x,y):
    # Blockstate angles rotate clockwise around their axes.
    ax=-x*pi/180;ay=-y*pi/180
    rx=np.array([[1,0,0],[0,cos(ax),-sin(ax)],[0,sin(ax),cos(ax)]])
    ry=np.array([[cos(ay),0,sin(ay)],[0,1,0],[-sin(ay),0,cos(ay)]])
    return np.rint(ry@rx).astype(int)

def compile_tiles(jar,emit):
    root='assets/minecraft/'
    entries={}
    used=set()
    with zipfile.ZipFile(jar) as z:
        names=set(z.namelist())
        @lru_cache(None)
        def resolve(name):
            path=root+'models/'+name.removeprefix('minecraft:')+'.json'
            if path not in names:return {},[]
            obj=json.loads(z.read(path))
            tex,boxes=resolve(obj['parent']) if 'parent' in obj else ({},[])
            return dict(tex,**obj.get('textures',{})),obj.get('elements',boxes)

        def variant(spec):
            tex,boxes=resolve(spec['model'])
            if not boxes:return
            if spec['model'].endswith('slime_block'):return [0,[['slime_block',0,0]]*6]
            box=boxes[0]
            low=box.get('from');high=box.get('to')
            if 'rotation' in box or len(box.get('faces',{}))!=6:return
            shape=0
            if low==[0,0,0] and high==[16,8,16]:shape=1
            elif low==[0,8,0] and high==[16,16,16]:shape=2
            elif low!=[0,0,0] or high!=[16,16,16]:return
            axes=directions(spec.get('x',0),spec.get('y',0))
            out=[None]*6
            for i,f in enumerate(FACES):
                face=box['faces'][f]
                sprite=face.get('texture','')
                for _ in range(12):
                    if isinstance(sprite,dict):sprite=sprite['sprite']
                    if not sprite.startswith('#'):break
                    sprite=tex.get(sprite[1:],'')
                sprite=sprite.removeprefix('minecraft:')
                if not sprite.startswith('block/') or root+'textures/'+sprite+'.png' not in names:return
                n,u,v=BASIS[i]
                target=NORMALS.index(tuple(axes@n))
                _,du,dv=BASIS[target]
                # Component of the transformed source U in the new tangents.
                turn=[du,dv,tuple(-k for k in du),tuple(-k for k in dv)].index(tuple(axes@u))
                if spec.get('uvlock',False):turn=0
                turn=(turn-face.get('rotation',0)//90)%4
                out[target]=[sprite[6:],turn,1 if face.get('tintindex',-1)>=0 else 0]
            return [shape,out]

        for path in sorted(names):
            if not path.startswith(root+'blockstates/') or not path.endswith('.json'):continue
            key=path.rsplit('/',1)[-1][:-5]
            state=json.loads(z.read(path))
            variants={}
            if key=='glass_pane' or key.endswith('_stained_glass_pane'):
                side=key[:-5]
                top='glass_pane_top' if key=='glass_pane' else side+'_pane_top'
                if root+'textures/block/'+top+'.png' not in names:top=side
                variants['']=[[3,[[top if i in (2,3) else side,0,0] for i in range(6)],1]]
            for match,options in state.get('variants',{}).items():
                available=[]
                for spec in options if isinstance(options,list) else [options]:
                    row=variant(spec)
                    if row:available.append(row+[spec.get('weight',1)])
                if available:variants[match]=available
            if not variants:continue
            entries[key]=variants
            for options in variants.values():
                for _,faces,_ in options:used.update(f[0] for f in faces)
    # 'single' uses the installed client's live sprite, animation and alpha.
    sources=[]
    for name in sorted(used):
        path='tile/'+name
        sources.append(dict(type='minecraft:single',resource='minecraft:block/'+name,sprite='qfx:item/'+path))
        mesh=dict(textures={'t':'qfx:item/'+path,'particle':'#t'},gui_light='front',elements=[{
            'from':[7.998,7.998,8],'to':[8.002,8.002,8],
            'rotation':{'origin':[8,8,8],'axis':'x','angle':22.5},
            'faces':{'south':{'uv':[.5,.5,.5,.5],'texture':'#t','tintindex':0}}}])
        emit('assets/qfx/models/item/'+path+'.json',mesh)
        emit('assets/qfx/items/'+path+'.json',dict(model=dict(type='minecraft:model',model='qfx:item/'+path,
            tints=[{'type':'minecraft:custom_model_data','index':0,'default':0}])))
    emit('assets/minecraft/atlases/items.json',dict(sources=sources))
    emit('qfx-faces.json',entries)
    print('block references',len(entries),'sprites',len(used))
    return entries
