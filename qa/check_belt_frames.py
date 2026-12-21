"""Compare unedited 1920x1080 Vision captures from the separate HUD exercise.
The fixed part of the emblem and the two lower rails must be invariant while
the scene, counters and hotkeys change. Check actual heart pixels on return.
"""
from pathlib import Path
from PIL import Image
import numpy as np
import sys

def read(root,key):
    img=Image.open(root/(key+'.png'))
    assert img.size==(1920,1080),img.size
    return np.asarray(img.convert('RGB'))[-320:].astype('int16')

def region(frame,scale,x0,x1,lower,upper):
    mid=frame.shape[1]//2
    return frame[len(frame)-upper*scale:len(frame)-lower*scale,mid+x0*scale:mid+x1*scale]

def fingerprint(frame,scale):
    return np.concatenate([region(frame,scale,*r).reshape(-1,3)
          for r in [(-21,21,2,46),(-90,-24,2,7),(28,89,3,15)]])

def compare(root,scale,phases,outside):
    first=read(root,phases[0])
    sample=fingerprint(first,scale)
    assert sample.std()>28
    for key in phases[1:]+outside:
        img=read(root,key)
        eq=(np.abs(sample-fingerprint(img,scale))<=3).all(axis=-1).mean()
        print('GUI',scale,key,'fixed belt pixel agreement',round(100*eq,3))
        if key in outside:assert eq<.5
        else:assert eq>.985
    count=[]
    if scale==4:
        for key in ['inventory12','heavy12','return12']:
            img=read(root,key)
            hearts=region(img,scale,-91,-10,30,41)
            r,g,b=hearts.transpose(2,0,1)
            count.append(int(((r>220)&(g<45)&(b<45)).sum()))
        print('bright red native heart pixels before / raid / after',count)
        assert min(count[0],count[-1])>600 and count[1]<count[0]*.05

if __name__=='__main__':
    root=Path(sys.argv[1])
    compare(root,3,['arrive12','battle12','danger12','eclipse12'],['town12','home12'])
    compare(root,4,['heavyTitle12','heavy12','lost12','wiped12','wipedEnd12'],['inventory12','return12'])
