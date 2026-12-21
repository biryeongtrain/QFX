"""Verify the public launch and the playable score in the installed QFX build."""
import sys, json, hashlib, re, zipfile, pathlib, struct
from raid_report import read

root=pathlib.Path(__file__).resolve().parents[1]
def pack():
    with zipfile.ZipFile(root/'build/qfx.zip') as z:
        events=json.loads(z.read('assets/qfx/sounds.json'))
        for name,duration in [('act1',72),('act2',60),('act3',48),('dawn',7.35),('descent',4.92)]:
            sound=events['vesper.'+name]['sounds'][0]
            assert sound['stream']==name.startswith('act')
            data=z.read('assets/qfx/sounds/vesper/'+name+'.ogg')
            start=data.index(b'\x01vorbis')
            channels,hz=struct.unpack_from('<BI',data,start+11)
            assert channels==2 and hz==44100
            granule=struct.unpack_from('<Q',data,data.rindex(b'OggS')+6)[0]
            assert granule==round(duration*hz)
            print(name,channels,hz,round(granule/hz,2),hashlib.sha256(data).hexdigest())
        for role in ['guard','blade','cantor']:
            model=json.loads(z.read('assets/qfx/models/item/vesper_'+role+'.json'))
            assert len(model['elements'])>=36
            assert {'firstperson_righthand','firstperson_lefthand','thirdperson_righthand','gui'}<=model['display'].keys()
        for count in (2,6,14,30):
            quads=json.loads(z.read(f'assets/qfx/models/item/eclipse_riposte{count}.json'))['elements']
            assert len(quads)==48*count
            assert all(q['faces']['south']['tintindex']==i//48 for i,q in enumerate(quads))
            assert all(t['default']==16777215 for t in json.loads(z.read(f'assets/qfx/items/eclipse/riposte{count}.json'))['model']['tints'])

def public(p):
    p=pathlib.Path(p)
    info=read(p)
    a,b=info['utc'];size=info['size']
    text=(p/'server.log').read_text()
    assert re.search(r'VESPER public size='+str(size)+r' utc=\d+\s*\n[^\n]*VESPER begin size='+str(size)+r' (?:mode=public|practice=false) hp='+str(2680*size)+' utc='+str(a),text)
    assert info['result']=='VICTORY' and {'KNELL','RISE','SEALS','DEATH'}<=set(info['moves'])
    for mark,event in [('Phase1','act1'),('Phase2','act2'),('Phase3','act3'),('End','dawn')]:
        probe=json.loads((p/(mark+'.json')).read_text())
        assert any(s['event']=='qfx:vesper.'+event and s['active'] and s['source']=='MUSIC' and
            s['file']=='qfx:sounds/vesper/'+event+'.ogg' and a-50<=s['t']<=b+500 for s in probe['sounds']), mark
    print('checked public seats and audio',p.name)
if __name__=='__main__':
    pack()
    for p in sys.argv[1:]:public(p)
