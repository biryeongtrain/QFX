"""Measure pre-declared regions on the original 26.3 PNG captures.
Usage: python3 qa/screens.py /path/to/evidence/screenshots
No image synthesis, resizing or retouching.
"""
import sys,json
from pathlib import Path
from PIL import Image
import numpy as np
folder=Path(sys.argv[1])

def pixels(name):
    with Image.open(folder/(name+'.png')) as pic:
        assert pic.size==(1920,1080)
        return np.asarray(pic.convert('RGB'))

def region(pic,box):
    x,y,x1,y1=box
    return pic[round(y*1080):round(y1*1080),round(x*1920):round(x1*1920),:3].astype(float)

def rgb(pic,box):
    return np.rint(np.median(region(pic,box),axis=(0,1))).astype(int).tolist()

def value(pic,box):
    return round(float(np.mean(region(pic,box)@[.2126,.7152,.0722])),2)

def compare(a,b):
    d=abs(pixels(a).astype(np.int16)-pixels(b))
    return dict(mae=round(float(d.mean()),4),changed30=round(float(np.mean(d.max(2)>30)),6))

hidden=(.463,.63,.538,.679)
roof=(.369,.588,.445,.602)
areas=dict(northFloor=(.437,.301,.462,.32),northWall=(.616,.28,.623,.308),
           southFloor=(.401,.566,.422,.598),southWall=(.655,.649,.666,.676))
results=dict(occlusion={},outside={},shadows={},gallery={})
for k in ['gate','cover','amber','sealedA','sealedB']:
    img=pixels(k)
    results['occlusion'][k]=dict(direct=rgb(img,(.45,.423,.55,.497)),reflection=rgb(img,hidden))
for k in ['roof','green']:
    img=pixels(k)
    results['outside'][k]=dict(reflection=rgb(img,roof))
for k in ['wallOn','wallOff','wallMove','wallRev']:
    img=pixels(k)
    results['shadows'][k]={name:value(img,b) for name,b in areas.items()}
for a,b in [('gallery','full'),('gallery2','full'),('gallery','gallery2'),('side','sideFull')]:
    results['gallery'][a+'-'+b]=compare(a,b)
water=results['occlusion']
assert water['cover']['direct']==water['amber']['direct']
assert water['amber']['reflection'][0]-water['cover']['reflection'][0]>50
assert max(abs(a-b) for a,b in zip(water['sealedA']['reflection'],water['sealedB']['reflection']))<8
assert results['outside']['green']['reflection'][1]-results['outside']['roof']['reflection'][1]>35
for key in areas:
    assert results['shadows']['wallOff'][key]-results['shadows']['wallOn'][key]>30,key
assert max(group['mae'] for group in results['gallery'].values())<1.5
(folder/'pixels.json').write_text(json.dumps(results,indent=2)+'\n')
print(json.dumps(results))
