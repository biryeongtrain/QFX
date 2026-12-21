"""Link every active pair of custom post stages before running the real client."""
from pathlib import Path
import zipfile,subprocess,sys,tempfile,json
from shutil import which
root=Path(__file__).resolve().parent.parent
engine='--engine' in sys.argv
args=[a for a in sys.argv[1:] if a!='--engine']
vanilla=Path(args[0]) if args else Path.home()/'.gradle/caches/fabric-loom/26.3/minecraft-client.jar'
output=root/('qfx-engine/build/qfx-engine.zip' if engine else 'build/qfx.zip')
assert which("glslangValidator"),"Install glslangValidator for the offline shader test"
with zipfile.ZipFile(vanilla) as client,zipfile.ZipFile(output) as z,tempfile.TemporaryDirectory() as temp:
    globals_=client.read('assets/minecraft/shaders/include/globals.glsl').decode()
    tested=set()
    for path in z.namelist():
        if not path.startswith('assets/qfx/post_effect/') or not path.endswith('.json'):continue
        for index,op in enumerate(json.loads(z.read(path))['passes']):
            name=op['fragment_shader']
            if name in tested:continue
            files=[]
            for ext,stage in [('vert','vertex_shader'),('frag','fragment_shader')]:
                namespace,asset=op[stage].split(':')
                archive=client if namespace=='minecraft' else z
                text=archive.read('assets/'+namespace+'/shaders/'+asset+('.vsh' if ext=='vert' else '.fsh')).decode()
                src=Path(temp)/('check.'+ext)
                src.write_text(text.replace('#include <minecraft:globals.glsl>',globals_))
                files.append(src.name)
            proc=subprocess.run(['glslangValidator','-V','--auto-map-bindings','-l',*files],capture_output=True,text=True,cwd=temp)
            if proc.returncode:raise ValueError(name+' '+proc.stdout+proc.stderr)
            tested.add(name);print(name,'OK')
    required={'qfx:post/'+key for key in ('chroma_tiles','cast','live','shaded_high','shaded_show','verify','copy','resolve','prefilter','bright','blurx','blury','merge')}
    if engine:required.update(('qfx:post/optical_tiles','qfx:post/optical_cast','qfx:post/optical_live'))
    if not engine:required.update(('minecraft:post/box_blur','qfx:post/eclipse'))
    assert required==tested,required^tested
