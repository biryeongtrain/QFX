"""Verify the standalone engine, including all item shader variants, without a game launch."""
import hashlib, io, json, re, subprocess, sys, tempfile, zipfile
from pathlib import Path

root=Path(__file__).resolve().parents[1]
client=Path(sys.argv[1]) if len(sys.argv)>1 else Path.home()/'.gradle/caches/fabric-loom/26.3/minecraft-client.jar'
jar=Path(sys.argv[2]) if len(sys.argv)>2 else root/'qfx-engine/build/libs/qfx-engine-0.19.0+26.3.jar'
with zipfile.ZipFile(jar) as z:
    assert z.testzip() is None
    info=json.loads(z.read('fabric.mod.json'))
    assert info['id']=='qfx-engine' and info['environment']=='server' and 'polymer-autohost' in info['depends']
    assert info['entrypoints']=={'main':['qfx.Qfx']}
    assert [n for n in z.namelist() if n.endswith('.zip')]==['qfx-engine.zip']
    if info['version'].startswith('0.19.'):
        deps={entry['file'] for entry in info['jars']}
        assert deps=={n for n in z.namelist() if n.endswith('.jar')} and len(deps)==2
        assert all(any(n.startswith('META-INF/jars/'+prefix) for n in deps) for prefix in ('map-canvas-api-', 'adventure-platform-fabric-'))
        assert info['breaks']['minigamelib']=='*' and info['accessWidener'] in z.namelist()
        for name in ('MinigameLib','cinematic/CinematicService','music/MusicService','displayhud/DisplayHudManager','shaderfx/api/ShaderEffects'):
            assert 'kim/biryeong/minigamelib/'+name+'.class' in z.namelist()
    else:
        assert 'jars' not in info
    assert not any(n.startswith(('data/','config/','net/','eu/')) for n in z.namelist())
    assert set(json.loads(z.read('qfx-engine.mixins.json'))['mixins'])=={'ItemAccess','SurfaceChanges'}
    archive=z.read('qfx-engine.zip')
