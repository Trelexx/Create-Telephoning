package dev.telephoning;

import java.util.*;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Server-only storage. Recordings must never appear in block snapshots or update packets. */
final class MailData extends SavedData {
    static final int CAPACITY=5, GREETING=10, MESSAGE=20;
    private static final int MAX_BYTES=256*1024, MAX_WORLD=32*1024*1024;
    private final Map<Long,List<Note>> boxes=new HashMap<>();
    private int bytes;
    static MailData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(MailData::new,MailData::load),Telephoning.ID+"_mail");
    }
    static final class Note {
        final String id,from;
        final UUID owner;
        final byte[] audio;
        final int seconds;
        boolean heard;
        Note(String id,UUID owner,String from,byte[] audio,boolean heard) {
            this.id=id;this.owner=owner;this.from=from;this.audio=audio;this.heard=heard;
            var in=ByteBuffer.wrap(audio);
            int frames=0;
            while(in.hasRemaining()) {
                if(in.remaining()<2) throw new IllegalArgumentException();
                int n=Short.toUnsignedInt(in.getShort());
                if(n>1275 || n>in.remaining() || ++frames>MESSAGE*50) throw new IllegalArgumentException();
                in.position(in.position()+n);
            }
            seconds=(frames+49)/50;
        }
        boolean greeting(){return from.isEmpty();}
    }
    /** Each Opus packet spans 20 ms. Silence between pushes of the talk key is a zero-length packet. */
    static final class Recorder {
        private final ByteArrayOutputStream out=new ByteArrayOutputStream();
        private final int limit;
        private final long start=System.nanoTime();
        private int frames;
        private long first;
        Recorder(int seconds){limit=seconds*50;}
        private void append(byte[] packet) {
            out.write(packet.length>>8); out.write(packet.length); out.writeBytes(packet); frames++;
        }
        void accept(byte[] packet) {
            long now=System.nanoTime();
            if(packet.length<1 || packet.length>1275 || now-start>=limit*20_000_000L ||
                frames>=limit || out.size()+packet.length+2>MAX_BYTES) return;
            if(frames==0) first=now;
            int expected=(int)((now-first)/20_000_000L);
            if(expected>frames+4) {
                while(frames<expected && frames<limit && out.size()+2<=MAX_BYTES) append(new byte[0]);
            }
            if(frames<limit && out.size()+packet.length+2<=MAX_BYTES) append(packet);
        }
        byte[] finish(){return out.toByteArray();}
    }
    List<Note> inbox(Endpoint be) {
        return boxes.getOrDefault(be.key(),List.of()).stream()
            .filter(n->n.owner.equals(be.owner) && !n.greeting()).toList();
    }
    Note find(Endpoint be,String id) {
        return boxes.getOrDefault(be.key(),List.of()).stream()
            .filter(n->n.owner.equals(be.owner) && n.id.equals(id)).findFirst().orElse(null);
    }
    boolean store(Endpoint be,String from,byte[] audio) {
        if(be.owner==null || audio.length==0 || audio.length>MAX_BYTES || bytes+audio.length>MAX_WORLD ||
            (!from.isEmpty() && inbox(be).size()>=CAPACITY)) return false;
        var note=new Note(from.isEmpty()?"greeting":UUID.randomUUID().toString(),be.owner,from,audio,false);
        if(note.greeting()) delete(be,"greeting");
        boxes.computeIfAbsent(be.key(),k->new ArrayList<>()).addFirst(note);
        bytes+=audio.length;setDirty();return true;
    }
    void delete(Endpoint be,String id) {
        var note=find(be,id);
        if(note==null) return;
        var box=boxes.get(be.key());
        box.remove(note);bytes-=note.audio.length;
        if(box.isEmpty()) boxes.remove(be.key());
        setDirty();
    }
    void clear(long key) {
        var box=boxes.remove(key);
        if(box==null)return;
        for(var n:box) bytes-=n.audio.length;
        setDirty();
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
        var list=new ListTag();
        boxes.forEach((key,box)->{
            for(var n:box) {
                var t=new CompoundTag();
                t.putLong("pos",key);t.putUUID("owner",n.owner);t.putString("from",n.from);
                t.putString("id",n.id);t.putBoolean("heard",n.heard);t.putByteArray("opus",n.audio);
                list.add(t);
            }
        });
        tag.put("messages",list);return tag;
    }
    static MailData load(CompoundTag tag,HolderLookup.Provider lookup) {
        var data=new MailData();
        var list=tag.getList("messages",Tag.TAG_COMPOUND);
        for(int i=0;i<list.size();i++) {
            var t=list.getCompound(i);
            byte[] audio=t.getByteArray("opus");
            if(!t.hasUUID("owner") || audio.length==0 || audio.length>MAX_BYTES || data.bytes+audio.length>MAX_WORLD) continue;
            try {
                var note=new Note(t.getString("id"),t.getUUID("owner"),t.getString("from"),audio,t.getBoolean("heard"));
                data.boxes.computeIfAbsent(t.getLong("pos"),k->new ArrayList<>()).add(note);
                data.bytes+=audio.length;
            } catch(IllegalArgumentException corrupt) {
                com.mojang.logging.LogUtils.getLogger().warn("Skipped a damaged voicemail at {}",t.getLong("pos"));
            }
        }
        return data;
    }
}
