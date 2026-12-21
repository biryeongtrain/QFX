"""Check the packaged 26.3 scene graphs, not just the GLSL sources."""
from pathlib import Path
import json
import zipfile

root = Path(__file__).resolve().parents[1]
src = 'qfx-engine/build/qfx-engine.zip'
with zipfile.ZipFile(root / src) as z:
    def read_json(name):
        return json.loads(z.read('assets/qfx/' + name + '.json'))
    assert z.read('licenses/chroma-MIT.txt') == (root / 'licenses/chroma-MIT.txt').read_bytes()
    assert 'assets/minecraft/post_effect/end_of_frame.json' not in z.namelist()
    for n in (4, 16, 32):
        asset = f'chroma_{n}'
        doc = read_json('items/' + asset)['model']
        cells = read_json('models/item/' + asset)['elements']
        assert len(doc['tints']) == len(cells) == n*6+1
        assert [v['index'] for v in doc['tints']] == list(range(len(cells)))
        assert all(x['faces']['south']['tintindex'] == i for i,x in enumerate(cells))
    names = ['live','cast','shaded_high','shaded_show']
    for name in names:
        graph = read_json('post_effect/' + name)
        passes = graph['passes']
        assert graph['targets']['chroma_tiles'] == {'width':128,'height':72}
        assert passes[0]['output'] == 'chroma_tiles'
        assert all('voxel' not in key for key in graph['targets'])
        assert passes[-1]['output'] == 'minecraft:main'
        bindings = {v['sampler_name']:v for v in passes[-2]['inputs']}
        assert bindings['Depth']['use_depth_buffer']
        assert bindings['Tile']['target'] == 'chroma_tiles'
        assert bindings['Main']['target'] == 'minecraft:main'
        frag = passes[-2]['fragment_shader'].split(':')[1]
        text = z.read('assets/qfx/shaders/'+frag+'.fsh').decode()
        assert 'chromaShade(' in text and 'chromaFirstBit' in text
    print(src, 'OK', len(names), 'chains', 128*72*8, 'tile bytes including depth')
