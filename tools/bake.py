"""QFX pack compiler. All stage geometry, rig and effects generated locally. No input art required."""
import argparse, json, io, zipfile, hashlib, math, os
from pathlib import Path
from math import sin,cos,pi,sqrt
import numpy as np
from PIL import Image
from rig import Scene,check
from blockbench import CubeScene
from probes import skeleton,courtyard
from art import hall, actor, sky, arena, water, animate, environment

T=Path(__file__).resolve().parent
root=T.parent
import shadowmaps,tiles
parser=argparse.ArgumentParser(description='Bake a server-side QFX archive for Polymer')
parser.add_argument('client',nargs='?',type=Path,default=Path.home()/'.gradle/caches/fabric-loom/26.3/minecraft-client.jar',help='26.3 client jar')
parser.add_argument('--engine',metavar='OUTPUT.zip',type=Path,help='standalone engine assets and indexes')
parser.add_argument('--rigs',type=Path,help='directory of additional GLB, glTF or bbmodel files')
args=parser.parse_args()
jar=args.client
engine=args.engine is not None
dest=args.engine if engine else root/'build'/'qfx.zip'
extra=args.rigs
if engine and dest.suffix.lower()!='.zip':parser.error('--engine expects a .zip destination')
if extra is not None and not engine:parser.error('--rigs requires --engine')
if not engine and not (T/'vesper.py').exists():parser.error('use --engine OUTPUT.zip for the standalone tool kit')
if extra is not None:check(extra.is_dir(),'missing extra rig directory')
if not engine:import vesper,city,vestments
shadows={}
volumes=[] if engine else None
data={}
def emit(name,v):
    if name in data: raise ValueError(name)
    if isinstance(v,(list,dict)):v=json.dumps(v,separators=(',',':'))
    data[name]=v.encode() if isinstance(v,str) else v
emit('licenses/chroma-MIT.txt',(root/'licenses/chroma-MIT.txt').read_bytes())
emit('pack.mcmeta',{'pack':{'description':'QFX Engine' if engine else 'QFX   /   Vesper   /   Rainfall at the Meridian','min_format':[97,1],'max_format':[97,1]}})
if not engine:
    vestments.compile(emit)
    import lettering
    lettering.compile(emit)
    events={}
    for name in 'act1 act2 act3 bronze choir thunder wind edge hurt shatter dawn descent'.split():
        clip=(root/'score'/(name+'.ogg')).read_bytes()
        check(clip.startswith(b'OggS'),'missing score '+name)
        emit('assets/qfx/sounds/vesper/'+name+'.ogg',clip)
        events['vesper.'+name]={'sounds':[{'name':'qfx:vesper/'+name,'stream':name.startswith('act')}]}
    emit('assets/qfx/sounds.json',events)
class Mesh:
    def __init__(self):self.faces=[]
    def quad(self,a,b,c,d,col,m=0,bone=0,b2=0,w=0,twoside=False):
        if isinstance(col,str):col=tuple(bytes.fromhex(col))
        self.faces.append(([a,d,b,c],col,m,bone,b2,w))
        if twoside:self.faces.append(([d,a,c,b],col,m,bone,b2,w))
def court_faces(faces):
    # Conservative support test over a cylinder wider and taller than the entire
    # playable camera volume (including third person). Check both possible diagonals
    # on quantized coordinates. Leave moving fabrics and ember geometry untouched.
    p=np.rint(np.asarray([f[0] for f in faces])*512.)/512.
    material=np.asarray([f[2] for f in faces])
    p[material>=20]*=1.72
    hidden=~np.isin(material,[2,8,22,28])
    for i,j,k in ((0,2,3),(0,3,1),(0,2,1),(2,3,1)):
        a=p[:,i];n=np.cross(p[:,j]-a,p[:,k]-a)
        support=27.*np.hypot(n[:,0],n[:,2])+np.where(n[:,1]>0.,11.,-4.)*n[:,1]
        hidden&=(support+.05*np.linalg.norm(n,axis=1)<(n*a).sum(axis=1))
    return [f for i,f in enumerate(faces) if not hidden[i]]

