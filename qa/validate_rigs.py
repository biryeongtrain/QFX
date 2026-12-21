"""Re-read the pack independently of the game's GLSL, and check import and bake invariants."""
import numpy as np
import json, sys, tempfile, zipfile, io, copy
from pathlib import Path
from PIL import Image
from make_aster import make
root=Path(__file__).resolve().parent.parent
sys.path.insert(0,str(root/'tools'))
from rig import Scene,sample
from blockbench import CubeScene
from art import pose

def decode(sheet,idx,frame):
    bones=sheet[0,512,0];stride=128//int(bones)
    start=8*((frame%stride)*int(bones)+idx)
    raw=sheet[384+frame//stride,start:start+8,:3].astype(float)
    return (raw[::2]*256+raw[1::2]-32768).T/[8192.,8192.,8192.,1024.]
def exercise(rig,clip,z):
    asset='assets/qfx/textures/item/rig/'+rig.name+'/'+clip+'.png'
    sheet=np.array(Image.open(io.BytesIO(z.read(asset))))
    assert sheet.shape==(1024,1024,4)
    frames=int.from_bytes(sheet[0,512,1:3].tobytes(),'big')
    rows=[]
    maxrest=0;maxweight=0
    for i,(xyz,n,j,w,*_) in enumerate(rig.triangles):
        rec=sheet[128+i//32,32*(i%32):32*(1+i%32),:3]
        for v,k in enumerate([0,2,1]):
            x=7*k;pos=(rec[x].astype(float)*256+rec[x+1]-32768)/512.
            assert np.max(np.abs(pos-xyz[v]))<=1/1024+1e-8
            a=rec[x+3:x+6].flatten()
            assert np.array_equal(a[:4],j[v]) and np.array_equal(a[4:8],w[v]) and sum(map(int,a[4:8]))==255
            rows.append([*pos,*xyz[v],*j[v],*(w[v]/255.)])
    points=np.array(rows)[::13]
    ids=points[:,6:10].astype(int);weights=points[:,10:14]
    pose_error=0.;shift=0.
    for f in sorted(set([0,1,2,frames//4,frames//2,frames*3//4,frames])):
        palette=np.array([decode(sheet,i,f) for i in range(len(rig.bindings))])
        expected=rig.matrices(clip,rig.clips[clip][0]*f/frames)
        def project(m,vertices):
            blend=(m[ids]*weights[:,:,None,None]).sum(axis=1)
            return (blend[:,:,:3]@vertices[:,:,None])[:,:,0]+blend[:,:,3]
        src=project(expected,points[:,3:6]);gpu=project(palette,points[:,:3])
        pose_error=max(pose_error,float(np.linalg.norm(src-gpu,axis=1).max()))
        if f==0:first=gpu
        shift=max(shift,float(np.linalg.norm(gpu-first,axis=1).max()))
    assert pose_error<.004 and shift>.1
    return dict(vertices=len(rows),frames=frames+1,max_sampled_position_error=pose_error,travel=shift)

def run():
    results={}
    with zipfile.ZipFile(root/'build/qfx.zip') as z:
        for rig in [Scene(root/'rigs/aster.glb'),CubeScene(root/'rigs/orbit.bbmodel')]:
            for name in rig.clips:results[rig.name+'/'+name]=exercise(rig,name,z)
        f=np.array(Image.open(io.BytesIO(z.read('assets/qfx/textures/item/arena.png'))))
        endpoints=f[210:451,:16,:3].astype(float)/255*[5.2,5.6,4.4]+[-3.55,0,-.6]
        expected=[]
        for i in range(241):
            r,b=pose(i/2);expected.append(b[10]+r[10]@[0,0,2.578])
        err=np.linalg.norm(endpoints[:,15]-expected,axis=1)
        assert err.max()<.02
        results['shadow_tip_proxy_max']=float(err.max())
    with tempfile.TemporaryDirectory() as tmp:
        p=Path(tmp)/'aster.gltf';make(p)
        a=Scene(p);b=Scene(root/'rigs/aster.glb')
        for name in a.clips:
            for t in [0.,.093,.5,1.,2.7,3.]:assert np.allclose(a.matrices(name,t),b.matrices(name,t))
        obj=json.loads(p.read_text())
        for mode in ('cycle','bounds','uri','gradient'):
            bad=copy.deepcopy(obj)
            if mode=='cycle':bad['nodes'][0]['children']=[0]
            if mode=='bounds':bad['bufferViews'][0]['byteLength']=100000000
            if mode=='uri':bad['buffers'][0]['uri']='../escape.bin'
            if mode=='gradient':bad['animations'][0]['samplers'][0]['interpolation']='unknown'
            p.write_text(json.dumps(bad))
            try:Scene(p)
            except ValueError:pass
            else:raise AssertionError('accepted '+mode)
    t=np.array([0.,1.]);v=np.array([[0.],[2.]])
    assert np.allclose(sample(t,v,'STEP',.6,False),[0.])
    assert np.allclose(sample(t,v,'LINEAR',.6,False),[1.2])
    assert np.allclose(sample(t,np.array([[0],[0],[0],[0],[2],[0]]),'CUBICSPLINE',.5,False),[1.])
    assert np.allclose(sample(t,np.array([[0,0,0,1],[0,0,0,-1]],float),'LINEAR',.5,True),[0,0,0,1])
    results['format_parity']='GLB + embedded GLTF, 12 timestamps OK'
    results['validation']='cycle, bounds, URI, interpolation rejected'
    print(json.dumps(results,indent=2))
if __name__=='__main__':run()

