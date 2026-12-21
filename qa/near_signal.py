"""Measure correlation with 0.8's screen-space coverage noise on unmodified capture pixels."""
from pathlib import Path
import sys,json
from PIL import Image
import numpy as np

def measure(path):
    image=np.asarray(Image.open(path),dtype=np.float32)[:,:,:3]
    assert image.shape==(1080,1920,3)
    # Exclude status overlays and outside edges. Local contrast keeps large-scale
    # shading from dominating. Take a per-tile magnitude so signs cannot cancel.
    rgb=image[204:908,160:1760]
    high=rgb-.25*(image[203:907,160:1760]+image[205:909,160:1760]+image[204:908,159:1759]+image[204:908,161:1761])
    def tiles(a):
        return a.reshape(22,32,50,32,-1).transpose(0,2,1,3,4).reshape(1100,1024,-1)
    values=tiles(high)
    values-=values.mean(1,keepdims=True)
    y,x=np.mgrid[204:908,160:1760].astype(np.float32)+.5
    result={}
    for name,screen_y in [('bottom_left',1080-y),('top_left',y)]:
        mask=tiles((52.982*((x*.06711056+screen_y*.00583715)%1))%1)
        mask-=mask.mean(1,keepdims=True)
        slopes=np.abs((values*mask).sum(1)/(mask*mask).sum(1)).mean(1)
        result[name]={'mean':round(float(np.mean(slopes)),4),'p95':round(float(np.percentile(slopes,95)),4),
                      'over5':int((slopes>5).sum())}
    return result

if __name__=='__main__':
    print(json.dumps({Path(p).name:measure(p) for p in sys.argv[1:]},indent=2))
