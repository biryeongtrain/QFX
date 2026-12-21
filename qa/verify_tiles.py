"""Compare the diagnostic shader's row fingerprints to the installed version's first frame.
The normal live renderer does not include this verification pass. No images extracted.
Usage: python3 qa/verify_tiles.py directory [minecraft-client.jar]
"""
from pathlib import Path
import json, zipfile, re, sys, io
from PIL import Image


def fingerprint(values):
    h=2166136261
    for n in values:
        h=((h ^ n)*16777619)&0xffffffff
    return h&0xffffff


def validate(d,jar):
    proof=Image.open(d/'proof.png').convert('RGB')
    assert proof.size==(1920,1080)
    events=(d/'tiles.txt').read_text()
    slots={int(i):name for i,name in re.findall(r'tile slot=(\d+) texture=(\w+)',events)}
    checks={}
    with zipfile.ZipFile(jar) as client:
        for slot,name in sorted(slots.items()):
            image=Image.open(io.BytesIO(client.read('assets/minecraft/textures/block/'+name+'.png'))).convert('RGBA')
            assert image.width==16
            hits=[0,0]
            for row in range(16):
                for member in [0,1]:
                    raw=[v for x in range(16) for v in image.getpixel((x,row))[3*member:3+member]]
                    actual=proof.getpixel((slot*2+member,1079-row))
                    if fingerprint(raw)==int.from_bytes(bytes(actual),'big'):hits[member]+=1
            checks[name]=dict(rgbRows=hits[0],alphaRows=hits[1],animated=image.height!=16,
                              alphaRange=list(image.getchannel('A').getextrema()))
    for name,row in checks.items():
        if not row['animated']:
            assert row['rgbRows']==row['alphaRows']==16,(name,row)
    assert {'bookshelf','red_stained_glass','glass','blue_stained_glass','gold_block'}.issubset(checks)
    return checks


if __name__=='__main__':
    d=Path(sys.argv[1])
    result=validate(d,Path(sys.argv[2]) if len(sys.argv)>2 else Path.home()/'.gradle/caches/fabric-loom/26.3/minecraft-client.jar')
    print(json.dumps(result))
    (d/'tiles.json').write_text(json.dumps(result,indent=2)+'\n')
