"""Build Java 1.21.1 models and editable, self-contained Blockbench projects."""
import base64,json,uuid
from pathlib import Path
from PIL import Image,ImageDraw
root=Path(__file__).resolve().parents[1]
ns='blue_archive_plushies_plus'
assets=root/'src/main/resources/assets'/ns
sides=['north','south','west','east','up','down']
colors=['#101f39','#274767','#7395b4','#dceeff','#fcfeff','#65f5ff','#138ae1','#efaf49','#ffec97','#11559b','#ff8295']
def uid(s):return str(uuid.uuid5(uuid.NAMESPACE_URL,'bapp:'+s))
def init():
    global atlas,draw,cubes
    cubes=[]
    atlas=Image.new('RGBA',(256,256))
    draw=ImageDraw.Draw(atlas)
    for i,c in enumerate(colors):
        draw.rectangle((i*8,236,i*8+7,243),c)
def box(name,lo,hi,c,**faces):
    assert all(a<b for a,b in zip(lo,hi))
    # Eliminate buried contact faces, keep every exposed edge.
    result={}
    for k in sides:
        v=faces.get(k,c)
        if v is None:continue
        result[k]=dict(uv=[8*v+1,237,8*v+7,243] if isinstance(v,int) else v,texture=0)
    cubes.append(dict(name=name,from_=lo,to=hi,origin=[8,8,8],box_uv=False,faces=result,uuid=uid(name),type='cube'))
def save(name,title,display):
    texture=assets/'textures/item'/(name+'.png')
    atlas.save(texture,optimize=True)
    data='data:image/png;base64,'+base64.b64encode(texture.read_bytes()).decode()
    for c in cubes:c['from']=c.pop('from_')
    bb=dict(meta=dict(format_version='4.10',model_format='java_block',box_uv=False),
            name=title,resolution=dict(width=256,height=256),elements=cubes,
            outliner=[c['uuid'] for c in cubes],display=display,textures=[dict(id='0',name=name+'.png',
            namespace=ns,folder='item',uuid=uid(name),width=256,height=256,uv_width=256,uv_height=256,source=data)])
    local='schale_tablet' if name=='plush_handbook' else name
    (root/'models'/(local+'.bbmodel')).write_text(json.dumps(bb,indent=2),encoding='utf8')
    elements=[]
    for c in cubes:
        faces={k:dict(uv=[v/16 for v in f['uv']],texture='#0') for k,f in c['faces'].items()}
        elements.append({'from':c['from'],'to':c['to'],'faces':faces})
    export=dict(gui_light='front',textures={'0':ns+':item/'+name,'particle':'#0'},elements=elements,display=display)
    (assets/'models/item'/(name+'.json')).write_text(json.dumps(export,indent=2)+'\n',encoding='utf8')
    print(name,len(cubes),sum(len(c['faces']) for c in cubes))
def pose(rot,scale,offset=(0,0,0)):
    return dict(rotation=rot,scale=[scale]*3,translation=list(offset))
def emblem(x,y,c,b):
    draw.polygon([(x,y-26),(x-26,y+18),(x+26,y+18)],c)
    draw.polygon([(x,y-11),(x-12,y+11),(x+12,y+11)],b)
    draw.ellipse((x-33,y-11,x+33,y+8),outline=c,width=3)
    draw.ellipse((x+25,y-12,x+31,y-6),fill=c)
init()
# The front display faces south in Java GUI space.
draw.rectangle((0,0,175,111),'#0e192f')
for y in range(6,106):
    draw.line((6,y,169,y),(17+int(.25*y),80+y,166+int(.7*y)))
draw.polygon([(6,6),(94,6),(34,105),(6,105)],'#267fc6')
draw.polygon([(157,6),(169,6),(169,105),(86,105)],'#6be2f8')
for x in range(13,167,10):
    for y in range(12,105,10): draw.point((x,y),'#baedff')