with zipfile.ZipFile(client) as game,zipfile.ZipFile(io.BytesIO(archive)) as pack,tempfile.TemporaryDirectory() as work:
    assert not any(n.startswith(('assets/qfx/font/','assets/qfx/sounds/','assets/minecraft/textures/')) or
                   'eclipse' in n or 'vesper' in n for n in pack.namelist())
    assert pack.testzip() is None
    names=set(pack.namelist())
    assert len(names)==len(pack.namelist())
    clips=json.loads(pack.read('qfx-rigs.json'))
    lights=json.loads(pack.read('qfx-shadow.json'))
    assert set(clips)|{'warden'}==set(lights)
    assert all('assets/qfx/items/rig/'+k+'.json' in names for k in clips)
    assert all('assets/qfx/items/'+k+'.json' in names for k in ['lens','surface','wave','rain_512','impact_128'])
    if info['version'].startswith(('0.17.','0.18.','0.19.')):
        import struct
        assert all('assets/qfx/items/occlusion/'+str(i)+'.json' in names for i in range(64))
        assert {'assets/qfx/items/shade_grid.json','assets/qfx/items/shade_bodies.json'} <= names
        poses=pack.read('assets/qfx/textures/effect/chroma_pose.png')
        count=sum(entry['count'] for entry in lights.values())
        assert 0<count<=1024
        assert struct.unpack('>II',poses[16:24])==(4096,4+32*((count+15)//16))
        assert poses[24:26]==bytes((8,6)) # RGBA8, including the fourth slice
        for chain in ('cast','live'):
            assert b'qfx:chroma_pose' in pack.read(f'assets/qfx/post_effect/{chain}.json')
            src=pack.read(f'assets/qfx/shaders/post/{chain}.fsh')
            assert b'#define LOCAL_SHADOWS' in src and b'shadeWall(' in src and b'shadePose(' in src
    if info['version'].startswith(('0.18.','0.19.')):
        for bank,length in [('frame',160),('mask',96),('rays',128)]:
            assert len(json.loads(pack.read(f'assets/qfx/items/optical_{bank}.json'))['model']['tints'])==length
        for mode in ['cast','live']:
            graph=json.loads(pack.read(f'assets/qfx/post_effect/optical_{mode}.json'))
            assert graph['passes'][1]['fragment_shader']=='qfx:post/optical_tiles'
            assert graph['passes'][2]['fragment_shader']=='qfx:post/optical_'+mode
            assert b'#define QFX_OPTICAL' in pack.read(f'assets/qfx/shaders/post/optical_{mode}.fsh')
            assert b'#define QFX_OPTICAL' not in pack.read(f'assets/qfx/shaders/post/{mode}.fsh')
    for name in names:
        if name.startswith('assets/qfx/post_effect/') and name.endswith('.json'):
            for step in json.loads(pack.read(name))['passes']:
                for kind,ext in [('vertex_shader','vsh'),('fragment_shader','fsh')]:
                    space,path=step[kind].split(':')
                    shader=f'assets/{space}/shaders/{path}.{ext}'
                    assert shader in (game.namelist() if space=='minecraft' else names),shader
    import contextlib
    with contextlib.ExitStack() as opened:
        actual=opened.enter_context(zipfile.ZipFile(sys.argv[3])) if len(sys.argv)>3 else pack
        if len(sys.argv)>3 and info['version'].startswith('0.19.'):
            assert len(actual.namelist())==len(set(actual.namelist()))
            assert not any(n.startswith(('qfx-rigs','qfx-shadow','config/')) for n in actual.namelist())
            for file in ('minigame-lib-AGPL-3.0.txt','minigame-lib-NOTICES.md','OFL-Pretendard.txt','OFL-LibreBaskerville.txt'):
                assert actual.read('licenses/'+file)
            assert actual.read('assets/minigamelib/font/dialogue.json')
            prefix='assets/minecraft/shaders/core/'
            for stage in ('item.vsh','item.fsh','text.vsh','text.fsh'):
                assert actual.read(prefix+stage).count(b'void main()')==1
            assert b'qfxHostItem()' in actual.read(prefix+'item.vsh')
            text=actual.read(prefix+'text.fsh')
            assert b'rgbmap_decode' in text and b'qfxReserved' in text and b'//%CASES%' not in text
            print('Media shaders and notices OK')
        def load_header(m):
            key='assets/minecraft/shaders/include/'+m[1]
            return expand((actual if key in actual.NameToInfo else game).read(key).decode())
        def expand(s):
            return re.sub(r'#include <minecraft:([^>]+)>',load_header,s)
        files={ext:expand(actual.read('assets/minecraft/shaders/core/item.'+stage).decode()) for stage,ext in [('vsh','vert'),('fsh','frag')]}
    common='OIT OIT_COEFF_COUNT=8 OIT_COEFF_ATTACHMENT_COUNT=2 OIT_WAVELET_RANK=3 '
    for flags in ['ALPHA_CUTOUT=0.1','','GLINT','GLINT GLINT_SPECIAL',common+'OIT_ALPHA_ONLY OIT_DEPTH_BOUNDS',common+'OIT_ALPHA_ONLY OIT_TRANSMITTANCE',common+'OIT_ACCUMULATE']:
        defs=''.join('#define '+v.replace('=',' ')+'\n' for v in flags.split())
        for ext,src in files.items():
            (Path(work)/('item.'+ext)).write_text(src.replace('#version 330','#version 450\n'+defs))
        result=subprocess.run(['glslangValidator','-V','-l','--auto-map-bindings','item.vert','item.frag'],cwd=work,text=True,capture_output=True)
        if result.returncode:raise RuntimeError(result.stdout+result.stderr)
        print('item',flags.split()[-1] if flags else 'BLEND','OK')

print('engine',info['version'],len(clips),'clips',hashlib.sha256(jar.read_bytes()).hexdigest())
