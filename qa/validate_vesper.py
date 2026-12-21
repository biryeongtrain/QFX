"""Audit the finished pack's skeleton, weapon point, motion clock, uniforms and sound files."""
import hashlib,io,json,sys,zipfile
from pathlib import Path
import numpy as np
from PIL import Image
root=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(root/'tools'))
import vesper
pack=(root/'build/qfx.zip').read_bytes()
with zipfile.ZipFile(io.BytesIO(pack)) as z:
    get=lambda k: json.loads(z.read(k))
    data=get('qfx-vesper.json')
    shape=np.array(data['path'])
    assert shape.shape==(16,121,6) and data['bones']==23
    assert data['impact']==vesper.IMPACT and data['travel']==vesper.TRAVEL
    def texture(name):return np.asarray(Image.open(io.BytesIO(z.read('assets/qfx/textures/item/eclipse_'+name+'.png'))))[:,:,:3]
    body=texture('vesper')
    for label in ('field','trail'):
        assert np.array_equal(body[:969,512:704],texture(label)[:969,512:704])
    assert body[980,512:528,:2].tolist()==list(map(list,zip(vesper.LENGTH,vesper.IMPACT)))
    assert np.array_equal(vesper.motion(),body[:969,512:704,:])
    def quaternion(texels):
        bits=int.from_bytes(texels.tobytes(),'little')
        j=(bits>>45)&3
        vec=np.array([((bits>>k)&32767)/16383.5-1 for k in (0,15,30)])/np.sqrt(2.)
        return np.insert(vec,j,np.sqrt(max(0.,1.-vec@vec)))
    errors=[]
    for clip,n in enumerate(vesper.LENGTH):
        for i in range(121):
            at=1+(clip%8)*121+i
            x=512+(clip//8)*96
            p=body[at,x:x+96].astype(int)
            assert np.array_equal(shape[clip,i,:3],p[2]*256+p[3]-32768)
            q=quaternion(body[at,x+20:x+22]);arm=np.array([0.,-4.45,0.])
            tip=arm+2*np.cross(q[:3],np.cross(q[:3],arm)+q[3]*arm)
            tip+=(p[22]*256+p[23]-32768)/2048
            errors.append(np.linalg.norm(tip-shape[clip,i,3:]/2048))
            assert np.isfinite(tip).all()
        if clip in [1,2,3,4,5,9,10,11,15]:
            assert np.linalg.norm(shape[clip,0]-shape[clip,-1])<8,clip
    # Launch deliberately ends in the first frame of the full-speed loop.
    loop=np.asarray(data['running'])
    assert loop.shape==(121,6)
    assert np.array_equal(shape[0,0],shape[1,0])
    assert np.array_equal(shape[0,120],loop[0]) and np.array_equal(loop[0],loop[120])
    for i,row in enumerate(loop):
        p=body[400+i,:92]
        xyz=p.astype(int)
        assert np.array_equal(row[:3],xyz[2]*256+xyz[3]-32768)
        q=quaternion(p[20:22]);arm=np.array([0.,-4.45,0.])
        tip=arm+2*np.cross(q[:3],np.cross(q[:3],arm)+q[3]*arm)
        tip+=(xyz[22]*256+xyz[23]-32768)/2048
        errors.append(np.linalg.norm(tip-row[3:]/2048))
    assert max(errors)<.002
    for role in ['blade','guard','cantor']:
        preset=get('assets/qfx/equipment/vesper_'+role+'.json')
        assert 'humanoid' in preset['layers']
        assert get('assets/qfx/items/order/'+role+'.json')['model']['model']=='qfx:item/vesper_'+role
    sounds=get('assets/qfx/sounds.json')
    assert len(sounds)==12
    for event,record in sounds.items():
        file=record['sounds'][0]['name'].split(':')[-1]+'.ogg'
        raw=z.read('assets/qfx/sounds/'+file)
        assert raw.startswith(b'OggS') and b'vorbis' in raw[:128]
        assert raw==(root/'score'/Path(file).name).read_bytes()
    counts={name:len(get('assets/qfx/models/item/eclipse_'+name+'.json')['elements']) for name in ('vesper','district','citadel','ruin','distant','wave','trail')}
    assert all(m<=8192 for m in counts.values())
    print(json.dumps(dict(pack_sha256=hashlib.sha256(pack).hexdigest(),counts=counts,poses=len(errors),
        travel=data['travel'],source=data['slam'],max_tip_error_blocks=max(errors),audio=len(sounds)),indent=2))
