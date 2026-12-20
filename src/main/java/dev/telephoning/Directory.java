package dev.telephoning;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

final class Directory extends SavedData {
    record Line(long pbx, String ext) {}
    final Map<Long,String> codes = new HashMap<>();
    final Map<Long,Line> lines = new HashMap<>();
    final Map<String,Long> byCode = new HashMap<>();
    // The first X column of the packed BlockPos range lies beyond Minecraft's world border.
    // Keep old position keys verbatim, but reserve four unique keys per rack.
    private long nextRack=Long.MIN_VALUE;
    private final Map<Long,Long> racks=new HashMap<>();
    long rackKey(long pos,int bay) {
        if (bay<0 || bay>=4) throw new IllegalArgumentException("Invalid rack bay");
        return racks.computeIfAbsent(pos,p->{long id=nextRack;nextRack+=4;setDirty();return id;})+bay;
    }
    void forgetRack(long pos) {
        var id=racks.remove(pos);
        if(id!=null) {
            for(int i=0;i<4;i++) if(codes.containsKey(id+i)) remove(id+i,Kind.EXCHANGE);
            setDirty();
        }
    }
    static Directory get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(Directory::new,Directory::load),Telephoning.ID);
    }
    static Directory load(CompoundTag t, HolderLookup.Provider r) {
        var book = new Directory();
        if (t.contains("nextRack")) book.nextRack=t.getLong("nextRack");
        var addresses=t.getLongArray("racks");
        for(int i=1;i<addresses.length;i+=2) book.racks.put(addresses[i-1],addresses[i]);
        for (Tag tag:t.getList("pbx",10)) {
            var a=(CompoundTag)tag;
            book.codes.put(a.getLong("id"),a.getString("code"));
        }
        for (Tag tag:t.getList("numbers",10)) {
            var a=(CompoundTag)tag;
            book.lines.put(a.getLong("id"),new Line(a.getLong("station"),a.getString("ext")));
        }
        book.index();
        return book;
    }
    @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        ListTag stations=new ListTag(), numbers=new ListTag();
        t.putLong("nextRack",nextRack);
        long[] addresses=new long[2*racks.size()]; int i=0;
        for(var e:racks.entrySet()){addresses[i++]=e.getKey(); addresses[i++]=e.getValue();}
        t.putLongArray("racks",addresses);
        codes.forEach((key,code)->{
            var node=new CompoundTag(); node.putLong("id",key); node.putString("code",code); stations.add(node);
        });
        lines.forEach((key,line)->{
            var node=new CompoundTag(); node.putLong("id",key); node.putLong("station",line.pbx);
            node.putString("ext",line.ext); numbers.add(node);
        });
        t.put("pbx",stations); t.put("numbers",numbers);
        return t;
    }
    String number(long phone) {
        Line line=lines.get(phone);
        if (line==null || !codes.containsKey(line.pbx)) return "";
        return Settings.plan().full(codes.get(line.pbx),line.ext);
    }
    void index() {
        byCode.clear();
        codes.forEach((id,code)->byCode.put(code,id));
    }
    void changed() { index(); setDirty(); }
    void remove(long key,Kind kind) {
        if (kind==Kind.EXCHANGE) {
            codes.remove(key);
            lines.values().removeIf(l->l.pbx==key);
        } else if (kind.phone()) lines.remove(key);
        changed();
    }
    boolean changeCode(long key,String code) {
        if (!Settings.plan().valid(code,Settings.CODE.get()) || codes.containsValue(code)) return false;
        codes.put(key,code); changed(); return true;
    }
    String assign(long key,long pbx,String wanted) {
        if (!codes.containsKey(pbx)) return "offline";
        Set<String> used=new HashSet<>();
        lines.forEach((id,line)->{if (line.pbx==pbx && id!=key) used.add(line.ext);});
        if (used.size()>=Settings.MAX.get()) return "full";
        int width=Settings.EXT.get();
        if (wanted==null) wanted=Numbers.free(used,width,101);
        if (!Settings.plan().valid(wanted,width)) return "invalid";
        if (used.contains(wanted)) return "taken";
        lines.put(key,new Line(pbx,wanted)); setDirty();
        return "saved";
    }
    void discover(Topology graph, Map<Long,Endpoint> devices) {
        var plan=Settings.plan();
        var used=new HashSet<>(codes.values());
        for (var entry:devices.entrySet()) {
            if (entry.getValue().kind!=Kind.EXCHANGE) continue;
            var old=codes.getOrDefault(entry.getKey(),"");
            if (plan.valid(old,plan.codeDigits())) continue;
            var free=Numbers.free(used,plan.codeDigits(),400);
            if (!free.isEmpty()) {codes.put(entry.getKey(),free); used.add(free); changed();}
        }
        for (var id:new TreeSet<>(graph.station.keySet())) {
            var be=devices.get(id);
            if (be==null || !be.kind.phone()) continue;
            long station=graph.station.get(id);
            if (!graph.host.containsKey(station)) continue;
            var line=lines.get(id);
            if (line!=null && line.pbx==station && plan.valid(line.ext,plan.digits())) continue;
            var controller=devices.get(station);
            if (controller.automatic && assign(id,station,null).equals("saved"))
                controller.remember("+ "+number(id));
        }
    }
}
