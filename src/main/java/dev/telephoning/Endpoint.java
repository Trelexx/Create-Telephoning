package dev.telephoning;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;

/** Per-device state, owned either by a normal block or by an actual CEE bay. */
final class Endpoint {
    final BlockEntity holder;
    final int bay;
    private final long address;
    boolean enabled=true, retro, powered;
    boolean running;
    long trafficUntil, nextPulse, since;
    int light, calls, soundLevel=8;
    String lastOperation="",supply="nosupply";
    int busLoad;
    boolean tripped;
    Endpoint(BlockEntity holder,Kind kind,long address,int bay) {
        this.holder=holder; this.kind=kind; this.bay=bay; this.address=address;
    }
    boolean mounted() {return bay>=0;}
    CEEServerRackBlockEntity rack() {return (CEEServerRackBlockEntity)holder;}
    boolean isRemoved() {return holder.isRemoved() || mounted() && RackState.kind(rack().getBay(bay))!=kind;}
    BlockPos getBlockPos(){return holder.getBlockPos();}
    long key(){return address;}
    void setChanged(){holder.setChanged();}
    void sync(){
        var level=holder.getLevel();
        if (level!=null && !holder.isRemoved()) level.sendBlockUpdated(getBlockPos(),holder.getBlockState(),holder.getBlockState(),2);
    }
    final Kind kind;
    UUID owner;
    boolean automatic=true, external=true;
    final Set<Long> blocked = new HashSet<>();
    final Deque<String> history=new ArrayDeque<>();
    final Map<String,Long> subscriberTable=new HashMap<>();
    String last="";
    int volume=8, missed, volts, answerDelay;
    boolean lifted, online, ringing;
    long spinStart=-1;
    int spin;
    void visual(boolean up, boolean connected, boolean ring) {
        if (lifted==up && online==connected && ringing==ring) return;
        lifted=up; online=connected; ringing=ring; if (!mounted()) sync();
    }
    void remember(String entry) {
        if (history.size()>=24) history.removeLast();
        history.addFirst(entry);
        setChanged();
    }
    void save(CompoundTag t) {
        t.putBoolean("retro",retro); t.putBoolean("disabled",!enabled); t.putInt("soundLevel",soundLevel);
        if (kind.phone()) t.putInt("answerDelay",answerDelay);
        if (owner!=null) t.putUUID("owner",owner);
        t.putBoolean("manual",!automatic); t.putBoolean("local",!external);
        t.putLongArray("denied",blocked.stream().mapToLong(Long::longValue).toArray());
        t.putString("last",last); t.putInt("volume",volume); t.putInt("missed",missed);
        t.putString("history",String.join("\n",history));
        if (kind==Kind.SERVER) {
            var table=new CompoundTag();
            subscriberTable.forEach(table::putLong);
            t.put("directory",table);
        }
    }
    void load(CompoundTag t) {
        retro=t.getBoolean("retro"); enabled=!t.getBoolean("disabled");
        soundLevel=t.contains("soundLevel")?Math.clamp(t.getInt("soundLevel"),0,10):8;
        answerDelay=switch(t.getInt("answerDelay")) {case 5,10,20 -> t.getInt("answerDelay"); default -> 0;};
        owner=t.hasUUID("owner")?t.getUUID("owner"):null;
        automatic=!t.getBoolean("manual"); external=!t.getBoolean("local");
        blocked.clear(); for (long key:t.getLongArray("denied")) blocked.add(key);
        last=t.getString("last"); missed=t.getInt("missed");
        volume=t.contains("volume")?Math.clamp(t.getInt("volume"),0,10):8;
        history.clear(); if (!t.getString("history").isEmpty()) Collections.addAll(history,t.getString("history").split("\n"));
        if (kind==Kind.SERVER) {
            var table=t.getCompound("directory"); subscriberTable.clear();
            for (var key:table.getAllKeys()) subscriberTable.put(key,table.getLong(key));
        }
    }
}
