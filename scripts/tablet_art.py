"""Generate original UI artwork for the tablet. Requires Pillow. No model source files are rewritten."""
from pathlib import Path
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[1]/'src/main/resources/assets/blue_archive_plushies_plus/textures'
(root/'gui').mkdir(exist_ok=True)

# A folded drafting sheet with blue binding, stitched border, cut lines and an orbital insignia.
paper = Image.new('RGBA',(32,32))
p = ImageDraw.Draw(paper)
ink = '#18395e'
p.polygon([(4,1),(21,1),(28,8),(28,28),(25,31),(3,31),(3,2)],ink)
p.polygon([(5,3),(20,3),(26,9),(26,27),(24,29),(5,29)],'#9ad7ee')
p.polygon([(6,3),(20,3),(26,9),(26,26),(24,27),(6,27)],'#f4feff')
p.rectangle((4,3,7,29),'#2378c2')
p.line((5,3,5,28),'#4ddfff')
for y in [6,12,18,24]:
    p.rectangle((1,y,6,y+2),ink)
    p.line((2,y,5,y),'#defdff')
p.polygon([(20,2),(20,9),(27,9)],'#297ba9')
p.polygon([(21,3),(21,7),(25,7)],'#69dbff')
for x in range(10,24,4):
    p.line((x,24,x+1,24),'#579dd0')
p.rectangle((10,5,16,6),'#1c548a')
p.ellipse((10,11,23,17),outline='#1ec8f3',width=2)
p.polygon([(17,9),(22,21),(11,21)],'#155892')
p.polygon([(17,14),(19,19),(14,19)],'#89eaff')
p.line((11,16,18,17),'#44e9ff',2)
p.rectangle((22,22,25,25),ink)
p.rectangle((22,22,24,24),'#ffdc55')
paper.save(root/'item/blank_pattern.png',optimize=True)

# Screen coordinates are shared with TabletScreen. All labels and game items are drawn at runtime.
w,h=372,230
panel=Image.new('RGBA',(w,h),'#d8ecf7')
d=ImageDraw.Draw(panel)
def slant(x,y,width,height,tilt,c):
    d.polygon([(x+tilt,y),(x+width,y),(x+width-tilt,y+height),(x,y+height)],c)
def cross(x,y,r,c):
    d.line((x-r,y,x+r,y),c)
    d.line((x,y-r,x,y+r),c)
for x in range(-200,480,18):
    d.line((x,0,x-138,h),'#e9f6ff')
for y in range(32,h,18):
    d.line((0,y,w,y),'#eaf6fc')
d.rectangle((0,0,w,26),'#172f52')
d.rectangle((0,26,w,27),'#4dcfee')
slant(0,0,144,25,12,'#245486')
slant(124,0,19,25,12,'#3788c8')
slant(136,0,15,25,12,'#72efff')
slant(344,0,41,25,12,'#286496')
d.line((356,9,364,17),'white',2)
d.line((364,9,356,17),'white',2)
d.polygon([(17,4),(25,20),(9,20)],'#e3f9ff')
d.polygon([(17,10),(21,18),(13,18)],'#276397')
d.ellipse((6,8,28,15),outline='#47e4ff',width=2)
d.rounded_rectangle((189,35,364,223),5,'#94bcd8')
d.rounded_rectangle((189,34,364,221),5,'#ffffff')
d.rectangle((191,52,362,126),'#d8f3ff')
for x in range(191,363,10):
    d.line((x,52,x,126),'#c6e9fa')
for y in range(54,127,10):
    d.line((191,y,362,y),'#c6e9fa')
d.polygon([(191,52),(239,52),(191,111)],'#b8e4fa')
d.polygon([(262,126),(305,52),(362,52),(362,126)],'#eaf8ff')
for i in range(3):
    slant(194+i*6,54,7,7,4,'#ffffff')
for r,c in [(33,'#faffff'),(27,'#9dd9f5')]:
    d.ellipse((232-r,89-r,232+r,89+r),outline=c,width=2)
d.ellipse((200,113,264,122),'#a8cee5')
d.ellipse((202,112,262,120),'#c7e6f4')
for x,y in [(199,105),(265,66),(252,59),(209,69)]:
    cross(x,y,2,'#ffffff')
d.rectangle((191,127,362,143),'#224469')
slant(191,127,10,16,6,'#4ae0fd')
d.line((195,196,358,196),'#c1dce9')
d.rounded_rectangle((8,202,182,221),4,'#ffffff')
for x in (19,171):
    u=1 if x<90 else -1
    d.line([(x+2*u,208),(x-2*u,212),(x+2*u,216)],'#146da6',2)
panel.save(root/'gui/schale_tablet.png',optimize=True)