draw.arc((33,0,143,110),210,332,'#74edff',2)
draw.arc((43,10,133,100),29,164,'#8feeff',2)
emblem(88,53,'#f4ffff','#2275bc')
for x in (16,25,34):draw.rounded_rectangle((x,14,x+5,16),1,'#c5fbff')
draw.rectangle((144,13,159,17),outline='white')
draw.rectangle((146,15,155,15),'#abfcff')
draw.rectangle((77,100,99,101),'#f6ffff')
draw.ellipse((86,1,89,4),'#476083')
for x,y in ((25,67),(133,31),(140,84),(41,34)):
    draw.line((x-3,y,x+3,y),'white')
    draw.line((x,y-3,x,y+3),'white')
draw.rectangle((0,116,175,227),'#d8e9f4')
draw.polygon([(0,116),(61,116),(0,214)],'#c2dbee')
draw.polygon([(161,116),(175,116),(175,227),(98,227)],'#aecfe8')
draw.rectangle((0,207,175,216),'#22496e')
draw.rectangle((0,217,175,219),'#37cafa')
emblem(88,171,'#3379aa','#d8e9f4')
for x in (119,128,137,146):draw.polygon([(x,216),(x+5,207),(x+9,207),(x+4,216)],'#63ecff')
for i in range(6):draw.rectangle((12+i*4,193,13+i*4,199),'#52799b')
box('Anodised shell',[.5,3.2,7.5],[15.5,12.8,8.5],2,south=[0,0,176,112],north=[0,116,176,228],up=3,down=1)
box('Lens housing',[1.1,10.4,7.25],[4.6,12.3,7.5],1,south=None)
box('Lens',[1.5,10.7,7.1],[2.8,12,7.25],0,south=None)
box('Lens reflection',[1.7,11.2,7.06],[2.25,11.75,7.1],5,south=None)
box('Flash',[3.4,11,7.18],[4,11.6,7.25],4,south=None)
# Side controls face east. The pen rests directly on the shell's top surface.
box('Power',[15.5,10.25,7.8],[15.72,11.95,8.23],6,west=None)
box('Volume',[15.5,6.55,7.8],[15.7,9.35,8.23],1,west=None)
box('Stylus',[3,12.8,7.75],[12.65,13.32,8.25],4,east=None,down=None)
box('Nib',[2.35,12.93,7.86],[3,13.19,8.14],1,east=None)
box('Pen band',[12.65,12.8,7.75],[13.1,13.32,8.25],6,west=None,east=None,down=None)
box('Pen cap',[13.1,12.8,7.75],[13.65,13.32,8.25],5,west=None,down=None)
display=dict(gui=pose([12,-22,0],1),ground=pose([90,0,0],.48,(0,2,0)),fixed=pose([0,180,0],.96))
for hand in ['lefthand','righthand']:
    display['firstperson_'+hand]=pose([8,-20,0],.56,(0,1,0))
    display['thirdperson_'+hand]=pose([65,180,0],.48,(0,1,0))
save('plush_handbook','SCHALE Tablet',display)
init()
box('Parcel',[3,2,3],[13,10,13],3,up=None)
box('Lid',[2.75,10,2.75],[13.25,12,13.25],6,up=5)
for x in (2.88,13):
    box('Ribbon side '+str(x),[x,2,7],[x+.12,10,9],7,up=None,**({'east':None} if x<3 else {'west':None}))
    box('Ribbon front '+str(x),[7,2,x],[9,10,x+.12],7,up=None,**({'south':None} if x<3 else {'north':None}))
box('Satin',[7,12,2.75],[9,12.12,13.25],8,down=None)
for a,b in [(2.75,7),(9,13.25)]:box('Satin '+str(a),[a,12,7],[b,12.12,9],8,down=None)
box('Knot',[7,12.12,7],[9,14,9],7,down=None)
for a,b in [(4.5,7),(9,11.5)]:box('Loop '+str(a),[a,12.12,7.25],[b,13.75,8.75],8,down=None,up=7)
save('gift_box','Plush Gift Box',dict(gui=pose([25,-33,0],1),ground=pose([0,0,0],.45,(0,3,0)),
    firstperson_righthand=pose([0,-24,0],.45),thirdperson_righthand=pose([60,0,0],.35)))
