"""Build a compact light-space depth sequence from the exact deformed caster."""
import math,io
import numpy as np
from PIL import Image
from art import pose,P

def warden(faces):
    points=np.array([f[0] for f in faces])
    bones=np.array([f[3] for f in faces])
    bones2=np.array([f[4] for f in faces])
    w=np.array([f[5] for f in faces])[:,None,None]
    def at(a):
        rotation,position=pose(a)
        def project(index):
            return (points-P[index,None,:])@rotation[index].transpose(0,2,1)+position[index,None,:]
        v=(1-w)*project(bones)+w*project(bones2)
        return v[:,[0,2,3,0,3,1]].reshape(-1,3,3)
    return at

def imported(scene,clip):
    p=np.array([t[0] for t in scene.triangles])
    ids=np.array([t[2] for t in scene.triangles])
    w=np.array([t[3] for t in scene.triangles])/255.
    def at(t):
        seconds=t/20
        xyz=scene.deform(clip,seconds,p) if hasattr(scene,'deform') else p
        mats=scene.matrices(clip,seconds)
        blend=mats[ids[:,:,0]]*w[:,:,0,None,None]
        for k in range(1,4):
            if w[:,:,k].max()>0:blend+=mats[ids[:,:,k]]*w[:,:,k,None,None]
        return np.einsum('...ij,...j->...i',blend[:,:,:,:3],xyz)+blend[:,:,:,3]
    return at

def raster(tri,slope,extent,offset,span):
    xy=(tri[:,:,[0,2]]+tri[:,:,1:2]*slope)*(64./extent)+63.5
    lower=np.ceil(xy.min(axis=1)).astype(int).clip(0,127)
    size=(np.floor(xy.max(axis=1)).astype(int).clip(0,127)-lower+1).clip(0,128)
    total=size.prod(axis=1)
    result=np.zeros((128*128,2),np.uint8)
    result[:,1]=255
    # Chunk the expansion so large overlapping triangles cannot exhaust memory.
    cuts=np.searchsorted(total.cumsum(),np.arange(240000,total.sum(),240000))
    i0=0
    for i1 in [*cuts,len(tri)]:
        if i1==i0:continue
        counts=total[i0:i1]
        ix=np.repeat(np.arange(i0,i1),counts)
        i0=i1
        if not len(ix):continue
        flat=np.arange(len(ix))-np.repeat(counts.cumsum()-counts,counts)
        x=lower[ix,0]+flat%size[ix,0];y=lower[ix,1]+flat//size[ix,0]
        a=xy[:,0];b=xy[:,1]-a;c=xy[:,2]-a
        det=b[:,0]*c[:,1]-c[:,0]*b[:,1]
        good=np.abs(det)>1e-10
        inv=np.divide(1.,det,out=np.zeros_like(det),where=good)
        dx=x-a[ix,0];dy=y-a[ix,1]
        u=(dx*c[ix,1]-dy*c[ix,0])*inv[ix]
        v=(dy*b[ix,0]-dx*b[ix,1])*inv[ix]
        keep=good[ix]&(u>=0)&(v>=0)&(u+v<=1.)
        pos=(y*128+x)[keep]
        depths=tri[:,:,1]
        z=(1-u-v)*depths[ix,0]+u*depths[ix,1]+v*depths[ix,2]
        packed=np.rint((z[keep]+offset)*(255./span)).clip(1,255).astype(np.uint8)
        np.maximum.at(result[:,0],pos,packed)
        np.minimum.at(result[:,1],pos,packed)
    result=result.reshape(128,128,2)
    # A zero front and 255 back guarantee that every tap of a 4x4 footprint is clear.
    # A zero/zero pair is empty but close enough to require the full filter.
    present=result[:,:,0]!=0
    pad=np.pad(present,2)
    near=np.logical_or.reduce([pad[y:y+128,x:x+128] for x in range(5) for y in range(5)])
    result[:,:,1][near & ~present]=0
    return result

