package dev.telephoning;

import java.util.*;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.newclear.ccceaddon.block.CEEServerRackBlock;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import com.newclear.ccceaddon.registry.CCEESounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=Telephoning.ID,value=Dist.CLIENT)
public final class RackAudio {
    private record Key(BlockPos base,boolean fan) {}
    private record Source(CEEServerRackBlockEntity rack,double distance) {}
    private static final Map<Key,Loop> playing=new HashMap<>();
    private static int frame;

    private static int gain(CEEServerRackBlockEntity rack) {
        var state=RackState.of(rack);
        int max=0;
        for(int i=0;i<rack.usableBays();i++) if(state.running(i)) max=Math.max(max,state.level(i));
        return max;
    }
    @SubscribeEvent public static void update(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null) {
            playing.values().forEach(Loop::finish);playing.clear();return;
        }
        if(mc.isPaused() || ++frame%8!=0 || !Settings.SPEC.isLoaded()) return;
        var seen=new HashMap<BlockPos,Source>();
        var here=mc.player.chunkPosition();
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++){
            var chunk=mc.level.getChunkSource().getChunkNow(here.x+i,here.z+j);
            if(chunk==null) continue;
            for(var entity:chunk.getBlockEntities().values()) if(entity instanceof CEEServerRackBlockEntity rack) {
                var pos=rack.getBlockPos();
                double distance=pos.distToCenterSqr(mc.player.position());
                if(distance>144 || gain(rack)==0) continue;
                seen.merge(CEEServerRackBlock.columnBase(mc.level,pos),new Source(rack,distance),
                    (a,b)->a.distance<=b.distance?a:b);
            }
        }
        var keep=new HashSet<Key>();
        var sounds=mc.getSoundManager();
        seen.entrySet().stream().sorted(Comparator.comparingDouble(e->e.getValue().distance)).limit(2).forEach(entry->{
            for(boolean fan:new boolean[]{false,true}){
                if(!Settings.audible(fan?"fan":"hum") || Settings.RACK.get()==0) continue;
                var key=new Key(entry.getKey(),fan);
                var rack=entry.getValue().rack;
                keep.add(key);
                var loop=playing.get(key);
                if(loop==null || loop.isStopped() || !sounds.isActive(loop) || loop.rack!=rack) {
                    if(loop!=null) loop.finish();
                    loop=new Loop(rack,fan);playing.put(key,loop);sounds.play(loop);
                }
                loop.balance=seen.size()>1?.67f:1;
            }
        });
        playing.entrySet().removeIf(entry->{
            if(keep.contains(entry.getKey())) return false;
            entry.getValue().finish();return true;
        });
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        final CEEServerRackBlockEntity rack;
        final boolean fan;
        float balance=1;
        Loop(CEEServerRackBlockEntity rack,boolean fan) {
            super(fan?CCEESounds.FAN.get():CEESoundEvents.HUM.get(),SoundSource.BLOCKS,RandomSource.create());
            this.rack=rack;this.fan=fan;
            var center=rack.getBlockPos().getCenter();x=center.x;y=center.y;z=center.z;
            looping=true;delay=0;volume=.001f;attenuation=SoundInstance.Attenuation.NONE;
            pitch=fan?.89f:1f;
        }
        void finish(){stop();}
        @Override public void tick(){
            var mc=Minecraft.getInstance();
            int amount=gain(rack);
            if(mc.level==null || mc.player==null || mc.level!=rack.getLevel() || rack.isRemoved() || amount==0 ||
               !Settings.SPEC.isLoaded() || !Settings.audible(fan?"fan":"hum")) {stop();return;}
            double falloff=Math.max(0,1-mc.gameRenderer.getMainCamera().getPosition().distanceTo(rack.getBlockPos().getCenter())/12);
            float target=(float)((fan?.24:.13)*amount*.1*Settings.RACK.get()*balance*falloff*falloff);
            volume+=.22f*(target-volume);
        }
    }
}
