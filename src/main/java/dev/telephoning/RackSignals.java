package dev.telephoning;

import java.util.*;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.newclear.ccceaddon.registry.CCEESounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;

final class RackSignals {
    private final ServerLevel level;
    private final Map<String,Long> cooldown=new HashMap<>();
    RackSignals(ServerLevel level){this.level=level;}

    void play(Endpoint d,String id,float volume) {
        if(d.soundLevel==0 || !Settings.audible(id) || Settings.RACK.get()==0) return;
        var pos=d.getBlockPos();
        long t=level.getGameTime();
        String key=id+"/"+(pos.getX()>>2)+"/"+(pos.getY()>>3)+"/"+(pos.getZ()>>2);
        if(cooldown.getOrDefault(key,Long.MIN_VALUE)>t) return;
        if(cooldown.size()>256) cooldown.values().removeIf(until->until<t);
        cooldown.put(key,t+switch(id){case "relay","contact" -> 3;case "warning","beep" -> 60;default -> 10;});
        var event=switch(id) {
            case "relay" -> CCEESounds.RELAY.get();
            case "contact" -> CEESoundEvents.CONTACT_CLOSE.get();
            default -> Telephoning.SOUNDS.get("rack_"+id).get();
        };
        level.playSound(null,pos.getX()+.5,pos.getY()+.125+d.bay*.25,pos.getZ()+.5,event,SoundSource.BLOCKS,
            volume*d.soundLevel*.1f*Settings.RACK.get().floatValue(),.98f+level.random.nextFloat()*.04f);
    }

    void signal(Endpoint d,String action,long now) {
        if(d==null || !d.mounted() || !d.powered || d.isRemoved()) return;
        d.trafficUntil=now+14;
        d.calls++;d.lastOperation=action;
        if(d.kind==Kind.EXCHANGE && !action.equals("stream"))
            play(d,d.retro?"mechanical":"relay",.36f);
        if(d.kind==Kind.SWITCH && !action.equals("stream")) play(d,"contact",.19f);
        if(now<d.nextPulse) return;
        d.nextPulse=now+2;
        var hub=d.rack().hub(d.bay);
        String payload="telephoning:"+d.kind.id()+":"+action;
        for(int pin=1;pin<=6;pin++) if(hub.isDataPin(pin)) hub.sendOnPin(pin,payload,hub.hubId());
    }

    void tick(Endpoint d,long now) {
        int light;
        if(d.tripped) light=RackState.FAULT;
        else if(!d.powered) light=d.volts<1?RackState.OFF:d.enabled && d.volts<95?RackState.FAULT:RackState.START;
        else if(now-d.since<12) light=RackState.START;
        else if(!d.online) light=now-d.since<40?RackState.START:RackState.FAULT;
        else light=now<d.trafficUntil?RackState.TRAFFIC:RackState.READY;
        if(d.running!=d.powered) {
            d.running=d.powered;
            play(d,d.running?"startup":"shutdown",.33f);
        }
        if(light==RackState.FAULT && d.light!=light) play(d,"warning",.44f);
        if(light>=RackState.READY && light<=RackState.TRAFFIC && (d.light==RackState.START || d.light==RackState.FAULT))
            play(d,"ready",.30f);
        if(light==RackState.READY && !d.retro && Math.floorMod(now+d.key(),537)==0) play(d,"beep",.16f);
        d.light=light;
        RackState.of(d.rack()).panel(d,light);
    }
}