def volume(tri):
    """Supersample the skinned surface, then filter unsigned distances to 32 cubed.
    Do not fill interiors. Open meshes, blades and cloaks cast from either side."""
    low=tri.min(axis=(0,1))
    high=tri.max(axis=(0,1))
    gap=np.maximum((high-low)/14.,.008)
    bounds=np.stack([np.floor((low-gap)*256),np.ceil((high+gap)*256)]).astype(np.int64)
    if bounds.min() < -32768 or bounds.max() > 32767:
        raise ValueError('shadow pose outside signed 8.8 range')
    pos=(tri*256.-bounds[0])*(64./(bounds[1]-bounds[0]))
    steps=np.maximum(1,np.ceil(np.ptp(pos,axis=1).max(axis=1)*1.42)).astype(int)
    grid=np.full((64,64,64),64,np.uint8)
    # Barycentric samples include all edges. Bound temporary memory on large imports.
    for n in np.unique(steps):
        faces=pos[steps==n]
        u,v=np.tril_indices(n+1)
        basis=np.column_stack((n-u,u-v,v))/n
        batch=max(1,131072//len(u))
        for first in range(0,len(faces),batch):
            p=(basis@faces[first:first+batch]).reshape(-1,3).astype(np.int32)
            x,y,z=p.T
            grid[y,z,x]=0
    # Truncated separable Euclidean distance transform. Only distances <= 4 output
    # cells matter to the shader. Filter before downsampling to preserve thin limbs.
    for axis in range(3):
        src=np.moveaxis(grid,axis,0)
        dst=src.copy()
        for i in range(1,8):
            np.minimum(dst[i:],src[:-i]+i*i,out=dst[i:])
            np.minimum(dst[:-i],src[i:]+i*i,out=dst[:-i])
        grid=np.moveaxis(dst,0,axis)
    dist=np.sqrt(grid.astype(np.float32)).reshape(32,2,32,2,32,2).mean(axis=(1,3,5))
    return bounds+32768,np.rint(np.rint(dist*(31./8.))*(255./31.)).astype(np.uint8)

def volume_atlas(frames,emit):
    if not 0<len(frames)<=1024:raise ValueError('invalid Chroma frame count')
    # Each slab holds four consecutive Y planes in RGBA. The texture's bilinear
    # filter handles XZ; only every fourth Y interval needs a second lookup.
    atlas=np.zeros((4+32*math.ceil(len(frames)/16),4096,4),np.uint8)
    atlas[:4,:,3]=255
    for i,(bounds,grid) in enumerate(frames):
        x=i%16*256;y=4+i//16*32
        meta=atlas[i//256,(i%256)*4:(i%256)*4+4,:3]
        meta[::2]=bounds>>8;meta[1::2]=bounds&255
        atlas[y:y+32,x:x+256]=grid.reshape(8,4,32,32).transpose(2,0,3,1).reshape(32,256,4)
    png=io.BytesIO();Image.fromarray(atlas).save(png,format='PNG',compress_level=4)
    emit('assets/qfx/textures/effect/chroma_pose.png',png.getvalue())
    return atlas.shape[1],atlas.shape[0]

def bake(name,duration,at,volumes=None):
    count=min(128,max(2,round(duration)))
    frames=np.arange(count)*duration/count
    def direction(t):return np.array([1.02+.18*math.sin(t*math.pi/60),-.55+.12*math.cos(t*math.pi/60)])
    extent=1.;low=0.;high=.5
    for t in frames:
        p=at(t)
        extent=max(extent,float((abs(p[:,:,[0,2]])+abs(p[:,:,1:2]*direction(t))).max()))
        low=min(low,p[:,:,1].min());high=max(high,p[:,:,1].max())
    extent=math.ceil(extent*1.1*8)/8.
    offset=math.ceil((-low+.125)*8)/8.;span=math.ceil((high+offset+.125)*8)/8.
    data=np.zeros((math.ceil(count/16)*128,2048,4),np.uint8)
    for i,t in enumerate(frames):
        p=at(t)
        if volumes is not None:volumes.append(volume(p))
        y=i//16*128;x=i%16*128
        for j,sign in enumerate((1,-1)):
            data[y:y+128,x:x+128,2*j:2*j+2]=raster(p,sign*direction(t),extent,offset,span)
    return (data,count,duration,extent,offset,span)

def combine(shadows,emit):
    # All casts share the same post program and texture, even while swapping models.
    # Header occupies six texels per clip. Keep it outside sampled cell interiors.
    n=sum(m[1] for m in shadows.values())
    columns=16 if n<=512 else 32
    if n>1024 or len(shadows)>255:raise ValueError('split pack into <=1024 shadow frames, <=255 clips')
    atlas=np.zeros((math.ceil(n/columns)*128,128*columns,4),np.uint8)
    index={};base=0
    for key,(data,count,duration,extent,offset,span) in shadows.items():
        for frame in range(count):
            i=base+frame
            y=i//columns*128;x=i%columns*128
            sy=frame//16*128;sx=frame%16*128
            atlas[y:y+128,x:x+128]=data[sy:sy+128,sx:sx+128]
        index[key]=dict(id=len(index),start=base,count=count,ms=round(duration*50),extent=extent,offset=offset,span=span)
        base+=count
    for key,m in index.items():
        for j,k in enumerate(['start','count','ms','extent','offset','span']):
            value=round(m[k]*(8 if j>=3 else 1))
            atlas[0,m['id']*6+j]=[value>>16,(value>>8)&255,value&255,255]
    png=io.BytesIO();Image.fromarray(atlas).save(png,format='PNG')
    emit('assets/qfx/textures/effect/shadows.png',png.getvalue())
    emit('qfx-shadow.json',index)
    return atlas.shape[1],atlas.shape[0]
