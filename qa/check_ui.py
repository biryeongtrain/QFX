"""Validate every rendered tile against the 26.3 bitmap advance and GUI placement."""
from pathlib import Path
import json,zipfile,io,hashlib
from PIL import Image

root=Path(__file__).resolve().parents[1]
with zipfile.ZipFile(root/'build/qfx.zip') as z:
    names=z.namelist()
    assert not any(s.endswith(('.otf','.ttf')) or s.startswith('assets/minecraft/font/') for s in names)
    for name in ('notosanskr','nanummyeongjo','cinzel'):
        file=name+'-OFL.txt'
        assert z.read('licenses/'+file)==(root/'tools/fonts'/file).read_bytes()
    doc=json.loads(z.read('qfx-ui.json'))
    fonts={name:json.loads(z.read('assets/qfx/font/'+name+'.json'))['providers'] for name in ('letter','vesper','relic')}
    assert set('서약의장검종루철퇴새벽음차◇')==set(fonts['relic'][0]['chars'][0])
    assert fonts['letter'][-1]==dict(type='reference',id='minecraft:default')
    advances={}
    glyphs={}
    for font in fonts.values():
        for p in font:
            if p['type']=='space':
                if font==fonts['vesper']:advances.update(p['advances'])
                continue
            if p['type']!='bitmap':continue
            rows=p['chars']
            assert p['ascent']<=p['height'] and len(set(map(len,rows)))==1
            img=Image.open(io.BytesIO(z.read('assets/qfx/textures/'+p['file'].split(':')[1]))).getchannel('A')
            w,h=img.width//len(rows[0]),img.height//len(rows)
            assert img.size==(w*len(rows[0]),h*len(rows)) and 0<w<256 and 0<h<256
            for row,line in enumerate(rows):
                for col,ch in enumerate(line):
                    if ch=='\0':continue
                    tile=img.crop((w*col,h*row,w*(col+1),h*(row+1)))
                    assert tile.getextrema()[1]>=26,(ch,p['file'])
                    if font==fonts['vesper']:
                        glyphs[ch]=(tile,p['height'],p['ascent'])
                        assert ch not in advances
                        advances[ch]=int(.5+tile.getbbox()[2]*p['height']/h)+1
                        assert advances[ch]<=32
    for key,item in doc.items():
        assert sum(advances[ch] for ch in item['text'])==item['width'],key
    # Four 55-pixel bitmap rows meet flush at the 9x5 title anchor.
    # A hole here exposes vanilla chest art or the player inventory grid.
    for name in ('0','1','2','3','blade','guard','cantor'):
        row=int(name) if name.isdigit() else 3
        run=doc['roles/'+name]
        assert run['width']==198
        for ch in run['text'][::2]:
            tile,h,asc=glyphs[ch]
            assert (h,asc)==(55,21-row*55) and tile.getextrema()==(255,255)
    def width(style,s):
        return sum(3 if c==' ' else doc[style+'/'+c]['width'] for c in s)
    def fits(style,limit,examples):
        biggest=max(width(style,text) for text in examples)
        assert biggest<=limit,(style,biggest,limit)
        print(style,biggest,'/',limit)
    fits('hint',174,['생존 30/30  ·  피해 80400  ·  구조 20','구조 대기  ·  진행 51  ·  남은 불씨 8',
                     '불씨 소진  ·  동료의 전투를 지켜봅니다'])
    fits('hint',80,['북'+a+' 32m 100%' for a in '↑↗→↘↓↙←↖']+['구조 중  WWWW','종지기를 조준','◇ 표적 ↘ 29m'])
    fits('hp',48,['155 / 155','110 / 110','98 / 98'])
    fits('sp',48,['100 / 100'])
    fits('cool',15,['11'])
    fits('readout',112,['칼날 10  수문 10  성가 10'])
    fits('telegraph',114,['두 겹의 재  ·  중간 고리','일식  ·  두 번째 서약','방벽 12345   집중 공격','삼연참  III  ·  앞','북1  동1  남1  서1'])
    fits('subtitle',148,['공개 원정 · 30인 · 수문 · 북쪽 종','두 곳 이상의 종이 침묵했습니다','동료가 가까이 서면 구조됩니다','5분 59초  ·  정식 원정 토벌'])
    fits('value',43,['III   32%','I   100%','30/30인'])
    for key in ('crown','panel','belt/guard','belt/blade','belt/cantor','caption'):
        assert doc[key]['width']*(2 if key=='caption' else 1)<=320
    for key in ('arrival','dawn','ashes','rise','seal','four','knell','fallen'):
        assert doc[key]['width']==96 and len(doc[key]['text'])==8
    # Rasterize the actual alpha at four samples per GUI pixel, compensating every
    # bitmap's spacer. Origin H-65 minus the glyph ascent. Ensure the vanilla selection,
    # hotbar items, locator, armor, food, XP and hearts all fall inside opaque material.
    def stamp(canvas,key,left):
        for ch in doc[key]['text']:
            if ch in glyphs:
                tile,h,asc=glyphs[ch]
                if tile.height!=4*h:
                    tile=tile.resize((int(tile.width*4*h/tile.height),4*h),Image.Resampling.NEAREST)
                canvas.paste(tile,(left*4,(320-65-asc)*4),tile)
            left+=advances[ch]
    def opaque(canvas,x,delta,w,h):
        region=canvas.crop((4*x,4*(320-delta),4*(x+w),4*(320-delta+h)))
        assert region.getextrema()==(255,255),(x,delta,w,h,region.getextrema())
    for role in ('blade','guard','cantor'):
        base=Image.new('L',(264*4,320*4))
        stamp(base,'belt/'+role,0)
        opaque(base,40,60,184,60)
        for rows in range(1,53):
            layer=base.copy()
            top=49+(rows-1)*max(12-rows,3)
            if top>60:
                stamp(layer,'parapet',36)
                for i in range(1,1+max(0,(top-79+23)//24)):stamp(layer,'extension'+str(i),37)
            opaque(layer,41,top,81,top-32)
    assert not any(n.startswith('assets/minecraft/textures/gui/') for n in names)
    print('Native footprint opaque across 3 roles and 52 health row counts')
    print('UI bytes',sum(p.compress_size for p in z.infolist() if '/font/' in p.filename or p.filename=='qfx-ui.json'))
    print('advances',len(advances),'runs',len(doc),'pack SHA-1',hashlib.sha1((root/'build/qfx.zip').read_bytes()).hexdigest())
