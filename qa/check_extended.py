"""Re-decode 0.4 features and check the two optional compressed file paths."""
import base64,io,json,sys,zipfile,tempfile
from pathlib import Path
import numpy as np
from PIL import Image
root=Path(__file__).resolve().parent.parent
sys.path.insert(0,str(root/'tools'))
from rig import Scene
from blockbench import CubeScene
from layers import weights
from geometry import constraints

def triangle(folder,mode):
    pts=np.array([[0,0,0],[1,0,0],[0,1,0]],np.float32)
    idx=np.array([0,1,2],np.uint32)
    prim=dict(attributes={'POSITION':0},indices=1)
    accessors=[dict(componentType=5126,count=3,type='VEC3'),dict(componentType=5123,count=3,type='SCALAR')]
    if mode=='KHR_draco_mesh_compression':
        import DracoPy as draco
        buf=draco.encode(pts,idx.reshape(1,3),preserve_order=True)
        views=[dict(buffer=0,byteLength=len(buf))]
        prim['extensions']={mode:dict(bufferView=0,attributes=dict(POSITION=0))}
        buffers=[{'byteLength':len(buf)}]
    else:
        import meshoptimizer as mesh
        vertex=mesh.encode_vertex_buffer(pts)
        buf=vertex+mesh.encode_index_buffer(idx)
        buffers=[dict(byteLength=len(buf)),dict(byteLength=42,extensions={mode:dict(fallback=True)})]
        views=[]
        for i,(kind,src,n,off,step) in enumerate([('ATTRIBUTES',0,len(vertex),0,12),('TRIANGLES',len(vertex),len(buf)-len(vertex),36,2)]):
            accessors[i]['bufferView']=i
            views.append(dict(buffer=1,byteOffset=off,byteLength=step*3,extensions={mode:dict(buffer=0,byteOffset=src,byteLength=n,byteStride=step,count=3,mode=kind)}))
    buffers[0]['uri']='data:application/octet-stream;base64,'+base64.b64encode(buf).decode()
    obj=dict(asset=dict(version='2.0'),extensionsRequired=[mode],extensionsUsed=[mode],
             nodes=[dict(mesh=0)],meshes=[dict(primitives=[prim])],buffers=buffers,bufferViews=views,accessors=accessors)
    f=folder/'packed.gltf';f.write_text(json.dumps(obj))
    scene=Scene(f)
    assert len(scene.triangles)==1
    assert np.allclose(scene.triangles[0][0],pts,atol=.001)
    sheet=np.zeros((1024,1024,4),np.uint8);scene.bake(sheet,'rest')
    assert np.any(sheet[128,:,:3])
    return dict(inputBytes=len(buf),triangles=1,source='temporary glTF',status='decoded and baked')

def inspect():
    result={}
    with zipfile.ZipFile(root/'qfx-engine/build/qfx-engine.zip') as z:
        def image(path):return np.array(Image.open(io.BytesIO(z.read('assets/qfx/textures/'+path+'.png'))))
        atlas=image('effect/shadows')
        index=json.loads(z.read('qfx-shadow.json'))
        bound=0
        for key,meta in index.items():
            start=meta['id']*6
            header=atlas[0,start:start+6,:3].astype(int)@[65536,256,1]
            assert header.tolist()==[meta['start'],meta['count'],meta['ms'],meta['extent']*8,meta['offset']*8,meta['span']*8]
            assert bound==meta['start']
            for i in range(meta['count']):
                x=(bound%(atlas.shape[1]//128))*128;y=bound//(atlas.shape[1]//128)*128
                field=atlas[y+2:y+126,x+2:x+126]
                for k in (0,2):
                    mask=field[:,:,k]>0
                    assert mask.any() and (field[:,:,k][mask]>=field[:,:,k+1][mask]).all()
                bound+=1
        result['depthMaps']=dict(frames=bound,directions=2,bytes=int(atlas.size))
        bird=Scene(root/'rigs/solstice.glb')
        sheet=image('item/rig/solstice/flare')
        assert len(bird.pbr)==9
        for i,pixels in bird.pbr.items():
            x=i%8*128;y=512+i//8*128
            assert np.array_equal(sheet[y:y+128,x:x+128],pixels)
        curve,n=sheet[0,514,:2].astype(int)@[256,1],int(sheet[0,514,2])
        start=sheet[0,515,:2].astype(int)@[256,1]
        assert n==2 and start<512
        frames=sheet[0,512,1:3].astype(int)@[256,1]
        table=sheet[curve:start].reshape(-1,4)[:(frames+1)*n,:2].astype(int)@[256,1]
        table=(table.reshape(-1,n)-32768)/4096.
        assert np.max(np.abs(table-[weights(bird,'flare',3*f/frames) for f in range(frames+1)]))<.000123
        error=0.;used=0
        for i,(node,dp,dn) in bird.morph.items():
            for k,v in enumerate([0,2,1]):
                x=(i%32)*32+k*7
                serial=sheet[128+i//32,x+5:x+7,2].astype(int)@[256,1]
                if not serial:
                    assert not np.any(dp[v]);continue
                used+=1;ix=serial-1;u=(ix%32)*32
                rec=sheet[start+ix//32,u:u+32,:3].astype(int)
                assert rec[0,1]==2
                delta=(rec[[1,4]]*256+rec[[2,5]]-32768)/2048.
                error=max(error,float(np.max(abs(dp[v]-delta))))
        assert error<=1/4096. and used>100
        result['morph']=dict(maxAxisError=error,vertices=used,weightSamples=int(len(table)),materialMaps=len(bird.pbr))
        helix=CubeScene(root/'rigs/helix.bbmodel')
        diffs=[]
        for t in np.linspace(0,4,161):
            m=helix.matrices('reach',t)
            hand=m[helix.bindings['hand']]@[30/16,36/16,6/16,1]
            goal=m[helix.bindings['goal']]@[0,36/16,6/16,1]
            diffs.append(np.linalg.norm(hand-goal))
        assert max(diffs)<.002
        result['ik']=dict(poses=161,maxError=float(max(diffs)),meshTriangles=8)
        # Guard against accepting a disconnected chain.
        try:constraints([dict(root=0,end=1,target=2)],['a','b','c'],{1:-1})
        except ValueError:pass
        else:raise AssertionError('invalid IK chain accepted')
    if '--codecs' in sys.argv:
        with tempfile.TemporaryDirectory() as folder:
            for codec in ['KHR_draco_mesh_compression','EXT_meshopt_compression']:
                result[codec]=triangle(Path(folder),codec)
    print(json.dumps(result,indent=2))
if __name__=='__main__':inspect()
