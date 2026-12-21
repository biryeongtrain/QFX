"""Vesper typography. Only glyphs selected by the raid are rendered with qfx:vesper."""
from functools import lru_cache
import io, math, re
from pathlib import Path
from math import cos, sin, pi
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageChops

BASE = Path(__file__).resolve().parent
FONTS = BASE/'fonts'
INK = (9,8,14)
GOLD = (240,193,119)
IVORY = (255,242,204)
MINT = (103,229,202)
ICE = (135,211,255)
RED = (247,89,64)
SCENES = {
    'arrival': ('잔광의 장례','VESPER', GOLD),
    'four': ('네 종의 봉인','THE SEALS', ICE),
    'seal': ('종의 봉인','THE SEALS', ICE),
    'rise': ('일식','II   /   ECLIPSE', (255,134,63)),
    'knell': ('절명종','III   /   DEATH KNELL', (255,83,47)),
    'fallen': ('꺼진 불꽃','FALLEN', (143,186,213)),
    'dawn': ('새벽의 첫 종','VICTORY', (255,209,102)),
    'ashes': ('재로 돌아가다','DEFEAT', (238,71,51))
}

@lru_cache(None)
def face(name, pixels, weight=0):
    f = ImageFont.truetype(str(FONTS/(name+'.ttf')),pixels)
    if weight:
        f.set_variation_by_axes([weight])
    return f

def png(im):
    out = io.BytesIO()
    im.save(out,format='PNG',compress_level=7)
    return out.getvalue()

def mix(a,b,t):
    return tuple(round(x+(y-x)*t) for x,y in zip(a,b))

def diamond(d,x,y,r,c,h=None,inside=None):
    h = r if h is None else h
    d.polygon([(x-r,y),(x,y-h),(x+r,y),(x,y+h)],c)
    if inside:
        diamond(d,x,y,r*.57,inside,h*.57)

def star(d,x,y,r,c):
    d.polygon([(x-r,y),(x-2,y-1),(x,y-r*1.48),(x+2,y-1),(x+r,y),
               (x+2,y+1),(x,y+r*1.48),(x-2,y+1)],c)

def ink(size,txt,font,center,track=0,stroke=0):
    layer = Image.new('L',size)
    draw = ImageDraw.Draw(layer)
    cx,cy = center
    x = cx-(sum(font.getlength(c) for c in txt)+max(0,len(txt)-1)*track)*.5
    _,a,_,b = font.getbbox(txt)
    for c in txt:
        draw.text((round(x),round(cy-(a+b)*.5)),c,fill=255,font=font,stroke_width=stroke)
        x += font.getlength(c)+track
    return layer

def overlay(dst,mask,color,blur=0,dy=0):
    if blur:
        mask = mask.filter(ImageFilter.GaussianBlur(blur))
    if dy:
        mask = ImageChops.offset(mask,0,dy)
    dst.alpha_composite(Image.composite(Image.new('RGBA',dst.size,color), Image.new('RGBA',dst.size),mask))

def engrave(dst,mask,accent,center,height,rng):
    """Warm gilt edge, cooler recessed lower stroke and fine hammered grain."""
    overlay(dst,mask.filter(ImageFilter.MaxFilter(9)),(5,2,4,239),5,3)
    overlay(dst,mask.filter(ImageFilter.MaxFilter(3)),(8,2,4,252),.6,2)
    overlay(dst,mask,(*accent,126),7)
    y,x = np.indices((dst.height,dst.width))
    t = (y-center)/height+.5+.055*np.sin(x*.052)
    k = [0,.12,.44,.52,.84,1]
    stops = [mix(accent,IVORY,.43),(255,255,247),(255,246,211),mix(IVORY,accent,.35),
             mix(accent,(108,47,31),.24),mix(accent,IVORY,.52)]
    albedo = np.stack([np.interp(t,k,p) for p in zip(*stops)],-1)
    edge = np.asarray(mask,dtype=float)
    bevel = np.roll(edge,-1,0)-np.roll(edge,1,0)+.45*(np.roll(edge,-1,1)-np.roll(edge,1,1))
    surface = albedo + (rng.normal(0,10,t.shape)+bevel*.38+5*np.sin(x*.88+y*.31))[:,:,None]
    layer = Image.fromarray(np.clip(surface,0,255).astype('uint8')).convert('RGBA')
    layer.putalpha(mask)
    dst.alpha_composite(layer)

