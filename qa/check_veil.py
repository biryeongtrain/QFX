"""Link the real packed item shader and inspect the second depth interval in the same atlas."""
import re,zipfile,tempfile,subprocess,io,json,sys
from pathlib import Path
import numpy as np
from PIL import Image

root=Path(__file__).resolve().parents[1]
client=Path(sys.argv[1]) if len(sys.argv)>1 else Path.home()/'.gradle/caches/fabric-loom/26.3/minecraft-client.jar'
with zipfile.ZipFile(client) as game,zipfile.ZipFile(root/'build/qfx.zip') as pack,tempfile.TemporaryDirectory() as work:
    def model(n):return json.loads(pack.read(f'assets/qfx/models/item/eclipse_{n}.json'))
    far=model('vesper');near=model('veil')
    sprite=far['textures']['t']
    assert sprite=='qfx:item/eclipse_vesper'
    assert near['textures']['t']==dict(sprite=sprite,force_translucent=True)
    assert len(far['elements'])==len(near['elements'])==4278
    tex=np.asarray(Image.open(io.BytesIO(pack.read('assets/qfx/textures/item/eclipse_vesper.png'))))
    for index,(a,b) in enumerate(zip(far['elements'],near['elements'])):
        x,y=4*(index%128),2*(index//128)
        uv=lambda e:np.floor(np.array(e['faces']['south']['uv'])*64).astype(int)
        assert np.array_equal(uv(b),uv(a)+[0,68,0,68])
        assert tuple(tex[y+68,x+2,:3])==(94,25,161)
        assert np.array_equal(tex[y:y+2,x:x+2],tex[y+68:y+70,x:x+2])
    for name in ['warning','trail','wave','spark','burst']:
        assert model(name)['textures']['t']['force_translucent']
    def expand(s):
        return re.sub(r'#include <minecraft:([^>]+)>',lambda m:expand(game.read('assets/minecraft/shaders/include/'+m[1]).decode()),s)
    files={ext:expand(pack.read('assets/minecraft/shaders/core/item.'+stage).decode()) for stage,ext in [('vsh','vert'),('fsh','frag')]}
    f=files['frag'];body=f[f.index('vec3 vForged'):f.index('vec3 qSurface')]
    assert 'gl_FragCoord.xy' not in body and 'qOpacity=smoothstep' in body
    assert 'executeAlphaOnlyPhase(gl_FragCoord.z,opacity)' in f and 'sampleColorForAccumulation(vec4(qLit,opacity))' in f
    common='OIT OIT_COEFF_COUNT=8 OIT_COEFF_ATTACHMENT_COUNT=2 OIT_WAVELET_RANK=3 '
    for flags in ['ALPHA_CUTOUT=0.1','',common+'OIT_ALPHA_ONLY OIT_DEPTH_BOUNDS',common+'OIT_ALPHA_ONLY OIT_TRANSMITTANCE',common+'OIT_ACCUMULATE']:
        defs=''.join('#define '+v.replace('=',' ')+'\n' for v in flags.split())
        for ext,src in files.items():
            (Path(work)/('item.'+ext)).write_text(src.replace('#version 330','#version 450\n'+defs))
        result=subprocess.run(['glslangValidator','-V','-l','--auto-map-bindings','item.vert','item.frag'],cwd=work,text=True,capture_output=True)
        if result.returncode:raise RuntimeError(result.stdout+result.stderr)
        print('item',flags.split()[-1] if flags else 'BLEND','OK')
    print('near and solid indices match for all 4278 faces')
