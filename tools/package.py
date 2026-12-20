"""Check release contents and export the mod plus source archive. Run after gradlew clean build."""
import hashlib, json, shutil, struct, zipfile, tomllib
from pathlib import Path
import soundfile as sf
import numpy as np
from io import BytesIO

name='create_telephoning-1.2.0'
out=Path('dist')
out.mkdir(exist_ok=True)
jar=Path('build/libs')/(name+'.jar')
res=Path('src/main/resources')
def digest(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()
for row in Path('dependencies.sha256').read_text().splitlines():
    if row.startswith("#"): continue
    expected,filename=row.split('  ')
    assert digest(Path('libs')/filename)==expected.lower(),filename
with zipfile.ZipFile(jar) as z:
    assert z.testzip() is None
    content=set(z.namelist())
    for f in res.rglob('*'):
        if f.is_file(): assert f.read_bytes()==z.read(f.relative_to(res).as_posix()),f
    m=tomllib.loads(z.read('META-INF/neoforge.mods.toml').decode())
    assert m['mods'][0]['modId']=='create_telephoning' and m['mods'][0]['version']=='1.2.0'
    assert z.read(m["mods"][0]["logoFile"]).startswith(b"\x89PNG")
    classes=[p for p in content if p.endswith('.class')]
    assert all(p.startswith('dev/telephoning/') and struct.unpack('>H',z.read(p)[6:8])[0]==65 for p in classes)
    assert not any('Tests' in p or 'ClientCheck' in p or 'bench.nbt' in p or p.endswith('.jar') for p in content)
    for k in ('RackItem','RackState','RackAudio','RackRenderer','RackSignals','mixin/RackEntityMixin','mixin/RackBlockMixin','mixin/RackRendererMixin','VoicePlugin','MailData','TabBands','mixin/CreativeScreenMixin','ClientSetup','Exchange','Wiring','LineBlock','ConsoleScreen','Lessons','JeiNotes','Telephoning'):
        assert 'dev/telephoning/'+k+'.class' in content
    objects={k:json.loads(z.read(k)) for k in content if k.endswith('.json')}
    prefix='assets/create_telephoning/'
    assert objects[prefix+'lang/en_us.json'].keys()==objects[prefix+'lang/ru_ru.json'].keys()
    # Validate that the skin bindings resolve in the installed dependency and
    # every item uses the exact same mesh in the inventory and in CEE bays.
    with zipfile.ZipFile('libs/computercraft_cee_addon-1.0.0+86f9ab3.jar') as cee:
        reference=json.loads(cee.read('assets/computercraft_cee_addon/models/block/cee_computer_module_item.json'))['elements'][0]
        for role in ('exchange','switch','server','gateway'):
            key='block/module_'+role
            assert objects[prefix+'models/item/'+role+'.json']=={'parent':'create_telephoning:'+key}
            parts=objects[prefix+'models/'+key+'.json']['elements']
            assert parts[0]['from']==[2,0,1] and parts[0]['to']==[14,4,15]
            for side in ['up','north','east','west','down']:
                face=reference['faces'][side]
                actual=parts[0]['faces'][side]
                assert face['uv']==actual['uv'] and face.get('rotation',0)==actual.get('rotation',0)
            contacts=[p for p in parts if p['name'].endswith(' contact')]
            assert len(contacts)==4 and all(p['to'][0]<=11 for p in contacts)
            print(role,'CEE case UVs and lens clearance verified')
        for path,model in objects.items():
            if not path.startswith((prefix+'models/block/module_',prefix+'models/block/lamp_')):continue
            for tex in model['textures'].values():
                if tex.startswith('#'):continue
                namespace,sprite=tex.split(':')
                assert namespace=='computercraft_cee_addon'
                assert 'assets/'+namespace+'/textures/'+sprite+'.png' in cee.namelist()
    assert not any(path.startswith('assets/computercraft_cee_addon/') for path in content)
    sounds=objects[prefix+'sounds.json']
    assert len(sounds)==48
    for event in sounds.values():
        assert event['subtitle'] in objects[prefix+'lang/ru_ru.json']
        for clip in event['sounds']:
            f=sf.info(BytesIO(z.read(prefix+'sounds/'+clip.split(':')[1]+'.ogg')))
            assert f.samplerate==48000 and f.channels==1 and f.frames>0
    for digit in range(10):
        def clip(path):
            return sf.read(BytesIO(z.read(prefix+'sounds/'+path+str(digit)+'.ogg')))
        x,rate=clip('office_dtmf')
        fft=np.abs(np.fft.rfft(x[960:4000],rate))
        a,b=divmod(digit-1,3) if digit else (3,1)
        assert abs(fft[600:1000].argmax()+600-[697,770,852,941][a])<3
        assert abs(fft[1130:1510].argmax()+1130-[1209,1336,1477][b])<3
        y,rate=clip('rotary_pulse')
        n=digit or 10
        start=int(rate*(3+.25*n)*.05)
        for pulse in range(n):
            pos=start+int(pulse*rate*.1)
            assert np.abs(y[pos:pos+960]).max()>.09
        assert abs(len(y)/rate-(start/rate+n*.1+.105))<.0002
    print('10 DTMF pairs and 10 rotary pulse sequences verified')
    for folder,suffix,n in [('blockstates/','json',7),('models/item/','json',9),('models/block/','json',19),('ponder/','nbt',2),('sounds/','ogg',48)]:
        assert sum(k.startswith(prefix+folder) and k.endswith('.'+suffix) for k in content)==n
    for folder in ('recipe','loot_table/blocks'):
        assert sum(k.startswith('data/create_telephoning/'+folder+'/') and k.endswith('.json') for k in content)==(9 if folder=='recipe' else 7)
    print(len(classes),'Java 21 classes;',len(objects),'JSON files;',len(sounds),'mono OGG files. OK')
release=Path('releases')/jar.name
release.parent.mkdir(exist_ok=True)
shutil.copyfile(jar,release)
copy=out/jar.name
shutil.copyfile(jar,copy)
assert digest(copy)==digest(jar)
source=out/(name+'-sources.zip')
with zipfile.ZipFile(source,'w',compression=zipfile.ZIP_DEFLATED) as z:
    for folder in ['src','tools','gradle','docs']:
        for path in sorted(Path(folder).rglob('*')):
            if path.is_file() and '__pycache__' not in path.parts:z.write(path,path.as_posix())
    for f in ['README.md','README.ru.md','LICENSE','gradle.properties','gradlew','gradlew.bat','build.gradle','settings.gradle','dependencies.sha256','.gitignore']:
        z.write(f,f)
with zipfile.ZipFile(source) as z:
    assert z.testzip() is None
    assert 'src/main/java/dev/telephoning/Exchange.java' in z.namelist()
    assert not any(p.startswith(('libs/','.work/','run/')) for p in z.namelist())
    print(len(z.namelist()),'source archive entries. OK')
(out/'SHA256SUMS.txt').write_text(''.join(f'{digest(f)}  {f.name}\n' for f in [copy,source,*sorted(out.glob('*press-kit.zip'))]))
print((out/'SHA256SUMS.txt').read_text())
