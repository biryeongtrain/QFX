"""Check compiled resources and evaluate the exact decoded sword contact in the generated pack."""
import json, io, zipfile, sys, hashlib
from pathlib import Path
from PIL import Image
import numpy as np

root=Path(__file__).resolve().parent.parent
sys.path.insert(0,str(root/'tools'))
from art import pose,P
data=(root/'build/qfx.zip').read_bytes()
jar=root/'build/libs/qfx-0.16.0+26.3.jar'
with zipfile.ZipFile(jar) as f:
    assert f.testzip()==None and f.read('qfx.zip')==data
    mod=json.loads(f.read('fabric.mod.json'))
    assert mod['environment']=='server'
    engine,=[j['file'] for j in mod['jars'] if Path(j['file']).name.startswith('qfx-engine-')]
    with zipfile.ZipFile(io.BytesIO(f.read(engine))) as nested:
        info=json.loads(nested.read('fabric.mod.json'))
        assert info['id']=='qfx-engine' and mod['depends']['qfx-engine']=='='+info['version']
    assert not any('FrameLog' in n or 'coppergolem' in n or 'Observer' in n for n in f.namelist())
with zipfile.ZipFile(io.BytesIO(data)) as z:
    assert z.testzip()==None and len(z.namelist())==len(set(z.namelist()))
    files={k:json.loads(z.read(k)) for k in z.namelist() if k.endswith(('.json','.mcmeta'))}
    assert files['pack.mcmeta']['pack']['min_format']==[97,1]
    counts={}
    for n,record in files.items():
        if not n.startswith('assets/qfx/items/'):continue
        key=record['model']['model'].split(':')[1]
        model=files['assets/qfx/models/'+key+'.json']
        if key.startswith('item/vesper_'):
            assert model['elements'] and model['textures']['t']=='qfx:'+key
            continue
        if key.startswith('item/tile/'):
            assert model['textures']['t']=='qfx:'+key
            continue
        if key=='item/eclipse_veil':
            assert model['textures']['t']==dict(sprite='qfx:item/eclipse_vesper',force_translucent=True)
            continue
        page=int(key.split('_')[-1]) if key.startswith('item/brick_') else None
        png=z.read('assets/qfx/textures/'+('item/field' if page!=None else key)+'.png')
        atlas=np.asarray(Image.open(io.BytesIO(png)))
        counts[key]=len(model['elements'])
        for i,e in enumerate(model['elements']):
            uv=np.floor(np.array(e['faces']['south']['uv'])*atlas.shape[0]/16).astype(int)
            j=i if page==None else page*512+i
            x=4*(j%128);y=2*(j//128)
            slot=i+96 if key=='item/surface' else i if page==None else j+960
            if page!=None or key=='item/surface':assert e['faces']['south']['tintindex']==i
            assert list(uv)==[x,y,x+1,y+1]
            assert tuple(atlas[y,x+2,[0,2]])==(94,161)
            for j in range(4):assert tuple(atlas[y+j//2,x+j%2,:3])==(228+j,slot//256,slot%256)
    for tier,steps in [('high',3),('show',6)]:
        passes=files[f'assets/qfx/post_effect/{tier}.json']['passes']
        assert len(passes)==steps
        ready={'minecraft:main'}
        for op in passes:
            assert 'assets/qfx/shaders/'+op['fragment_shader'].split(':')[1]+'.fsh' in z.namelist()
            inputs={i['target'] for i in op['inputs']}
            assert inputs<=ready and op['output'] not in inputs
            ready.add(op['output'])
    body=np.array(Image.open(io.BytesIO(z.read('assets/qfx/textures/item/actor_v2.png'))))[:,:,:3]
    sweep=np.array(Image.open(io.BytesIO(z.read('assets/qfx/textures/item/sweep.png'))))[:,:,:3]
    assert np.array_equal(body[240:482,:64],sweep[240:482,:64])
def rotation(p):
    bits=int.from_bytes(p[:2].tobytes(),'little')
    idx=(bits>>45)&3
    v=np.array([((bits>>k)&32767)/16383.5-1 for k in (0,15,30)])/np.sqrt(2.)
    return np.insert(v,idx,np.sqrt(max(0.,1.-v@v)))
def rotate(q,p):
    t=2*np.cross(q[:3],p)
    return p+q[3]*t+np.cross(q[:3],t)
def pivot(p):
    return (p[2].astype(float)*256+p[3]-32768)/4096.
rerr=[];tip=[]
for i in range(241):
    R,B=pose(i*.5)
    for j in range(15):
        p=body[241+i,j*4:j*4+4];q=rotation(p)
        M=np.stack([rotate(q,v) for v in np.eye(3)],axis=1)
        rerr.append(float(np.degrees(np.arccos(np.clip((np.trace(R[j].T@M)-1)/2,-1,1)))))
        if j==10:tip.append(pivot(p)+rotate(q,np.array([0.,0.,2.578])))
miss=float(np.linalg.norm(tip[136]-np.array([1.55,.06,2.1])))
assert miss<.001 and max(rerr)<.01
assert np.linalg.norm(tip[-1]-tip[0])<.001
print(json.dumps({'sha256':hashlib.sha256(data).hexdigest(),'mesh_quads':counts,'samples':len(rerr),'max_deg':max(rerr),'socket_contact_error_blocks':miss,'tick':68,'loop_closure':True},indent=2))
