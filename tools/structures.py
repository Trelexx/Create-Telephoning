from pathlib import Path
import struct,gzip
def i(x): return struct.pack('>i',x)
def string(s):
    b=s.encode()
    return struct.pack('>H',len(b))+b
def tag(k,n,v):return bytes([k])+string(n)+v
def seq(k,l):return bytes([k])+i(len(l))+b''.join(l)
def ints(n,l):return tag(9,n,seq(3,list(map(i,l))))
def structure(file,size,blocks):
    racks={}
    for pos,b in blocks:
        if b.split(':')[-1] in ('switch','exchange','server','gateway'): racks[pos]=b
    rack='computercraft_cee_addon:cee_server_rack'
    blocks=[(p,rack if p in racks else b) for p,b in blocks]
    def metadata(pos):
        if pos not in racks:return b''
        stack=tag(1,'Slot',bytes([1]))+tag(8,'id',string(racks[pos]))+tag(3,'count',i(1))+bytes(1)
        return tag(10,'nbt',tag(8,'id',string(rack))+tag(9,'Items',seq(10,[stack]))+tag(11,'TelephoningLights',i(4)+i(0)+i(2)+i(0)+i(0))+bytes(1))
    names=list(dict.fromkeys(b for p,b in blocks))
    palette=[tag(8,'Name',string(b))+b'\0' for b in names]
    data=[ints('pos',p)+tag(3,'state',i(names.index(b)))+metadata(p)+b'\0' for p,b in blocks]
    body=tag(3,'DataVersion',i(3955))+ints('size',size)+tag(9,'palette',seq(10,palette))+tag(9,'blocks',seq(10,data))+tag(9,'entities',seq(10,[]))
    f=Path(file);f.parent.mkdir(exist_ok=True,parents=True)
    f.write_bytes(gzip.compress(tag(10,'',body+b'\0'),mtime=0))
def base(w,h):return [((x,0,z),'minecraft:smooth_stone') for x in range(w) for z in range(h)]
structure('src/gametest/resources/data/create_telephoning/structure/bench.nbt',(11,5,9),base(11,9))
for key,layout in [('local',[(1,1,'office'),(3,1,'switch'),(5,1,'exchange'),(5,3,'server'),(3,4,'rotary'),(1,4,'terminal')]),('trunk',[(1,3,'exchange'),(3,3,'gateway'),(5,3,'exchange'),(1,1,'switch'),(5,1,'switch'),(1,5,'server'),(5,5,'server')])]:
    structure('src/main/resources/assets/create_telephoning/ponder/'+key+'.nbt',(7,3,7),base(7,7)+[((x,1,z),'create_telephoning:'+kind) for x,z,kind in layout])
