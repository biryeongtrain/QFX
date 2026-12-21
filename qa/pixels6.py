"""Check the frozen 4x4 shadow field and indoor & outdoor reflection changes."""
from pathlib import Path
import numpy as np
from PIL import Image
import sys,json


def capture(folder,key):
    with Image.open(folder/(key+'.png')) as im:
        assert im.size==(1920,1080)
        return np.asarray(im.convert('RGB'),dtype=np.int16)


def box(image,x,y,x1,y1):
    return image[round(y*1080):round(y1*1080),round(x*1920):round(x1*1920)]


def check(d):
    base=capture(d,'off')
    groups={}
    for key in ['all','flip','later']:
        im=capture(d,key)
        # Reject changes on the character by insisting on a bright white receiver in the control.
        newlyDark=(base.min(axis=2)>180)&(im.max(axis=2)<135)
        counts=[]
        for j,y in enumerate([.204,.387,.597,.834]):
            row=[]
            for x in [.332,.442,.554,.666]:
                x=.5+(x-.5)*(1+(j*.059))
                if key=='flip':area=box(newlyDark,x-.079,y-.036,x-.008,y+.105)
                else:area=box(newlyDark,x+.009,y-.118,x+.088,y+.032)
                row.append(int(area.sum()))
            counts.append(row)
        assert min(map(min,counts))>120,(key,counts)
        groups[key]=counts
    report=dict(shadowPixels=groups,gate={},ceiling={})
    for key in ['plain','clear','red','blue','gold','layers','closed','closedB']:
        image=capture(d,key)
        visible=box(image,.46,.395,.54,.51)
        reflection=box(image,.465,.625,.535,.683)
        report['gate'][key]=dict(wall=np.median(visible,axis=(0,1)).tolist(),
            water=np.median(reflection,axis=(0,1)).tolist(),std=np.std(reflection,axis=(0,1)).round(2).tolist())
    gate=report['gate']
    assert all(entry['wall']==gate['plain']['wall'] for entry in gate.values())
    assert gate['red']['water'][0]-gate['blue']['water'][0]>18
    assert gate['blue']['water'][2]-gate['red']['water'][2]>14
    assert gate['gold']['water'][0]-gate['blue']['water'][0]>20
    assert max(abs(a-b) for a,b in zip(gate['closed']['water'],gate['closedB']['water']))<=5
    for i in range(7):
        image=capture(d,'up'+str(i))
        water=box(image,.425,.57,.575,.775)
        report['ceiling'][str(i)]=np.median(water,axis=(0,1)).tolist()
    c=report['ceiling']
    assert c['3'][0]-c['2'][0]>10 and c['2'][2]-c['3'][2]>10
    assert max(abs(a-b) for a,b in zip(c['0'],c['6']))<=5
    return report


if __name__=='__main__':
    folder=Path(sys.argv[1])
    marks=check(folder)
    print(marks)
    (folder/'pixels.json').write_text(json.dumps(marks,indent=2)+'\n')
