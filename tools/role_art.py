"""Vesper job selector. Draw the three marks at native atlas resolution.
No global inventory textures or language keys are changed.
"""
from lettering import Plate, face, ink, overlay, mix
from PIL import Image, ImageDraw

PAPER = (240,234,218)
MUTED = (181,178,171)
METAL = (195,174,136)
BASE = (22,23,25)
# 54 logical pixels per choice. Each profile is a three-column target.
ROLES = (
    ('칼날','근접 공격','단죄','강타 80',110,(239,151,114)),
    ('수문','방어','결계','도발과 보호',155,(145,192,222)),
    ('성가','치유','화음','범위 회복 35',98,(131,211,181))
)

def mark(kind, color, size=160):
    """A broken blade, a vaulted escutcheon, and a resonant tuning fork.
    The shared grid is 40 units. Strokes and the voids between them scale together.
    """
    size *= 4
    image = Image.new('RGBA',(size,size))
    d = ImageDraw.Draw(image)
    scale = size/40
    def poly(*pts):
        d.polygon([(round(scale*x),round(scale*y)) for x,y in pts],color)
    def mirror(*pts):
        poly(*pts)
        poly(*[(40-x,y) for x,y in pts])
    if kind==0:
        # Swept cutting edge and a separate fuller. Hilt is canted on the same axis.
        poly((11,24),(28,7),(37,3),(33,12),(16,29),(14.5,27.5),(31,11),
             (33,7),(29,9),(12.5,25.5))
        poly((5,20),(9,22),(18,31),(20,35),(15,33),(7,25))
        poly((4,33),(9,28),(12,31),(7,36),(3,37))
        poly((23,6),(11,18),(13,14))
        poly((34,17),(22,29),(26,27))
    elif kind==1:
        # The spine of the shield is also the point of an arched gate.
        mirror((20,2),(29,7),(36,8),(35,19),(32,25),(27,31),(20,37),
               (20,34),(25,29),(30,23),(32.5,18),(33.5,10),(28,9.2),(20,5))
        mirror((20,9),(28.5,13),(28,19),(25,23),(25.8,15),(20,12))
        poly((20,15),(22,18),(20,30),(18,18))
    else:
        # Twin tines, an open throat and two diminishing sound waves.
        mirror((13,5),(15.5,7.5),(15.5,18),(17,21),(20,23),(20,26),
               (15.5,23.5),(13,19))
        poly((20,23),(21.2,25),(21.2,33),(22.5,35),(20,38),(17.5,35),(18.8,33),(18.8,25))
        poly((20,3),(21.2,9),(24,11),(21.2,13),(20,18),(18.8,13),(16,11),(18.8,9))
        mirror((8.5,10),(10.5,12),(10.5,20),(13.5,26),(8.5,21))
        mirror((4,14),(6,16),(6,21),(8,25),(4,21))
    return image.resize((size//4,size//4),Image.Resampling.LANCZOS)

def label(p,text,x,y,font,color,track=0,width=50):
    assert sum(font.getlength(c) for c in text)+(len(text)-1)*track<=4*width, text
    overlay(p.image,ink(p.image.size,text,font,(x*4,y*4),track),color)

def panel(selected=None):
    p=Plate(198,220)
    # Centre of the default 176 x 204 screen is (99,110). The caption is drawn by
    # Minecraft after this layer in #404040. The horizontal fold shares that ink.
    p.d.rectangle((0,0,791,879),BASE)
    p.d.rectangle((12*4,114*4,186*4-1,130*4-1),(64,64,64))
    p.d.rectangle((2,2,789,877),outline=(91,85,73),width=1)
    label(p,'VESPER',99,9,face('cinzel',20,630),METAL,6)
    label(p,'직업 선택',99,22,face('nanummyeongjo',47),PAPER,2,width=100)
    label(p,'고유 기술',99,122,face('notosanskr',26,550),PAPER,2)
    for a,b in ((18,77),(121,180)):
        p.stroke((94,85,69),(a,9),(b,9))
    for x in (72,126):
        p.stroke((61,61,61),(x,36),(x,111))
        p.stroke((61,61,61),(x,133),(x,176))
    for i,(name,role,skill,detail,hp,color) in enumerate(ROLES):
        x=45+i*54
        p.image.alpha_composite(mark(i,color),((x-20)*4,37*4))
        label(p,name,x,89,face('nanummyeongjo',47),PAPER,3)
        label(p,role,x,104,face('notosanskr',29,550),color)
        label(p,skill,x,139,face('notosanskr',34,630),PAPER)
        label(p,detail,x,153,face('notosanskr',28,500),MUTED)
        label(p,'HP  '+str(hp),x,170,face('notosanskr',26,610),color,1)
        active=selected==i
        p.d.rectangle(((x-23)*4,187*4,(x+23)*4-1,205*4-1),
                      fill=color if active else mix(BASE,color,.10),
                      outline=color if active else mix(BASE,color,.67),width=2)
        label(p,'선택 중' if active else '선택',x,196,face('notosanskr',31,590),BASE if active else color,2)
    foot='선택 즉시 참가    ·    ESC 닫기' if selected is None else '참가 취소    /vesper leave'
    label(p,foot,99,212,face('notosanskr',22,450),MUTED,1,width=144)
    return p.image

def compile(add):
    atlas=panel()
    # 26.3 bitmap cells must fit in 255 physical pixels in either direction.
    for row in range(4):
        top=55*row
        add('roles/'+str(row),atlas.crop((0,4*top,792,4*(top+55))),4,21-top)
    # Only the last strip changes for a returning player.
    for i,key in enumerate(('blade','guard','cantor')):
        add('roles/'+key,panel(i).crop((0,660,792,880)),4,-144)
