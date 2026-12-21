"""Original pixel sprites for the pose pin and particle atlas. Run with Pillow."""
from pathlib import Path
from PIL import Image, ImageDraw
import json

base=Path(__file__).resolve().parents[1]/'src/main/resources/assets/blue_archive_plushies_plus'
(base/'particles').mkdir(exist_ok=True)
(base/'textures/particle').mkdir(exist_ok=True)
pin=Image.new('RGBA',(32,32))
d=ImageDraw.Draw(pin)
edge='#122b56'
d.polygon([(3,30),(6,21),(19,9),(23,13),(11,25)],edge)
d.line([(5,27),(19,13)],'#93c6ed',3)
d.line([(6,26),(19,13)],'white')
for points in [[(3,8),(13,10),(11,19),(5,16)],[(29,15),(26,24),(17,21),(21,15)]]:
    d.polygon(points,'#65ddff',edge,2)
d.polygon([(3,7),(11,9),(10,14),(5,11)],'#edfdff',edge)
d.polygon([(29,15),(26,20),(21,20),(22,14)],'#edfdff',edge)
for r,color in [(9,edge),(8,'#eda549'),(7,'#fff5ad'),(6,'#164396'),(5,'#237ddd')]:
    d.polygon([(18-r,12),(18,12-r),(18+r,12),(18,12+r)],color)
d.polygon([(18,7),(19,11),(22,12),(19,13),(18,17),(17,13),(14,12),(17,11)],'white')
d.arc((8,1,29,8),0,360,edge,3)
d.arc((9,2,28,7),0,360,'#7efbff',1)
pin.save(base/'textures/item/pose_pin.png')
for name in ('star','note'):
    im=Image.new('RGBA',(16,16))
    d=ImageDraw.Draw(im)
    if name=='note':
        d.polygon([(6,3),(14,1),(14,11),(12,13),(9,13),(8,10),(10,8),(12,8),(12,5),(7,6),(7,13),(5,15),(1,15),(0,12),(2,10),(5,10),(5,3)],'white')
        d.line([(2,14),(5,14),(6,13),(6,11)],'#ababab')
        d.line([(10,12),(12,12),(13,11)],'#ababab')
    else:
        d.polygon([(7,0),(9,5),(10,6),(15,7),(10,9),(9,10),(7,15),(6,10),(5,9),(0,7),(5,6),(6,5)],'white')
        d.rectangle((6,6,8,8),'#b0b0b0')
        d.rectangle((12,1,13,2),'white')
        d.rectangle((2,12,3,13),'white')
    # crisp one-pixel outline, with transparent corners
    out=Image.new('RGBA',im.size)
    for x in range(16):
        for y in range(16):
            if im.getpixel((x,y))[3]:
                ImageDraw.Draw(out).rectangle((x-1,y-1,x+1,y+1),(72,84,118,235))
    out.alpha_composite(im)
    out.save(base/f'textures/particle/{name}.png')
    (base/f'particles/{name}.json').write_text(json.dumps({'textures':['blue_archive_plushies_plus:'+name]})+'\n','utf8')
