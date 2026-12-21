"""Bake depth-tested cubemap radiance from actual scene triangles, plus GPU shadow input."""
import numpy as np
from art import pose, bake_sky

# face local screen right, down, forward. Same convention in the world scanner and fragment stage.
FACES=np.array([[[0,0,-1],[0,-1,0],[1,0,0]],[[0,0,1],[0,-1,0],[-1,0,0]],
                [[1,0,0],[0,0,1],[0,1,0]],[[1,0,0],[0,0,-1],[0,-1,0]],
                [[1,0,0],[0,-1,0],[0,0,1]],[[-1,0,0],[0,-1,0],[0,0,-1]]],float)

def rasterize(faces,sky=None,eye=(0,.71,0),n=320):
    out=sky.copy() if sky is not None else np.full((n*2,n*3,4),255,np.uint8)
    p=np.array([f[0] for f in faces])-np.array(eye)
    normal=np.cross(p[:,2]-p[:,0],p[:,3]-p[:,0])
    normal/=np.maximum(np.linalg.norm(normal,axis=1,keepdims=True),1e-10)
    col=np.array([f[1] for f in faces])
    shader=np.array([f[2] for f in faces])
    # Sky and the receiving sheet cannot reflect themselves.
    base=col*(.39+.72*np.maximum(0,normal@np.array([-.45,.81,.39])))[:,None]
    base[shader==1]=col[shader==1]*1.16
    color=base.clip(0,255).astype(np.uint8)
    xx,yy=np.meshgrid(np.arange(n)+.5,np.arange(n)+.5)
    raylen=np.sqrt(1+(xx*2/n-1)**2+(yy*2/n-1)**2)
    for face,axes in enumerate(FACES):
        layer=out[face//3*n:face//3*n+n,face%3*n:face%3*n+n]
        zbuf=np.full((n,n),42.5)
        view=p@axes.T
        keep=(view[:,:,2].max(1)>.03)&(shader!=4)
        for axis in range(2):
            for sign in [-1,1]:keep&=np.max(view[:,:,2]+sign*view[:,:,axis],axis=1)>=0
        for i in np.flatnonzero(keep):
            for inds in [[0,2,3],[0,3,1]]:
                tri=view[i,inds]
                if tri[:,2].min()<=.03:
                    pts=[]
                    for a,b in zip(tri,np.roll(tri,-1,axis=0)):
                        if a[2]>.03:pts.append(a)
                        if (a[2]>.03)!=(b[2]>.03):pts.append(a+(.03-a[2])/(b[2]-a[2])*(b-a))
                    if len(pts)<3:continue
                    tri=np.array(pts)
                uv=(tri[:,:2]/tri[:,2,None]+1)*(.5*n)
                for k in range(1,len(uv)-1):
                    (ax,ay),(bx,by),(cx,cy)=uv[[0,k,k+1]]
                    den=(by-cy)*(ax-cx)+(cx-bx)*(ay-cy)
                    if abs(den)<.00001:continue
                    x0=max(0,int(min(ax,bx,cx)));x1=min(n,1+int(max(ax,bx,cx)))
                    y0=max(0,int(min(ay,by,cy)));y1=min(n,1+int(max(ay,by,cy)))
                    if x0>=x1 or y0>=y1:continue
                    sl=np.s_[y0:y1,x0:x1]
                    x=xx[sl]-cx;y=yy[sl]-cy
                    a=((by-cy)*x+(cx-bx)*y)/den
                    b=((cy-ay)*x+(ax-cx)*y)/den
                    c=1-a-b
                    inv=a/tri[0,2]+b/tri[k,2]+c/tri[k+1,2]
                    dist=raylen[sl]/np.maximum(1e-8,inv)
                    mask=(a>=-1e-6)&(b>=-1e-6)&(c>=-1e-6)&(dist<zbuf[sl])
                    zbuf[sl][mask]=dist[mask]
                    layer[sl][:,:,:3][mask]=color[i]
        layer[:,:,3]=np.rint(zbuf*6).clip(1,255).astype('uint8')
    return out

def courtyard(atlas,faces):
    atlas[176:816,:960]=rasterize(faces,bake_sky(False))

def skeleton(atlas):
    # These are moving occluder endpoints, not shadow images. Direction, widening and occlusion run per fragment.
    for f in range(241):
        rot,j=pose(f*.5)
        def local(b,x,y,z):return j[b]+rot[b]@np.array([x,y,z])
        pts=[j[0],j[1],j[1],local(1,0,.79,0),j[2],j[4],j[2],j[10],j[4],local(5,0,-.45,.24),
             j[6],local(7,0,-.64,.12),j[8],local(9,0,-.64,.09),j[10],local(10,0,0,2.578)]
        # Endpoints control only the penumbra. Do not quantize the visible rig or its sockets here.
        lo=np.array([-3.55,0.,-.60]);span=np.array([5.2,5.6,4.4])
        codes=np.rint((np.array(pts)-lo)*255/span).astype(int)
        if codes.min()<0 or codes.max()>255:raise ValueError('shadow endpoint outside local bounds')
        atlas[210+f,:16,:3]=codes

