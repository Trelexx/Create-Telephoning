"""Original cuboid models, materials, recipes and loot tables. Run from repository root."""
import json, random, math
from pathlib import Path
from PIL import Image,ImageDraw
random.seed(101)
ns='create_telephoning'
root=Path('src/main/resources')
assets=root/'assets'/ns
data=root/'data'/ns
def out(path,obj):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(obj,ensure_ascii=False,indent=1)+'\n',encoding='utf8')
palette={'alloy':'b7b3a5','edge':'d6d2c5','socket':'575955','iron':'484c55','rim':'737681','dark':'21232d','black':'11151c','brass':'bb7c35','bright':'ecc174',
    'copper':'af5736','blue':'365469','cream':'dbc298','white':'f5e1b5','tan':'aa8960','green':'49d492',
    'red':'db503c','jade':'2d7767','lcd':'a6be96','amber':'ffae39','grey':'90959a','rubber':'292e38'}
folder=assets/'textures/block';folder.mkdir(parents=True,exist_ok=True)
for name,h in palette.items():
    img=Image.new('RGB',(16,16)); rgb=bytes.fromhex(h)
    for y in range(16):
        for x in range(16):
            val=random.randint(-6,6)+([1,0,3,-2][y%4] if name not in ['cream','tan'] else 0)
            if name in ['iron','rim','blue'] and x%8==0:val-=8
            if name in ['brass','bright','copper']:val+=[-7,1,16,5,0,-10,5,2][(x+y//3)%8]
            img.putpixel((x,y),tuple(max(0,min(255,c+val)) for c in rgb))
    img.save(folder/(name+'.png'))
for name in ['display','grate','plate','keys','meter']:
    im=Image.new('RGB',(32,16),'#252633');d=ImageDraw.Draw(im)
    if name=='display':
        d.rectangle((1,1,30,14),fill='#98af8a')
        for x,bits in zip((6,13,20),('010010010010010','111101101101111','010010010010010')):
            for j,v in enumerate(bits):
                if v=='1': d.rectangle((x+2*(j%3),3+2*(j//3),x+2*(j%3)+1,4+2*(j//3)),fill='#2b4137')
        d.line((27,5,27,7),fill='#3a6751');d.point((29,6),fill='#3a6751')
    elif name=='grate':
        for y in range(0,16,3):
            d.line((0,y,31,y),fill='#666874');d.line((0,y+1,31,y+1),fill='#11151c')
        for x in [1,15,30]:d.line((x,0,x,15),fill='#444750')
    elif name=='plate':
        d.rectangle((0,0,31,15),fill='#ae753b',outline='#e3b661')
        for x in (2,29):
            for y in (2,13): d.point((x,y),fill='#3b3032')
        d.line([(13,4),(8,4),(8,11),(13,11)],fill='#402d23',width=2)
        d.line((17,4,24,4),fill='#402d23',width=2);d.line((20,4,20,12),fill='#402d23',width=2)
    elif name=='keys':
        for x in range(2,31,4):
            for y in range(1,15,4):d.rectangle((x,y,x+2,y+2),fill='#d5bc8a' if y<11 else '#918169')
    else:
        for x in range(2,30,3):
            d.line((x,13,x,random.randint(2,11)),fill='#6cda9d',width=2)
        d.line((1,14,30,14),fill='#459770')
    im.save(folder/(name+'.png'))
sides='up down north south east west'.split()
def box(x,y,z,X,Y,Z,m,face=None,angle=0,center=(8,0,6)):
    faces={k:{'texture':'#'+m} for k in sides}
    for k,t in (face or {}).items():
        faces[k]={'texture':'#'+t,'uv':[0,0,16,16]}
        if k=='up':faces[k]['rotation']=180
    elem={'from':[x,y,z],'to':[X,Y,Z],'faces':faces}
    if angle:elem['rotation']={'angle':angle,'origin':list(center),'axis':'y'}
    parts.append(elem)
def model(path,elements,particle='iron'):
    materials={f['texture'][1:] for e in elements for f in e['faces'].values()}|{particle}
    obj={'parent':'minecraft:block/block','textures':{k:ns+':block/'+k for k in sorted(materials)}|{'particle':'#'+particle},'elements':elements}
    out(assets/('models/'+path+'.json'),obj)
def ring(cx,cz,r,y,Y,n,w,m):
    for i in range(n):
        rad=i*math.tau/n
        x=round(cx+r*math.cos(rad),3);z=round(cz+r*math.sin(rad),3)
        box(x-w/2,y,z-w/2,x+w/2,Y,z+w/2,m)
def handset(retro):
    global parts
    parts=[]
    if retro:
        for x in (3.3,12.7):
            box(x-1.9,5.25,9.3,x+1.9,7.5,13.3,'tan')
            box(x-1.7,5.15,9.5,x+1.7,7.9,13.1,'cream')
            box(x-1.4,7.9,9.8,x+1.4,8.35,12.8,'white')
        box(3.6,7.1,10.05,12.4,8.5,12.55,'cream')
        box(5.1,8.45,10.3,10.9,8.7,12.3,'white')
    else:
        for z in [4.1,11.4]:
            box(10.65,2.4,z-1.85,14.55,4.9,z+1.85,'rubber')
            box(10.9,4.7,z-1.55,14.3,5.3,z+1.55,'iron')
        box(11.25,4,4.35,13.95,5.2,11.1,'iron')
        box(11.55,5.2,5,13.65,5.45,10.5,'rim')
        for z in [3.4,3.9,4.4]:box(11.6,5.3,z,13.6,5.38,z+.2,'black')
    return parts
parts=[]
for n in ('rotary','office'):
    retro=n=='rotary'
    receiver=handset(retro)
    model('block/'+n+'_receiver',receiver)
    parts=[]
    if retro:
        box(1.3,0,1.3,14.7,.65,13.9,'rubber')
        box(1,.65,1,15,2.3,14,'tan')
        box(1.25,2.3,1.25,14.75,3,13.75,'cream')
        box(1.7,3,1.7,14.3,3.6,13.4,'cream')
        box(2.2,3.6,2,13.8,4.05,13,'white')
        box(3.3,4,9.2,12.7,5.25,13,'cream')
        for x in (2.65,11.65):box(x,3.8,9.4,x+1.7,5.35,12.7,'cream')
        for x in [3,12]:
            for z in [9.05,12.8]: box(x,4,z,x+1,5.9,z+.6,'tan')
        ring(8,6,3.46,4.05,4.23,32,.8,'brass')
        box(4.9,4.05,2.9,11.1,4.24,9.1,'tan')
        box(5.8,4.05,2.35,10.2,4.23,9.65,'tan')
        for x in [4.35,10.8]:box(x,4.05,4,x+.85,4.23,8,'tan')
        box(6.6,4.25,4.6,9.4,4.54,7.4,'cream',{'up':'plate'})
        box(3.6,4.57,4.1,5.4,4.78,4.62,'iron')
        wheel=[]
        body=parts;parts=[]
        ring(8,6,3.15,4.25,4.38,32,.83,'bright')
        ring(8,6,1.96,4.25,4.38,26,.76,'brass')
        for j in range(10):
            t=math.radians(37+j*27)
            x=round(8-2.65*math.cos(t),3); z=round(6+2.65*math.sin(t),3)
            box(x-.48,4.32,z-.48,x+.48,4.48,z+.48,'copper')
            box(x-.36,4.48,z-.36,x+.36,4.51,z+.36,'black')
        wheel=parts;model('block/wheel',wheel);parts=body
    else:
        box(1.25,0,1.4,14.75,.65,13.7,'black')
        box(1,.65,1.1,15,2.15,14,'iron')
        box(1.25,2.15,1.35,14.75,2.45,13.75,'rim')
        box(1.5,2.45,9,10,3.3,13.5,'iron')
        box(2,3.3,9.35,9.45,3.55,13.12,'black',{'up':'display'})
        box(1.4,2.45,1.7,9.95,2.52,8.75,'dark')
        for row in range(4):
            for col in range(3):
                x=7.65-1.95*col;z=7-1.56*row
                box(x,2.52,z,x+1.55,2.94,z+1.19,'grey' if row<3 else 'rim')
                box(x+.58,2.94,z+.35,x+.92,2.99,z+.84,'dark')
        for j,m in enumerate(['red','amber','jade']):box(1.85,2.52,2.4+2*j,3.1,3,3.9+2*j,m)
        wheel=[]
    box(7.4,1.3,13.9,8.6,2.5,14.1,'black')
    box(7.6,1.5,14.1,8.4,2.25,14.24,'brass')
    for j in range(15):
        z=3+.53*j
        box(14.98,.92,z,15.48+(j%2)*.34,1.5,z+.4,'rubber')
    box(14.3,1.1,10.8,15.46,4.1 if not retro else 6.4,11.4,'rubber')
    box(2.2,1.15,.88,3.5,1.8,1.12,'dark')
    model('block/'+n,parts,'cream' if retro else 'iron')
    model('item/'+n,parts+receiver+wheel,'cream' if retro else 'iron')
parts=[];box(2.36,1.27,.85,3.34,1.67,.88,'green');model('block/led',parts)
parts=[];box(2.25,11.1,.19,3.26,11.93,.32,'green');model('block/status',parts)
for index,n in enumerate(['exchange','switch','server','gateway','terminal']):
    parts=[]
    accent=['brass','jade','blue','copper','tan'][index]
    box(.45,.4,.7,15.55,13.55,15.2,'iron',{'east':'grate','west':'grate'})
    box(1,1,.45,15,13,1,'dark')
    for x in (0,14.8):
        box(x,0,.4,x+1.2,14,15.4,'rim')
        for y in (1,12):
            box(x+.22,y,.18,x+.94,y+.7,.43,'grey')
            box(x+.25,y+.24,.15,x+.91,y+.43,.19,'dark')
    for y in (0,13):box(1.2,y,.4,14.8,y+1,15.5,accent)
    box(1.7,10.5,.3,14.3,12.6,.47,'iron')
    box(2.1,11,.27,3.4,12,.31,'black')
    box(9.4,10.75,.18,13.9,12.44,.32,'brass',{'north':'plate'})
    for x in range(3,14,2):
        box(x,14,4,x+.65,14.12,11.5,'dark')
    for x in (0,15.9):
        box(x,4,3,x+.12,10,13,'rim',{'east':'grate','west':'grate'})
    if n=='terminal':
        box(2.4,3,.18,13.6,10.1,.6,'rim')
        box(3,3.6,.1,13,9.5,.24,'black',{'north':'meter'})
        box(2,1.2,0,14,2.8,.7,'rim',{'north':'keys'})
    elif n=='switch':
        for k in range(2):
            for j in range(5):
                x=2+j*2.52;y=2.3+k*4
                box(x,y,.23,x+2,y+2.9,.52,'rim')
                box(x+.2,y+.2,.15,x+1.8,y+2,.28,'black')
                box(x+.4,y+2.34,.14,x+1.34,y+2.64,.26,'green' if j%2 else 'amber')
    elif n=='gateway':
        for x in [2,8.4]:
            box(x,2,.22,x+5.6,9.7,.5,'copper')
            box(x+.45,2.45,.14,x+5.1,9.2,.25,'dark',{'north':'grate'})
            box(x+1.2,4.6,.04,x+4.4,7,.2,'brass')
            box(x+1.65,5,.02,x+4,6.6,.05,'black')
    else:
        for row in range(4 if n=='server' else 3):
            y=1.6+row*(2.15 if n=='server' else 2.85)
            box(1.8,y,.23,14.2,y+1.88,.5,accent)
            box(2.15,y+.18,.17,10.7,y+1.7,.26,'dark',{'north':'grate'})
            for j in range(2):
                x=11.4+j*1.35;box(x,y+.58,.14,x+.72,y+1.19,.25,'amber' if row==1 else 'green')
    for j in range(6):
        x=1.75+j*2.5
        box(x-.87,3.08,15.15,x+.87,4.92,15.65,['red','black','brass','brass','brass','brass'][j])
        box(x-.55,3.42,15.65,x+.55,4.58,15.85,'dark')
    model('block/'+n,parts)
    out(assets/('models/item/'+n+'.json'),{'parent':ns+':block/'+n})
blocks=['exchange','switch','server','gateway','terminal','office','rotary']
for n,ingredient in zip(blocks,['create:precision_mechanism','minecraft:repeater','computercraft:computer_normal','minecraft:ender_pearl','minecraft:glass_pane','minecraft:black_dye','minecraft:bone_meal']):
    out(assets/('blockstates/'+n+'.json'),{'variants':{'facing='+d:{'model':ns+':block/'+n,'y':i*90} for i,d in enumerate(['north','east','south','west'])}})
    out(data/('recipe/'+n+'.json'),{'type':'minecraft:crafting_shaped','category':'redstone','pattern':[' C ','TAT',' B '],
         'key':{k:{'item':i} for k,i in zip('CATB',[ns+(':dial_unit' if n in blocks[-2:] else ':line_card'),ingredient,'create:electron_tube','create:brass_casing' if n not in blocks[-2:] else 'minecraft:copper_ingot'])},
         'result':{'id':ns+':'+n,'count':1}})
    out(data/('loot_table/blocks/'+n+'.json'),{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':ns+':'+n}],'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
out(root/'data/minecraft/tags/block/mineable/pickaxe.json',{'replace':False,'values':[ns+':'+n for n in blocks]})

# CEE 1.0.43 shares one stamped cover and a 1 texel/unit grid across the
# CPU and hub. Sample the installed resource pack, never bundle CEE artwork.
cee='computercraft_cee_addon:block/cee_'
skins={'case':cee+'computer_module','bus':cee+'data_hub','indicator':cee+'power_module_a'}
def tile(skin,u,v,w,h,rotation=0):
    face={'texture':'#'+skin,'uv':[u/2,v/2,(u+w)/2,(v+h)/2]}
    if rotation:face['rotation']=rotation
    return face
def piece(name,low,high,**faces):
    parts.append({'name':name,'from':low,'to':high,'faces':faces})
def hardware(path):
    used={'case'}|{face['texture'][1:] for part in parts for face in part['faces'].values()}
    out(assets/('models/block/'+path+'.json'),{
        'parent':'minecraft:block/block',
        'textures':{k:skins[k] for k in sorted(used)}|{'particle':'#case'},
        'elements':parts})

def front_key(x1,x2,style,depth):
    # Four contacts at y=2. Leave x=11..13 free for the glass lens. Raised
    # cover over the selected bank. North is viewed from the high X side.
    if style in ('red','graphite'):
        row=0 if style=='red' else 4
        front=tile('case',12,row+1,2,2)
        top=tile('case',12,row,2,2,180)
        bottom=tile('case',12,row+1,2,2,180)
        left=tile('case',14,row+1,2,2)
        right=tile('case',16,row+1,2,2)
    else:
        front=tile('bus',0,21,2,2)
        top=tile('bus',2,21,-2,1)
        bottom=tile('bus',2,22,-2,1)
        left=tile('bus',0,21,1,2)
        right=tile('bus',8,21,-1,2)
    piece(style+' contact',[x1,1,1-depth],[x2,3,1],
        north=front,up=top,down=bottom,east=left,west=right)

def bezel(x1,x2,depth):
    # Sheet-metal returns around a group of keys. Both sides are visible.
    for y in (.5,3.5):
        piece('lip',[x1,y,1-depth],[x2,y,1],
            up=tile('case',12,12,2,4,90),down=tile('case',12,16,2,-4,270))
    for x in (x1-.5,x2+.5):
        if x>=11:continue
        piece('guard',[x,0,1-depth],[x,4,1],
            east=tile('case',12,16,2,4),west=tile('case',14,16,-2,4))

# Each row represents a different front panel, in the same four-unit bay.
for n,bounds,keys,covers in [
    ('exchange',[4,6,8,10,11],[('pin',.25),('red',2),('graphite',2),('pin',.25)],[(6,10,2)]),
    ('switch',[3.5,5.5,7.5,9.5,11],[('pin',1)]*4,[(3.5,11,2)]),
    ('server',[4,5.5,7,9,11],[('pin',.20),('pin',.20),('red',2),('graphite',2)],[(7,11,2)]),
    ('gateway',[3,5,7,9,11],[('red',1.5),('graphite',1.5),('graphite',1.5),('red',1.5)],[(3,7,2),(7,11,2)])]:
    parts=[]
    piece('stamped chassis',[2,0,1],[14,4,15],
        up=tile('case',0,3,12,14,180),down=tile('case',20,8,12,14),
        north=tile('case',0,16,12,4),east=tile('case',32,4,-14,4),
        west=tile('case',18,0,14,4))
    # Recessed rear row at the native HUB contact plane.
    piece('recess',[2.02,.03,15],[13.98,3.97,13],
        south=tile('bus',0,17,12,4,180),up=tile('bus',12,0,-12,2),
        down=tile('bus',20,8,-2,12,90),east=tile('bus',30,4,2,4),west=tile('bus',30,4,2,-4,180))
    piece('power, return and rear data',[3,1,13],[13,3,15],
        south=tile('bus',1,18,10,2,180),east=tile('bus',3,18,-2,2,180),
        west=tile('bus',9,18,2,2,270),up=tile('bus',1,20,10,-2,180),down=tile('bus',1,20,10,-2,180))
    for (left,right),(style,depth) in zip(zip(bounds,bounds[1:]),keys):front_key(left,right,style,depth)
    for cover in covers:bezel(*cover)
    for x in (2.5,13.5):
        if not any(x in (lo-.5,hi+.5) for lo,hi,_ in covers):
            piece('pull tab',[x,0,-1],[x,4,1],east=tile('case',12,16,2,4),west=tile('case',14,16,-2,4))
    hardware('module_'+n)
    # Inherit the same item transformations as CEE modules, also on the ground.
    out(assets/('models/item/'+n+'.json'),{'parent':ns+':block/module_'+n})

# Native power lens and matching two-pixel amber/red variants. The dark
# glass is printed on the chassis and shows through when the module is off.
for color,face in [('green',tile('indicator',1,15,2,2)),
                   ('amber',tile('case',1,1,2,2,180)),
                   ('red',tile('case',12,1,2,2))]:
    parts=[]
    piece('status lens',[11,2,.97],[13,4,.97],north=face)
    hardware('lamp_'+color)

for n,material in [('dial_unit','create:cogwheel'),('line_card','minecraft:redstone')]:
    parts=[]
    if n=='dial_unit':
        ring(8,8,4,6,8,12,2.2,'brass')
        box(5.5,5,5.5,10.5,9,10.5,'iron')
        box(7,4,7,9,10,9,'bright')
        box(3.6,6.1,7.2,12.4,7.8,8.8,'copper')
        box(7.2,6.1,3.6,8.8,7.8,12.4,'copper')
    else:
        box(2,6,3,14,7,13,'jade')
        for x in range(3,14,2): box(x,5.95,2,x+.81,7.08,4,'bright')
        for x in [3,8.3]:
            box(x,7,5,x+4.4,8,9,'dark')
            for z in range(5,9):box(x-.45,7,z,x+4.85,7.35,z+.47,'grey')
        box(3,7,10,13,9,12,'alloy',{'north':'grate'})
    model('item/'+n,parts)
    out(data/('recipe/'+n+'.json'),{'type':'minecraft:crafting_shapeless','category':'redstone',
        'ingredients':[{'item':item} for item in (material,'computercraft_cee_addon:data_cable','minecraft:copper_ingot')],
        'result':{'id':ns+':'+n,'count':2}})