def write(name,kind,func=None,count=0,sheet=None,sz=512):
    mesh=Mesh()
    if func:
        func(mesh)
        if kind==17:mesh.faces=court_faces(mesh.faces)
        count=len(mesh.faces)
    check(0<count<=8192,'mesh budget exceeded '+name)
    atlas=np.zeros((sz,sz,4),np.uint8);atlas[:,:,3]=255
    model=[]
    for i in range(count):
        x=i%128*4;y=i//128*2
        for k in range(4):
            atlas[y+k//2,x+k%2,:3]=[228+k,i>>8,i&255]
        atlas[y,x+2,:3]=[94,kind,161]
        u=16/sz
        uv=[(x+.3)*u,(y+.3)*u,(x+1.7)*u,(y+1.7)*u]
        model.append({'from':[7.998,7.998,8],'to':[8.002,8.002,8],
            'faces':{'south':{'uv':uv,'texture':'#t','tintindex':0}}})
        if func:
            p,col,mat,b,b2,w=mesh.faces[i]
            p=np.array(p,dtype=float)
            n=np.cross(p[2]-p[0],p[3]-p[0])
            n=n/max(1e-8,np.linalg.norm(n))
            xyz=np.rint(p*512+32768).astype(int)
            check(xyz.min()>=0 and xyz.max()<65536,'mesh position out of range '+name)
            tx=i%32*16;ty=136+i//32
            rec=atlas[ty,tx:tx+16,:3]
            rec[:4]=xyz>>8;rec[4:8]=xyz&255
            rec[8]=col;rec[9]=np.rint(n*127+128)
            rec[10]=[mat,b,b2];rec[11,0]=round(w*255)
            red,green,blue=map(int,col)
            if mat==2:material=(218,0)
            elif red>blue*1.3:material=(64,208)
            elif kind==5:material=(81,172)
            else:material=(159,39)
            rec[11,1:]=material
    if sheet:
        if func and kind<15:check(136+math.ceil(count/32)<(240 if sheet==animate else 210 if sheet==skeleton else 176),'mesh overlaps animation table')
        sheet(atlas)
    path=name if name.startswith('rig/') else name.replace('/','_')
    if kind in (27,28):
        for i,e in enumerate(model):e['faces']['south']['tintindex']=i
    if name in ('shade_bodies','optical_frame','optical_mask','optical_rays'):
        offset={'shade_bodies':650,'optical_frame':17152,'optical_mask':17312,'optical_rays':17408}[name]
        for i in range(count):
            x=i%128*4;y=i//128*2
            atlas[y:y+2,x:x+2,1]=(i+offset)>>8
            atlas[y:y+2,x:x+2,2]=(i+offset)&255
    if name=='surface':
        for i,e in enumerate(model):
            e['faces']['south']['tintindex']=i
            x=i%128*4;y=i//128*2
            atlas[y:y+2,x:x+2,1]=(i+96)>>8
            atlas[y:y+2,x:x+2,2]=(i+96)&255
    arcs=name.startswith('eclipse/riposte')
    if arcs:
        for i,e in enumerate(model):e['faces']['south']['tintindex']=i//48
    if name=='lens':
        for i,e in enumerate(model):e['faces']['south']['tintindex']=max(0,i-16)
    sprite='qfx:item/'+path
    material={'sprite':sprite,'force_translucent':True}
    textures={'t':material if kind in (20,21,22,24,26) else sprite,'particle':'#t'}
    if kind==18:
        # Keep the solid depth pass for the far surface. A separate item selects the
        # translucent shell, using the same mesh, animation, normal and tint records.
        check(count<=68*64,'vesper header overflow')
        near=[]
        for i,e in enumerate(model):
            x=i%128*4;y=i//128*2
            atlas[68+y:70+y,x:x+3]=atlas[y:y+2,x:x+3]
            atlas[68+y,x+2,1]=25
            near.append({'from':e['from'],'to':e['to'],'faces':{'south':{
                'uv':[(x+.3)*u,(68+y+.3)*u,(x+1.7)*u,(68+y+1.7)*u],
                'texture':'#t','tintindex':0}}})
        emit('assets/qfx/models/item/eclipse_veil.json',{'textures':{'t':material,'particle':'#t'},'elements':near,'gui_light':'front'})
        emit('assets/qfx/items/eclipse/veil.json',{'model':{'type':'minecraft:model','model':'qfx:item/eclipse_veil',
            'tints':[{'type':'minecraft:custom_model_data','default':16777215,'index':0}]}})
    png=io.BytesIO(); Image.fromarray(atlas).save(png,format='PNG')
    emit('assets/qfx/textures/item/'+path+'.png',png.getvalue())
    emit('assets/qfx/models/item/'+path+'.json',{'textures':textures,'elements':model,'gui_light':'front'})
    emit('assets/qfx/items/'+name+'.json',{'model':{'type':'minecraft:model','model':'qfx:item/'+path,'tints':[{'type':'minecraft:custom_model_data','default':16777215,'index':i} for i in range(count if kind in (27,28) else count//48 if arcs else 65 if name=='lens' else 860 if name=='surface' else 1)]}})
    print(path,count,end=' · ')
    return mesh.faces
if not engine:
    write('sky',1,sky,sheet=environment,sz=1024)
    hall_faces=write('hall',2,hall)
    def gallery(m):
        # Maximise the face plane over the complete spectator box. If its positive
        # half space never intersects the box the face cannot contribute there.
        lo=np.array([-7.,-.2,-11.9]);hi=np.array([7.,10.,13.45])
        for face in hall_faces:
            p,_,mat,*_=face
            a,d,b,c=np.asarray(p)
            normal=np.cross(b-a,c-a)
            support=np.where(normal>=0.,hi,lo)
            if mat!=2 and np.dot(normal,support-a)<-.02*np.linalg.norm(normal):continue
            m.faces.append(face)
    write('gallery',2,gallery)
    arena_faces=write('arena',4,arena,sheet=skeleton)
    write('water',3,water,sheet=lambda a:courtyard(a,hall_faces+arena_faces),sz=1024)
    def pool(m):
        m.quad((-1,0,1),(1,0,1),(1,0,-1),(-1,0,-1),'20475a')
    write('terrain',11,pool,sz=1024)
write('prime',14,count=1)
write('lens',12,count=81)
write('surface',13,count=860)
tiles.compile_tiles(jar,emit)
# The 36 models all address different rows of a single immutable UV codebook.
# Each displayed page carries its own tint list. Empty pages have no display.
def bricks(shade=False):
    words,number,base,kind,name,sheet=(256,64,768,28,'occlusion','shade_pages') if shade else (512,36,960,13,'brick','field')
    atlas=np.zeros((512,512,4),np.uint8);atlas[:,:,3]=255
    tints=[{'type':'minecraft:custom_model_data','default':0,'index':i} for i in range(words)]
    for page in range(number):
        elements=[]
        for i in range(words):
            j=page*words+i
            x=j%128*4;y=j//128*2
            slot=base+j
            for k in range(4):atlas[y+k//2,x+k%2,:3]=[228+k,slot>>8,slot&255]
            atlas[y,x+2,:3]=[94,kind,161]
            uv=[(x+.3)/32,(y+.3)/32,(x+1.7)/32,(y+1.7)/32]
            elements.append({'from':[7.998,7.998,8],'to':[8.002,8.002,8],
                'faces':{'south':{'uv':uv,'texture':'#t','tintindex':i}}})
        path=name+'_'+str(page)
        emit('assets/qfx/models/item/'+path+'.json',{'textures':{'t':'qfx:item/'+sheet,'particle':'#t'},'elements':elements,'gui_light':'front'})
        emit('assets/qfx/items/'+name+'/'+str(page)+'.json',{'model':{'type':'minecraft:model','model':'qfx:item/'+path,'tints':tints}})
    buf=io.BytesIO();Image.fromarray(atlas).save(buf,format='PNG')
    emit('assets/qfx/textures/item/'+sheet+'.png',buf.getvalue())
bricks()
if engine:
    write('shade_grid',28,count=449)
    write('shade_bodies',28,count=49)
    write('optical_frame',28,count=160)
    write('optical_mask',28,count=96)
    write('optical_rays',28,count=128)
    bricks(True)
if not engine:
    def banks(m):
        from art import box
        # A continuous 29 degree incline leading into a vertical retaining wall.
        for i in range(12):
            z0=-2.9+i*.35;z1=z0+.347
            for a,b in [(.80,2.13),(2.13,2.95)]:
                h=lambda x:.06+(min(2.13,x)-.80)*.46
                m.quad((a,h(a),z1),(b-.004,h(b),z1),(b-.004,h(b),z0),(a,h(a),z0),'83989a' if i%2==0 else '778c95')
        for j in range(6):
            for i in range(8):
                box(m,(2.25,.87+j*.39,-2.72+i*.55),(.23,.382,.542),'90a2a4' if (i+j)%3 else '7e999e')
        for z in [-2.9,1.38]:
            box(m,(2.12,1.93,z),(.28,2.64,.24),'b3864e')
        box(m,(2.23,3.18,-.8),(.43,.15,4.6),'d09b4e')
    write('banks',2,banks)
def load_rigs():
    catalog={}
    paths=sorted((root/'rigs').glob('*'))
    if extra is not None:
        files=[p for p in sorted(extra.iterdir()) if p.is_file() and p.suffix.lower() in ('.glb','.gltf','.bbmodel')]
        check(files,'no GLB, glTF, or bbmodel found in '+str(extra))
        paths+=files
    for path in paths:
        if path.suffix.lower() not in ('.glb','.gltf','.bbmodel'):continue
        config=path.with_suffix('.qfx.json')
        options=json.loads(config.read_text()) if config.exists() else {}
        loader=CubeScene if path.suffix.lower()=='.bbmodel' else Scene
        scene=loader(path,**options)
        for clip in scene.clips:
            key=scene.name+'/'+clip
            check(key not in catalog,'overlapping rig key '+key)
            def sheet(a):
                catalog[key]=scene.bake(a,clip)
                catalog[key]['sha256']=hashlib.sha256(path.read_bytes()).hexdigest()
            write('rig/'+key,9,count=len(scene.triangles),sheet=sheet,sz=1024)
            shadows[key]=shadowmaps.bake(key,catalog[key]['durationMs']/50.,shadowmaps.imported(scene,clip),volumes)
    emit('qfx-rigs.json',catalog)
    if not engine:
        dest.parent.mkdir(parents=True,exist_ok=True)
        (dest.parent/'qfx-rigs.json').write_text(json.dumps(catalog,indent=2))
load_rigs()
body=write('actor/v2',5,actor,sheet=animate)
shadows['warden']=shadowmaps.bake('warden',120,shadowmaps.warden(body),volumes)
def lod(m):
    actor(m)
    # Omit ornamentation and secondary cloth in the middle distance.
    m.faces=[f for f in m.faces if f[2]!=2 and (f[2]==1 or np.linalg.norm(np.ptp(f[0],axis=0))>.37)]
write('actor/lod',5,lod,sheet=animate)
write('sweep',6,count=128,sheet=animate)
for n in [512,1024,2048,4096]:write('rain_'+str(n),7,count=n)
for n in [128,512,1024]:write('impact_'+str(n),8,count=n)
write('wave',26,count=128)
for n in (4,16,32):write('chroma_'+str(n),27,count=1+6*n)
if not engine:
    for label,kind,fn in [('sky',15,vesper.sky),('field',16,vesper.ground),('distant',17,vesper.outer),('ruin',17,vesper.ruins),('district',17,city.district),('citadel',17,city.citadel),('vesper',18,vesper.regent),('warning',21,vesper.marks),('seal',23,vesper.seal)]:
        wide=kind in (15,16,18)
        write('eclipse/'+label,kind,fn,sheet=(vesper.noise if kind==15 else vesper.signed) if wide else None,sz=1024 if wide else 512)
    write('eclipse/ash',19,count=2780)
    write('eclipse/burst',20,count=630)
    write('eclipse/spark',20,count=160)
    for n in (2,6,14,30):write('eclipse/riposte'+str(n),20,count=48*n)
    write('eclipse/wave',24,count=1280)
    write('eclipse/trail',22,count=320,sheet=vesper.signed,sz=1024)
    emit('qfx-vesper.json',dict(length=vesper.LENGTH,impact=vesper.IMPACT,bones=len(vesper.P),path=vesper.path(),running=vesper.running()[1],frames=121,travel=vesper.TRAVEL,slam=vesper.slam()))
with zipfile.ZipFile(jar) as z:
    for stage in ('vsh','fsh'):
        name='assets/minecraft/shaders/core/item.'+stage
        text=(T/'shaders'/('item.'+stage)).read_text() if engine else z.read(name).decode()
        signature='void main() {'
        assert text.count(signature)==1
        section=(T/'shaders'/('renderer.'+stage)).read_text()
        before,main=section.split('// @entry')
        lib=(T/'shaders'/('rig.glsl' if stage=='vsh' else 'shading.glsl')).read_text()
        if stage=='vsh':lib+='\n'+(T/'shaders/lens.glsl').read_text()
        if not engine:
            lib+='\n'+vesper.wave_constants()+(T/'shaders/wave.glsl').read_text()
            lib+='\n'+(T/('shaders/vesper.'+stage)).read_text()
        else:
            # The standalone engine reserves only its own modes.
            before=before.replace('sig.g>27','(sig.g>14 && (sig.g<26 || sig.g>28))')
            before='\n'.join(line for line in before.splitlines() if 'if(qMode>=15' not in line)
        before=before.replace('// @library',lib)
        if stage=='vsh':
            # Mark the QFX-only additions so a host DisplayHud shader can keep its own main.
            text=text.replace(signature,'// QFX_VERTEX_BEGIN\n'+before+'\n// QFX_VERTEX_END\n'+signature+'\n    qMode=0;\n')
            text=text.rstrip()[:-1]+'\n// QFX_DISPATCH_BEGIN\n'+main+'\n// QFX_DISPATCH_END\n}\n'
        else:text=text.replace(signature,before+'\n'+signature+'\n'+main)
        emit(name,text)
if engine:
    emit('assets/minecraft/shaders/core/blit_screen.fsh',(T/'shaders/scale.fsh').read_text())
def fx(src,dest,shader,extra=None):
    inputs=[{'sampler_name':'Main','target':src,'bilinear':True}]
    if extra: inputs.append({'sampler_name':'Light','target':extra,'bilinear':True})
    return {'vertex_shader':'minecraft:core/screenquad','fragment_shader':'qfx:post/'+shader,'inputs':inputs,'output':dest}
for name in ['prefilter','bright','blurx','blury','merge','copy','verify']:
    f=(T/'shaders'/'post.fsh').read_text().replace('// @mode','#define MODE_'+name.upper())
    emit('assets/qfx/shaders/post/'+name+'.fsh',f)
for quality in ['high','show']:
    targets={'field':{'width':960,'height':540},'temp':{}}
    passes=[fx('minecraft:main','field','prefilter')]
    last='field'
    if quality=='show':
        for stage_target,op in [('light','bright'),('h','blurx'),('bloom','blury')]:
            targets[stage_target]={'width':480,'height':270}
            passes.append(fx(last,stage_target,op));last=stage_target
    passes.extend([fx('minecraft:main','temp','merge',last),fx('temp','minecraft:main','copy')])
    emit('assets/qfx/post_effect/'+quality+'.json',{'targets':targets,'passes':passes})
sw,sh=shadowmaps.combine(shadows,emit)
if engine:pw,ph=shadowmaps.volume_atlas(volumes,emit)
def live_pass(shader,cast=False,light=None):
    inputs=[dict(sampler_name='Main',target='minecraft:main'),dict(sampler_name='Depth',target='minecraft:main',use_depth_buffer=True)]
    defines=''
    if cast:
        inputs.append(dict(sampler_name='Caster',location='qfx:shadows',width=sw,height=sh))
        defines='#define CAST\n'
        if shader=='live':defines+='#define TERRAIN\n'
    if light=='field':
        inputs[0]['bilinear']=True
        defines+='#define GRADE\n#define HALF_FIELD\n'
    elif light:
        inputs.append(dict(sampler_name='Light',target=light,bilinear=True))
        defines+='#define GRADE\n'
    for suffix in ('fsh','vsh'):
        filename='live.fsh' if suffix=='fsh' else 'lens.vsh'
        source=(T/'shaders'/filename).read_text().replace('// @mode',defines)
        if suffix=='fsh':source=source.replace('// @terrain',(T/'shaders/terrain.glsl').read_text())
        emit('assets/qfx/shaders/post/'+shader+'.'+suffix,source)
    return dict(vertex_shader='qfx:post/'+shader,fragment_shader='qfx:post/'+shader,inputs=inputs,output='temp')
copy=fx('temp','minecraft:main','copy')
emit('assets/qfx/post_effect/verify.json',dict(targets={'temp':{}},passes=[fx('minecraft:main','temp','verify'),copy]))
emit('assets/qfx/post_effect/live.json',dict(targets={'temp':{}},passes=[live_pass('live',True),copy]))
emit('assets/qfx/post_effect/cast.json',dict(targets={'temp':{}},passes=[live_pass('cast',True),copy]))
for tier in ('high','show'):
    chain=json.loads(data['assets/qfx/post_effect/'+tier+'.json'])
    if tier=='high':
        # Combine light-space visibility, reflections and bloom at half resolution.
        op=live_pass('shaded_high',True,'field')
        op['output']='field'
        chain['passes'][0]=op
        merge=(T/'shaders/post.fsh').read_text().replace('// @mode','#define MODE_MERGE\n#define HALF_FIELD')
        emit('assets/qfx/shaders/post/resolve.fsh',merge)
        chain['passes'][-2]=fx('minecraft:main','temp','resolve','field')
    else:chain['passes'][-2]=live_pass('shaded_show',True,'bloom')
    emit('assets/qfx/post_effect/shaded_'+tier+'.json',chain)
if not engine:
    solar=json.loads(data['assets/qfx/post_effect/show.json'])
    solar['passes'][-2]=fx('minecraft:main','temp','eclipse','bloom')
    emit('assets/qfx/post_effect/eclipse.json',solar)
    # The exact eclipse pipeline, with a one-texel light attachment selecting a neutral pass.
    # The existing primer already runs the four bloom kernels.
    emit('assets/qfx/post_effect/eclipse_warm.json',dict(
        targets={'probe':{'width':1,'height':1},'temp':{}},passes=[
        # Also compile the built-in loading-screen blur. Its output is a 1-pixel scratch target.
        dict(vertex_shader='minecraft:core/screenquad',fragment_shader='minecraft:post/box_blur',
             inputs=[dict(sampler_name='In',target='minecraft:main',bilinear=True)],output='probe',
             uniforms={'BlurConfig':[dict(name='BlurDir',type='vec2',value=[0.,0.]),
                                     dict(name='Radius',type='float',value=1.)]}),
        fx('minecraft:main','temp','eclipse','probe'),copy]))
    emit('assets/qfx/shaders/post/eclipse.fsh',(T/'shaders/post.fsh').read_text().replace('// @mode','#define MODE_MERGE\n#define ECLIPSE'))
# Chroma 26.3, MIT. One 32-bit tile mask per 128x72 cell. The original
# full-size voxel cache, end_of_frame override and extra colour copy are absent.
base='assets/qfx/shaders/post/'
def chroma(name):return (T/'chroma'/name).read_text()
records=chroma('records.glsl')
lightlib=records+'\n'+chroma('bits.glsl')+'\n'+chroma('flicker.glsl')+'\n'+chroma('shade.glsl')
emit(base+'chroma_tiles.vsh',(T/'shaders/lens.vsh').read_text())
emit(base+'chroma_tiles.fsh',chroma('tiles.fsh').replace('// @records',records))
camera="""#include <minecraft:globals.glsl>
layout(location=1) flat in vec3 eye;
layout(location=2) flat in vec3 center;
layout(location=3) flat in vec3 axisU;
layout(location=4) flat in vec3 axisV;
layout(location=5) flat in vec4 optics;
uniform sampler2D DepthSampler;
"""
for shader in ['cast','live','shaded_high','shaded_show','resolve']+([] if engine else ['eclipse']):
    inject=lightlib
    if engine and shader in ('live','cast'):
        inject='#define LOCAL_SHADOWS\n'+lightlib.replace('// @occlusion',chroma('occlusion.glsl'))
    if shader=='shaded_high':inject=records
    if shader=='eclipse':
        wave=(T/'shaders/wave.glsl').read_text().split('// Same palette')[0]
        inject=vesper.wave_constants()+wave+inject
    if shader in ('resolve','eclipse'):inject=camera+inject
    key=base+shader+'.fsh'
    data[key]=data[key].replace(b'// @chroma',inject.encode())
# Tileable tangent-space stone/water detail for the SHOW lights.
rng=np.random.default_rng(263016)
height=np.zeros((128,128))
for scale,amp in [(8,.72),(4,.36),(2,.24),(1,.085)]:
    h=rng.standard_normal((128//scale,128//scale)).repeat(scale,0).repeat(scale,1)
    for _ in range(scale):
        h=(4*h+np.roll(h,1,0)+np.roll(h,-1,0)+np.roll(h,1,1)+np.roll(h,-1,1))/8.
    height+=h*amp
normal=np.dstack((np.roll(height,1,1)-np.roll(height,-1,1),np.roll(height,1,0)-np.roll(height,-1,0),np.ones_like(height)))
normal/=np.linalg.norm(normal,axis=2,keepdims=True)
pixels=np.rint((normal*.5+.5)*255).astype(np.uint8)
buf=io.BytesIO()
Image.fromarray(pixels).save(buf,format='PNG')
emit('assets/qfx/textures/chroma_detail.png',buf.getvalue())
for chain in ['cast','live','shaded_high','shaded_show']+([] if engine else ['eclipse','eclipse_warm']):
    key='assets/qfx/post_effect/'+chain+'.json'
    graph=json.loads(data[key])
    op=graph['passes'][-2]
    op['inputs'].append(dict(sampler_name='Detail',location='qfx:chroma_detail',width=128,height=128,bilinear=True))
    if engine and chain in ('cast','live'):
        op['inputs'].append(dict(sampler_name='Pose',location='qfx:chroma_pose',width=pw,height=ph,bilinear=True))
    if chain in ('shaded_high','eclipse','eclipse_warm'):
        op['vertex_shader']='qfx:post/chroma_tiles'
        op['inputs'].append(dict(sampler_name='Depth',target='minecraft:main',use_depth_buffer=True))
    if chain.startswith('eclipse'):
        op['vertex_shader']='qfx:post/eclipse'
        if chain=='eclipse':emit(base+'eclipse.vsh',(T/'shaders/lens.vsh').read_text().replace('// @mode','#define ECLIPSE'))
    else:
        graph['targets']['chroma_tiles']=dict(width=128,height=72)
        op['inputs'].append(dict(sampler_name='Tile',target='chroma_tiles'))
        graph['passes'].insert(0,dict(vertex_shader='qfx:post/chroma_tiles',fragment_shader='qfx:post/chroma_tiles',
                                      inputs=[dict(sampler_name='Main',target='minecraft:main')],output='chroma_tiles'))
    data[key]=json.dumps(graph,separators=(',',':')).encode()
if engine:
    optics=chroma('optical_data.glsl')+'\n'+chroma('optical.glsl')
    emit(base+'optical_tiles.fsh',chroma('optical_tiles.fsh').replace('// @records',records)
         .replace('// @optical_data',chroma('optical_data.glsl')))
    for chain in ('live','cast'):
        shader='optical_'+chain
        raw=data[base+chain+'.fsh'].decode()
        assert raw.count('#define LOCAL_SHADOWS')==1 and raw.count('// @optics')==1
        emit(base+shader+'.fsh',raw.replace('#define LOCAL_SHADOWS','#define LOCAL_SHADOWS\n#define QFX_OPTICAL')
             .replace('// @optics',optics))
        graph=json.loads(data['assets/qfx/post_effect/'+chain+'.json'])
        graph['targets']['optical_tiles']=dict(width=128,height=72)
        graph['passes'].insert(1,dict(vertex_shader='qfx:post/chroma_tiles',fragment_shader='qfx:post/optical_tiles',
                                  inputs=[dict(sampler_name='Main',target='minecraft:main')],output='optical_tiles'))
        op=graph['passes'][-2]
        op['inputs'].append(dict(sampler_name='Optical',target='optical_tiles'))
        op['fragment_shader']='qfx:post/'+shader
        emit('assets/qfx/post_effect/'+shader+'.json',graph)
dest.parent.mkdir(parents=True,exist_ok=True)
with zipfile.ZipFile(dest.with_suffix('.tmp'),'w',compression=zipfile.ZIP_DEFLATED) as z:
    for k,v in sorted(data.items()):z.writestr(zipfile.ZipInfo(k,(2026,1,1,0,0,0)),v,compress_type=zipfile.ZIP_DEFLATED)
os.replace(dest.with_suffix('.tmp'),dest)
print('\nQFX',len(data),'entries',dest.stat().st_size,hashlib.sha1(dest.read_bytes()).hexdigest())
