"""Optional offline codecs. The server never executes or loads importer plug-ins."""
import numpy as np
import math

def compressed_views(obj,buffers):
    for view in obj.get('bufferViews',[]):
        ext=view.get('extensions',{}).get('EXT_meshopt_compression')
        if not ext:continue
        try:import meshoptimizer as mesh
        except ImportError as exc:raise ValueError('Install meshoptimizer for compressed glTF buffers') from exc
        stride=int(ext['byteStride']);count=int(ext['count']);mode=ext['mode']
        source=buffers[ext['buffer']];start=ext.get('byteOffset',0);end=start+ext['byteLength']
        if not (0<=start<end<=len(source) and count>0 and stride>0 and count*stride==view['byteLength']<=64000000):
            raise ValueError('compressed buffer bounds')
        data=source[start:end];kind=ext.get('filter','NONE')
        if mode=='ATTRIBUTES':
            if stride%4 or stride>256:raise ValueError('invalid compressed stride')
            block=mesh.decode_vertex_buffer(count,stride,data)
            if kind!='NONE':
                filters={'OCTAHEDRAL':(mesh.decode_filter_oct,(4,8)),'QUATERNION':(mesh.decode_filter_quat,(8,)),
                         'EXPONENTIAL':(mesh.decode_filter_exp,range(4,257,4))}
                if kind not in filters or stride not in filters[kind][1]:raise ValueError('unsupported meshopt filter')
                block=filters[kind][0](block.view(np.uint8),count,stride)
        elif mode in ('TRIANGLES','INDICES') and stride in (2,4) and kind=='NONE':
            if mode=='TRIANGLES' and count%3:raise ValueError('invalid triangle count')
            decode=mesh.decode_index_buffer if mode=='TRIANGLES' else mesh.decode_index_sequence
            block=decode(count,4,data)
            if stride==2 and block.max()>65535:raise ValueError('index overflow')
            block=block.astype('<u2' if stride==2 else '<u4')
        else:raise ValueError('unsupported meshopt mode')
        buf=block.tobytes()
        if len(buf)!=view['byteLength']:raise ValueError('meshopt output length')
        view['byteOffset']=0;view['buffer']=len(buffers);buffers.append(buf)

def draco(scene,primitive):
    ext=primitive.get('extensions',{}).get('KHR_draco_mesh_compression')
    if not ext:return
    try:import DracoPy
    except ImportError as exc:raise ValueError('Install DracoPy for KHR_draco_mesh_compression') from exc
    mesh=DracoPy.decode(bytes(scene.view(ext['bufferView'])))
    decoded={attr['unique_id']:attr['data'] for attr in mesh.attributes}
    for name,i in ext['attributes'].items():
        if i not in decoded:raise ValueError('Draco attribute missing')
        scene.decoded[primitive['attributes'][name]]=decoded[i]
    if 'indices' in primitive:scene.decoded[primitive['indices']]=mesh.faces.reshape(-1,1)
    elif len(mesh.faces):raise ValueError('Draco mesh needs an index accessor')

def solve_ik(world,parents,chain,end,target,iterations,weight):
    """CCD applied to world matrices in bind units, including all child branches."""
    for _ in range(iterations):
        if np.linalg.norm(world[end][:3,3]-target)<1e-5:break
        for j in chain:
            origin=world[j][:3,3].copy()
            a=world[end][:3,3]-origin;b=target-origin
            product=np.linalg.norm(a)*np.linalg.norm(b)
            if product<1e-10:continue
            axis=np.cross(a,b);length=np.linalg.norm(axis)
            if length<1e-10:
                if a@b>=0:continue
                axis=np.cross(a,np.eye(3)[np.argmin(abs(a))]);length=np.linalg.norm(axis)
            x,y,z=axis/length
            S=np.array([[0,-z,y],[z,0,-x],[-y,x,0]])
            t=math.acos(np.clip(a@b/product,-1,1))*weight
            rot=np.eye(3)+math.sin(t)*S+(1-math.cos(t))*(S@S)
            for k in range(len(world)):
                parent=k
                while parent>=0 and parent!=j:parent=parents.get(parent,-1)
                if parent==j:
                    world[k][:3,:3]=rot@world[k][:3,:3]
                    world[k][:3,3]=origin+rot@(world[k][:3,3]-origin)

def constraints(items,names,parents):
    result=[]
    def resolve(s):
        indices=[i for i,x in enumerate(names) if x==s or i==s]
        if len(indices)!=1:raise ValueError('IK name missing or ambiguous '+str(s))
        return indices[0]
    for item in items:
        end=resolve(item['end']);root=resolve(item['root']);target=resolve(item['target'])
        chain=[];n=end
        while n!=root:
            n=parents.get(n,-1)
            if n<0 or len(chain)>32:raise ValueError('IK root must be an ancestor within 32 joints')
            chain.append(n)
        iterations=int(item.get('iterations',10));weight=float(item.get('weight',1))
        if not chain or target in chain or target==end or not 1<=iterations<=32 or not 0<weight<=1:
            raise ValueError('invalid IK constraints')
        result.append((chain,end,target,iterations,weight))
    return result

def apply(world,parents,ik):
    for chain,end,target,it,w in ik:
        solve_ik(world,parents,chain,end,world[target][:3,3].copy(),it,w)

