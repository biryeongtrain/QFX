"""Small Blockbench 4 cube rig example. Local rotations, translations, animated scale."""
import sys,math,json,uuid,base64,io
from pathlib import Path
from PIL import Image
def make(dest):
    obj={'meta':{'format_version':'4.10','model_format':'free','box_uv':False},'name':'Orbit',
         'resolution':{'width':16,'height':16},'elements':[],'outliner':[],'textures':[]}
    uid=lambda name:str(uuid.uuid5(uuid.NAMESPACE_URL,'qfx/orbit/'+name))
    animation=dict(name='turn',uuid=uid('turn'),length=4,loop='loop',snapping=20,animators={})
    def group(name,pivot,parent=None):
        out=dict(name=name,uuid=uid(name),origin=pivot,children=[])
        (obj['outliner'] if parent is None else parent['children']).append(out)
        return out
    def curve(g,channel,values):
        a=animation['animators'].setdefault(g['uuid'],dict(name=g['name'],type='bone',keyframes=[]))
        for i,v in enumerate(values):
            a['keyframes'].append(dict(channel=channel,time=4*i/(len(values)-1),uuid=uid(g['name']+channel+str(i)),
                interpolation='linear' if channel=='rotation' else 'catmullrom',data_points=[dict(zip('xyz',v))]))
    colors=['18364b','efb765','6fffea','087ea2']
    for i,c in enumerate(colors):
        im=Image.new('RGBA',(16,16));col=bytes.fromhex(c)
        for x in range(16):
            for y in range(16):
                factor=.7 if min(x,y,15-x,15-y)==0 else (.94+.06*math.sin(x*y))
                im.putpixel((x,y),tuple(int(b*factor) for b in col)+(255,))
        o=io.BytesIO();im.save(o,format='PNG')
        obj['textures'].append(dict(name='swatch'+str(i),id=str(i),uuid=uid('swatch'+str(i)),source='data:image/png;base64,'+base64.b64encode(o.getvalue()).decode()))
    def cube(g,pos,size,c,angle=0):
        k=uid('cube'+str(len(obj['elements'])))
        tex=1 if c==4 else c
        f={side:{'uv':[0,0,16,16],'texture':tex} for side in ['north','east','south','west','up','down']}
        e={'uuid':k,'name':'prism','type':'cube','origin':pos,'from':[x-d/2 for x,d in zip(pos,size)],'to':[x+d/2 for x,d in zip(pos,size)],
           'rotation':[0,0,angle],'faces':f,'qfx_emission':.94 if c in (2,4) else 0,'qfx_metallic':.74 if c in (0,1) else .1}
        obj['elements'].append(e);g['children'].append(k)
    base=group('heart',[0,36,0])
    curve(base,'position',[[0,y,0] for y in [0,3,0,-3,0]])
    crystal=group('eye',[0,36,0],base)
    curve(crystal,'rotation',[[0,i*90,0] for i in range(5)])
    curve(crystal,'scale',[[k,k,k] for k in [1,.87,1,1.11,1]])
    cube(crystal,[0,36,0],[14,14,14],2,45)
    for plane in range(2):
        g=group('rim'+str(plane),[0,36,0],base)
        curve(g,'rotation',[[0,(-26 if plane else 26),i*(90 if plane else -90)] for i in range(5)])
        for i in range(16):
            theta=i*math.pi/8;r=30 if plane else 21
            x=r*math.cos(theta);y=r*math.sin(theta)
            cube(g,[x,36+y,0],[3,2*r*math.tan(math.pi/16),3],0 if i%4 else 4,i*22.5)
            cube(g,[x,36+y,1.6],[1.8,2*r*math.tan(math.pi/16)-.45,.7],1 if i%4 else 2,i*22.5)
            if i%4==0:
                cube(g,[x*1.17,36+y*1.17,0],[10,1.7,1.7],4,i*22.5)
                cube(g,[x*1.35,36+y*1.35,0],[4,4,4],3,i*22.5+45)
    obj['animations']=[animation]
    dest.write_text(json.dumps(obj,indent=1))
if __name__=='__main__':make(Path(sys.argv[1]))