def crest(d,x,y,accent,key):
    hot = mix(accent,(255,255,245),.63)
    lo = mix(accent,INK,.35)
    for s in (-1,1):
        # Tapered, split pinions and orbital chain
        for i in range(6):
            a = 34+i*6
            b = 134-i*14
            pts = [(a,2+i*3),(a+26,1+i*3),(b,-15+i*6),(a+14,6+i*3)]
            d.polygon([(x+s*u,y+v-6) for u,v in pts],mix(accent,lo,i/6))
        for i in range(9):
            u = 91+i*12
            diamond(d,x+s*u,y-2,2 if i%4 else 3,hot if i==4 else lo)
        d.line((x+s*134,y-2,x+s*244,y-2),lo,1)
        diamond(d,x+s*200,y-2,5,accent,3,INK)
        for i in range(1,4):
            d.line((x+s*37,y-i*4,x+s*(66+i*7),y-i*4-5),lo,1)
    def disc(r,fill=None,outline=None,width=1):
        d.ellipse((x-r,y-r,x+r,y+r),fill,outline,width)
    for i in range(56):
        angle = (i+.5)*pi/28
        r = 32+(7 if i%4==0 else 2)
        d.line((x+28*cos(angle),y+28*sin(angle),x+r*cos(angle),y+r*sin(angle)),accent)
    disc(29,INK,lo)
    disc(26,None,hot)
    disc(22,lo,accent,2)
    disc(19,INK)
    d.arc((x-20,y-20,x+20,y+20),215,361,hot,3)
    if key in ('seal','four','knell'):
        d.polygon([(x-13,y+7),(x-10,y+2),(x-8,y-9),(x,y-15),(x+8,y-9),(x+10,y+2),(x+13,y+7)],accent)
        d.line((x-12,y+4,x+12,y+4),INK,1)
        diamond(d,x,y-2,3,INK,7)
        diamond(d,x,y+11,3,hot,4)
    elif key in ('ashes','fallen'):
        d.line([(x+6,y-30),(x-6,y-6),(x+1,y-4),(x-8,y+7),(x-4,y+8),(x-13,y+33)],INK,6)
        d.line([(x+7,y-30),(x-5,y-6),(x+2,y-4),(x-7,y+7),(x-3,y+8),(x-12,y+33)],hot,2)
    elif key=='dawn':
        d.pieslice((x-15,y-14,x+15,y+16),180,360,hot)
        for j in range(3):
            w = 14-4*j
            d.line((x-w,y+5+j*4,x+w,y+5+j*4),accent,2)
    else:
        d.pieslice((x-18,y-18,x+18,y+18),110,280,accent)
        d.ellipse((x-13,y-19,x+17,y+15),INK)
        star(d,x+5,y,7,hot)
    star(d,x,y-31,9,hot)
    diamond(d,x,y+29,5,hot,8,lo)

