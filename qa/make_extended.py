"""Original regression fixtures with visible, independently driven deformation."""
from pathlib import Path
import io,json,base64,sys,struct,tempfile
from PIL import Image
import numpy as np
from make_aster import make as bird
from make_orbit import make as rings

def solstice(out):
    with tempfile.TemporaryDirectory() as d:
        p=Path(d)/'bird.gltf';bird(p)
        obj=json.loads(p.read_text())
    mesh=obj['meshes'][0]
    data=bytearray(base64.b64decode(obj['buffers'][0].pop('uri').split(',')[1]))
    def view(b):
        idx=len(obj['bufferViews'])
        obj['bufferViews'].append(dict(buffer=0,byteOffset=len(data),byteLength=len(b)))
        data.extend(b);data.extend(bytes(-len(data)%4))
        return idx
    def array(v,k):
        a=np.array(v,'<f4')
        obj['accessors'].append(dict(bufferView=view(a.tobytes()),componentType=5126,type=k,count=len(a),
             min=a.reshape(len(a),-1).min(0).tolist(),max=a.reshape(len(a),-1).max(0).tolist()))
        return len(obj['accessors'])-1
    # Spread and sweep the feathers independently of the underlying joint animation.
    mesh['weights']=[0.,0.]
    for prim in mesh['primitives']:
        acc=obj['accessors'][prim['attributes']['POSITION']]
        v=obj['bufferViews'][acc['bufferView']]
        xyz=np.frombuffer(bytes(data),'<f4',count=acc['count']*3,offset=v['byteOffset']).reshape(-1,3)
        x,y,z=xyz.T
        wing=np.clip((abs(x)-1.)/2.7,0.,1.)
        prim['targets']=[dict(POSITION=array(np.column_stack((.33*x*wing,.83*wing**2,-.65*wing)),'VEC3')),
                         dict(POSITION=array(np.column_stack((-.12*x*wing,-1.4*wing**2,.75*wing)),'VEC3'))]
        prim['attributes']['TEXCOORD_0']=array(np.column_stack((abs(x)/4.5,np.clip(y/4.,0,1))),'VEC2')
    obj['animations']=[dict(name='flare',samplers=[dict(input=array([0.,.65,1.5,2.25,3.],'SCALAR'),
        output=array([0.,0.,1.,0.,0.,0.,0.,1.,0.,0.],'SCALAR'),interpolation='LINEAR')],
        channels=[dict(sampler=0,target=dict(node=len(obj['nodes'])-1,path='weights'))])]
    obj['images']=[];obj['textures']=[]
    def bitmap(rgb):
        dest=io.BytesIO()
        Image.fromarray(np.clip(np.stack(rgb,axis=2),0,255).astype('uint8')).save(dest,format='PNG')
        i=len(obj['images'])
        obj['images'].append(dict(bufferView=view(dest.getvalue()),mimeType='image/png'))
        obj['textures'].append(dict(source=i))
        return dict(index=i)
    y,x=np.mgrid[0:256,0:256]
    glint=np.sin(.20*x+.34*y);trim=(glint>.75).astype(float)
    white=glint*0+255.
    base=bitmap([180.+trim*75,90.+60*glint,white])
    normal=bitmap([128.+glint*48.,125.-glint*53.,white-25.])
    orm=bitmap([170.+trim*85,110.-glint*70.,white-trim*105])
    emission=bitmap([trim*255.,trim*110.,trim*185.])
    for i in [0,3,6]:
        mat=obj['materials'][i]
        mat.update(dict(normalTexture=normal,occlusionTexture=orm,emissiveTexture=emission,emissiveFactor=[.8,.14,.32]))
        mat['pbrMetallicRoughness'].update(dict(metallicRoughnessTexture=orm,baseColorTexture=base,
              roughnessFactor=.84,metallicFactor=.83,baseColorFactor=[.63,.31,.98,1.]))
    obj['buffers'][0]['byteLength']=len(data)
    raw=json.dumps(obj,separators=(',',':')).encode();raw+=b' '*(-len(raw)%4)
    out.write_bytes(struct.pack('<4sIIII',b'glTF',2,28+len(raw)+len(data),len(raw),0x4e4f534a)+raw+struct.pack('<II',len(data),0x4e4942)+data)

def helix(out):
    with tempfile.TemporaryDirectory() as d:
        p=Path(d)/'rings.bbmodel';rings(p);obj=json.loads(p.read_text())
    a=obj['animations'][0];a['name']='reach'
    for animator in a['animators'].values():
        if animator['name']=='heart':animator['keyframes']=[]
    def group(id,origin):
        return dict(uuid=id,name=id,children=[],origin=origin)
    arm=group('arm',[0,36,6]);elbow=group('elbow',[16,36,6]);hand=group('hand',[30,36,6])
    arm['children'].append(elbow);elbow['children'].append(hand)
    obj['outliner'] += [arm,'goal']
    for group_,length,name in [(arm,16,'upper'),(elbow,14,'lower')]:
        start=group_['origin']
        group_['children'].append(name)
        obj['elements'].append(dict(type='cube',origin=start,uuid=name,
            **{'from':[start[0],35,5],'to':[start[0]+length,37,7]},qfx_color='f9be60',qfx_metallic=.9))
    hand['children'].append('gem')
    points={'u':[0,8,0],'d':[0,-8,0],'l':[-5,0,0],'r':[5,0,0],'f':[0,0,5],'b':[0,0,-5]}
    faces={str(i):dict(vertices=list(face)) for i,face in enumerate(['lfr','lrb','ufl','urf','ubr','ulb','dlf','dfr','drb','dbl'][2:])}
    obj['elements'].append(dict(type='mesh',uuid='gem',origin=hand['origin'],vertices=points,faces=faces,qfx_color='ff894c',qfx_emission=1.))
    obj['elements'].append(dict(type='null_object',uuid='goal',name='goal',position=[0,36,6],ik_source='arm',ik_target='hand'))
    frames=[]
    for i,xyz in enumerate([[20,13,0],[7,24,0],[-20,13,0],[8,24,0],[20,13,0]]):
        frames.append(dict(channel='position',time=i,interpolation='bezier',bezier_right_time=[.3]*3,
            bezier_left_time=[-.3]*3,bezier_right_value=[0]*3,bezier_left_value=[0]*3,data_points=[dict(zip('xyz',xyz))]))
    a['animators']['goal']=dict(type='null_object',name='goal',keyframes=frames)
    out.write_text(json.dumps(obj,indent=1))

if __name__=='__main__':
    root=Path(__file__).resolve().parent.parent/'rigs'
    solstice(root/'solstice.glb');helix(root/'helix.bbmodel')