def title(key):
    ko,en,c = SCENES[key]
    w,h = 960,220
    x0 = w//2
    small = key not in ('arrival','dawn','ashes')
    accent = mix(INK,c,.55)
    rng = np.random.default_rng(114+list(SCENES).index(key))
    yy,xx = np.indices((h,w))
    x,y = xx-x0,yy-130
    strength = np.exp(-((x/(305 if small else 344))**4+(y/82)**4))
    strength = np.maximum(strength,.89*np.exp(-((x/161)**2+((yy-66)/51)**4)))
    a = strength*(.95+.019*rng.standard_normal(x.shape))
    col = np.array(INK)+np.exp(-np.square(y/57))[:,:,None]*np.array(c)*.066
    art = Image.fromarray(np.clip(np.dstack((col,a*233)),0,255).astype('uint8'))
    ornament = Image.new('RGBA',art.size)
    d = ImageDraw.Draw(ornament)
    for i in range(710 if not small else 360):
        u = rng.uniform(-421,421)
        v = rng.normal(129,29+abs(u)*.045)
        if not 12<v<192:
            continue
        v -= abs(u)*.045
        aa = round(rng.uniform(32,213)*(.18+.82*abs(u)/421))
        d.line((x0+u,v,x0+u+rng.uniform(.5,3),v-1),(*c,aa),1+i%11//10)
    crest(d,x0,47,c,key)
    above = face('cinzel',19,630)
    line = ink(art.size,en,above,(x0,95),6)
    side = max(line.getbbox()[2]-x0+19,88)
    upper = 190 if small else 225
    for s in (-1,1):
        for j in range(144):
            for b,u,v in [(95,side,340),(186,13,356)]:
                p = x0+s*(u+j*(v-u)/144)
                q = x0+s*(u+(j+1)*(v-u)/144)
                d.line((p,b,q,b),(*c,round((1-j/144)**.6*223)),2 if b>100 else 1)
        diamond(d,x0+s*(side-4),95,4,c)
        d.line((x0+s*34,190,x0+s*upper,190),accent,1)
        diamond(d,x0+s*upper,186,8,c,5,INK)
        diamond(d,x0+s*23,186,3,IVORY)
        diamond(d,x0+s*253,186,3,c)
        star(d,x0+s*(upper+30),95,4,IVORY)
    diamond(d,x0,186,12,c,6,INK)
    diamond(d,x0,186,4,IVORY,3)
    overlay(art,ornament.getchannel('A'),(4,2,6,255),3,2)
    overlay(art,ornament.getchannel('A'),(*c,115),6)
    art.alpha_composite(ornament)
    overlay(art,line.filter(ImageFilter.MaxFilter(3)),(0,0,0,232),1,1)
    overlay(art,line,mix(c,IVORY,.42))
    font = face('nanummyeongjo',59 if small else 69)
    word = ink(art.size,ko,font,(x0,144 if small else 145),17 if len(ko)<=3 else 10,1)
    engrave(art,word,c,145,64,rng)
    return art


# HUD artwork uses four physical pixels per GUI pixel. Coordinates below are in GUI units.
class Plate:
    def __init__(self, width, height):
        self.image = Image.new('RGBA',(width*4,height*4))
        self.d = ImageDraw.Draw(self.image)

    def poly(self,c,*points):
        self.d.polygon([(round(4*x),round(4*y)) for x,y in points],c)

    def stroke(self,c,*points,w=1):
        self.d.line([(round(4*x),round(4*y)) for x,y in points],c,w)

    def gem(self,x,y,w,h,c,inner=None):
        diamond(self.d,x*4,y*4,w*4,c,h*4,inner)

    def cut(self,x,y,w,h,r,c):
        self.poly(c,(x+r,y),(x+w-r,y),(x+w,y+h/2),(x+w-r,y+h),
                  (x+r,y+h),(x,y+h/2))

    def ring(self,x,y,r,c,col,weight=1):
        self.d.ellipse(((x-r)*4,(y-r)*4,(x+r)*4,(y+r)*4),c,col,weight)

    def phrase(self,text,x,y,font,c,spacing=0):
        mask = ink(self.image.size,text,font,(x*4,y*4),spacing)
        overlay(self.image,mask.filter(ImageFilter.MaxFilter(3)),(0,0,0,226),1,1)
        overlay(self.image,mask,c)

OLD = (142,102,66)
DUSK = (43,33,31)
def crown():
    p = Plate(264,31)
    p.cut(3,0,258,18.5,16,(12,9,13,209))
    p.cut(12,.5,240,17,12,(21,16,20,188))
    p.cut(15,11.5,234,6.5,5,INK)
    p.cut(24,11.5,216,6.5,4,OLD)
    p.cut(25,12,214,5.5,4,(18,7,9))
    p.cut(31,12.5,202,4.5,1,(67,33,37))
    p.cut(36,18.5,192,12,16,(9,8,14,213))
    p.phrase('검은 해의 종지기   베스퍼',132,5.8,face('nanummyeongjo',33),IVORY,3)
    for side in (-1,1):
        def x(u):
            return 132+u*side
        p.stroke(OLD,(x(3),.3),(x(113),.3),(x(126),9),(x(112),18),(x(4),18),w=1)
        p.stroke(GOLD,(x(56),5.5),(x(68),5.5))
        p.gem(x(56),5.5,1.6,1.1,GOLD,INK)
        p.gem(x(70),5.5,1,1,GOLD)
        p.gem(x(107),14.5,6,4.25,GOLD,INK)
        p.gem(x(107),14.5,2.25,2.25,IVORY)
        for i in range(4):
            p.stroke(GOLD,(x(111+i*1.5),14-i*.84),(x(127-i),10-i*1.17),w=1)
        p.stroke(OLD,(x(89),18.5),(x(74),29.75),(x(54),29.75))
        p.gem(x(74),24,1.1,1.1,GOLD)
    return p.image

def strip(n,colour,height):
    p = Plate(n,height)
    h = 4*height
    for y in range(h):
        lit = (1-y/h)**1.3
        c = mix(mix(colour,INK,.34),mix(colour,IVORY,.22),lit)
        if y==0:
            c=mix(colour,IVORY,.54)
        p.d.line((0,y,n*4,y),c)
    return p.image

def panel():
    p = Plate(264,24)
    p.cut(1,1.5,262,21,17,(10,8,12,174))
    p.cut(7,2.25,250,19.5,14,(18,14,17,181))
    p.cut(16,3,232,18,10,(24,19,22,121))
    for s in (-1,1):
        def x(u):
            return 132+u*s
        for y in (2,22):
            p.stroke(OLD,(x(0),y),(x(113),y),(x(129),12),w=2)
            p.gem(x(86),y,3.5,.72,GOLD)
            p.gem(x(113),y,1.25,1.25,GOLD)
        p.gem(x(124),12,3.75,3.75,GOLD,INK)
        p.gem(x(124),12,1,1,IVORY)
    return p

def glint(power):
    # An additive-looking, asymmetric lens flare. Tint and position are per scene.
    w,h = 48*4,28*4
    y,x = np.indices((h,w))
    x,y = (x-w*.5)/4,(y-21)/4
    a = .58*np.exp(-((x/9)**2+(y/1.35)**2))
    a += .94*np.exp(-((x/14)**2+(y/.32)**2))
    a += .68*np.exp(-((x/.22)**2+(y/3.6)**2))
    a += .9*np.exp(-((x/1.9)**2+(y/1.9)**2))
    flare = Image.new('RGBA',(w,h),(255,255,255))
    flare.putalpha(Image.fromarray((np.clip(a,0,1)*power*255).astype('uint8')))
    return flare

def caption():
    p = Plate(152,13)
    y,x = np.indices((52,608))
    v = np.exp(-(((x-304)/239)**6+((y-25)/22)**4))
    p.image.paste((*INK,255),(0,0,608,52),Image.fromarray((v*209).astype('uint8')))
    return p.image

def button(txt,c):
    f = face('notosanskr',27,650)
    width = math.ceil(f.getlength(txt)/4)+16
    width += width%2
    p = Plate(width,9)
    p.cut(.5,.25,width-1,8.5,3,mix(c,INK,.42))
    p.cut(1,.5,width-2,8,3,(19,16,23))
    p.gem(6,4.5,1.6,2.25,c,INK)
    p.phrase(txt,width/2+1.5,4.5,f,c)
    return p.image

@lru_cache(None)
def character(ch,big):
    scale = 5 if big else 4
    f = face('notosanskr',27 if big else 30,540 if big else 600)
    w = math.ceil(f.getlength(ch)/scale)
    if ch in '0123456789':
        w = 4 if big else 5
    mask = ink(((w+2)*scale,10*scale),ch,f,((w+2)*scale/2,scale*4.95))
    box = mask.getbbox()
    if not box:
        raise ValueError(ch)
    if ch in '.,':
        mask=ImageChops.offset(mask,0,round(2*scale))
    img = Image.new('RGBA',mask.size)
    overlay(img,mask.filter(ImageFilter.MaxFilter(3)),(0,0,0,230),.55,1)
    overlay(img,mask,(255,255,255))
    return img.crop((scale//2,0,(w+2)*scale-(scale-scale//2),10*scale))

def compile(emit):
    glyphs = {}
    providers = []
    first = 0xe100
    # Negative space is local to qfx:vesper. One extra GUI pixel is added to every bitmap
    # advance by the vanilla font provider. Compensate at every tile, including the last.
    def add(key,image,scale,ascent):
        nonlocal first
        assert key not in glyphs
        image = image.copy()
        w,h = image.size
        assert w%scale==0 and h%scale==0
        w,h = w//scale,h//scale
        if h<ascent:
            padded = Image.new('RGBA',(w*scale,ascent*scale))
            padded.paste(image)
            image,h = padded,ascent
        assert h*scale<=255
        cap = min(30,255//scale)
        count = next(k for k in range(1,w+1) if w%k==0 and w//k<=cap)
        cell = w//count
        code = ''.join(chr(first+k) for k in range(count))
        first += count
        # Keep advance deterministic regardless of transparent margins. Alpha=1 is clipped.
        for k in range(count):
            pos = ((k+1)*cell*scale-1,0)
            if not image.getpixel(pos)[3]:
                image.putpixel(pos,(0,0,0,1))
        group = (cell,scale,h,ascent)
        sheets.setdefault(group,[]).append((image,code))
        glyphs[key] = dict(text=''.join(ch+chr(0xe040-1) for ch in code),width=w)
    sheets = {}
    for k in SCENES:
        add(k,title(k),10,21)
    add('caption',caption(),4,22)
    for level in range(1,7):
        add('spark'+str(level),glint(level/6),4,28)
    add('crown',crown(),4,10)
    add('panel',panel().image,4,14)
    import regalia
    regalia.compile(add)
    import role_art
    role_art.compile(add)
    for k,c,h,a in [('red',RED,3,-3),('blue',ICE,3,-3)]:
        for n in [1,2,4,8,16,24]:
            add(k+str(n),strip(n,c,h),4,a)
    for text,c in [('칼날 · 단죄',(255,158,117)),('수문 · 도발과 결계',ICE),('성가 · 광역 치유',MINT),
                   ('현황',GOLD),('취소 · 귀환',IVORY),('조작법',IVORY),('음악 전환',GOLD),
                   ('공개 원정 참가',MINT),('역할 변경',GOLD),('참가 취소',IVORY),
                   ('전적',IVORY),('다시 참가 · 칼날',MINT),('다시 참가 · 수문',MINT),('다시 참가 · 성가',MINT)]:
        add('button/'+text,button(text,c),4,7)
    # One atlas for each style. Unicode remains readable in the generating Java sources.
    src = BASE.parent/'src/main/java/qfx'
    letters = set()
    for file in ['VesperRaid.java','VesperUi.java','Requiem.java']:
        letters.update(re.findall('[가-힣]',(src/file).read_text(encoding='utf-8')))
    letters.update('0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz·+−»/%.,:?_-!~=↑↗→↘↓↙←↖◆◇')
    digits = '0123456789'
    subsets = {'value':digits+'I/%인?', 'hp':digits+'/?', 'sp':digits+'/?', 'cool':digits+'?', 'uses':digits+'?'}
    for ch in sorted(letters):
        for style,a in [('subtitle',22),('value',9),('telegraph',-9),('readout',7),('hint',-5),('hp',-18),('sp',-35),('cool',-32),('uses',-37)]:
            if style in subsets and ch not in subsets[style]:
                continue
            add(style+'/'+ch,character(ch,style=='subtitle'),5 if style=='subtitle' else 4,a)
    assert first<0xf800
    images = {}
    for idx,((cell,scale,h,asc),entries) in enumerate(sheets.items()):
        # Atlas rows are uniform. Pack code points densely to avoid per-character files.
        width,height = cell*scale,h*scale
        tiles = [(c,img.crop((j*width,0,(j+1)*width,height))) for img,chars in entries for j,c in enumerate(chars)]
        cols = min(len(tiles),max(1,1024//width))
        rows = (len(tiles)+cols-1)//cols
        atlas = Image.new('RGBA',(cols*width,rows*height))
        codes = []
        for i,(ch,im) in enumerate(tiles):
            atlas.paste(im,(i%cols*width,i//cols*height))
            codes.append(ch)
        pixels = png(atlas)
        path = images.get(pixels)
        if path is None:
            path = 'font/v%03d.png'%idx
            images[pixels] = path
            emit('assets/qfx/textures/'+path,pixels)
        providers.append(dict(type='bitmap',file='qfx:'+path,height=h,ascent=asc,
                  chars=[''.join(codes[i:i+cols]).ljust(cols,'\0') for i in range(0,len(codes),cols)]))
    providers.append(dict(type='space',advances={' ':3,**{chr(0xe040+i):i for i in range(-30,31)}}))
    emit('assets/qfx/font/vesper.json',dict(providers=providers))
    emit('qfx-ui.json',glyphs)
    # The chat font addresses normal codepoints. Allow names and any symbols outside
    # the encounter subset to flow through to the player's own default font.
    chat = sorted(letters)
    atlas = Image.new('RGBA',(32*40,math.ceil(len(chat)/32)*40))
    for i,ch in enumerate(chat):
        atlas.paste(character(ch,False),(i%32*40,i//32*40))
    emit('assets/qfx/textures/font/letter.png',png(atlas))
    emit('assets/qfx/font/letter.json',dict(providers=[
        dict(type='bitmap',file='qfx:font/letter.png',height=10,ascent=8,
             chars=[''.join(chat[i:i+32]).ljust(32,'\0') for i in range(0,len(chat),32)]),
        dict(type='space',advances={' ':3}),
        dict(type='reference',id='minecraft:default')]))
    # Keep the selected weapon's actual name in its item component and tooltip.
    chars = ''.join(sorted(set("서약의장검종루철퇴새벽음차◇")))
    relic = Image.new('RGBA',(40*len(chars),44))
    for i,ch in enumerate(chars):
        tile = Image.new('RGBA',(40,44))
        if ch=='◇':
            d = ImageDraw.Draw(tile)
            d.line((0,22,39,22),GOLD,2)
            diamond(d,20,22,13,GOLD,9,INK)
            diamond(d,20,22,5,IVORY)
        else:
            mask = ink(tile.size,ch,face('nanummyeongjo',34),(20,22),0,1)
            overlay(tile,mask.filter(ImageFilter.MaxFilter(5)),(6,4,6,253),1,2)
            overlay(tile,mask,IVORY)
        relic.paste(tile,(40*i,0))
    emit('assets/qfx/textures/font/relic.png',png(relic))
    emit('assets/qfx/font/relic.json',dict(providers=[
        dict(type='bitmap',file='qfx:font/relic.png',height=11,ascent=6,chars=[chars]),
        dict(type='space',advances={' ':3}),dict(type='reference',id='minecraft:default')]))
    for license in sorted(FONTS.glob('*-OFL.txt')):
        emit('licenses/'+license.name,license.read_bytes())
