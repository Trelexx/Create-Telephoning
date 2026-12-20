package dev.telephoning;

import java.util.*;
import com.newclear.ccceaddon.block.CEEServerRackBlock;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import com.newclear.ccceaddon.util.CEERackBus;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** Metadata of the actual CEE slots. The only inventory is CEEServerRackBlockEntity.bays. */
public final class RackState {
    public static final int OFF=0, START=1, READY=2, TRAFFIC=3, FAULT=4;
    private static final String KEY="Telephoning";
    private final Endpoint[] lines=new Endpoint[4];
    private final CompoundTag[] pending=new CompoundTag[4];
    private final int[] panels=new int[4];

    public static RackState of(CEEServerRackBlockEntity rack) {return ((RackAccess)rack).telephoning$state();}
    static Kind kind(ItemStack stack) {return stack.getItem() instanceof RackItem card?card.kind:null;}
    int light(int bay){return panels[bay]&7;}
    int level(int bay){return (panels[bay]>>>3)&15;}
    boolean running(int bay){return (panels[bay]&256)!=0;}
    boolean retro(int bay){return (panels[bay]&128)!=0;}
    Endpoint line(int bay){return lines[bay];}

    private Endpoint bind(CEEServerRackBlockEntity rack,int bay,ServerLevel world) {
        Kind kind=kind(rack.getBay(bay));
        if(kind==null || !rack.isBayIndex(bay)) return null;
        if(lines[bay]==null) {
            var exchange=Exchange.get(world);
            var device=new Endpoint(rack,kind,exchange.book.rackKey(rack.getBlockPos().asLong(),bay),bay);
            if(pending[bay]!=null) { device.load(pending[bay]); pending[bay]=null; }
            lines[bay]=device; exchange.attach(device);
        }
        return lines[bay];
    }
    public static void installed(ServerLevel level,BlockPos pos,BlockHitResult hit,ServerPlayer player) {
        if(!(level.getBlockEntity(pos) instanceof CEEServerRackBlockEntity rack)) return;
        int bay=CEEServerRackBlock.bayAt(rack.getBlockState(),pos,hit.getLocation());
        if (bay<0) return;
        var line=of(rack).bind(rack,bay,level);
        if (line!=null) {line.owner=player.getUUID();line.setChanged();}
    }
    public static boolean interact(Level level,BlockPos pos,BlockHitResult hit,net.minecraft.world.entity.player.Player player) {
        if (player.isSecondaryUseActive() || !player.getMainHandItem().isEmpty() ||
            !(level.getBlockEntity(pos) instanceof CEEServerRackBlockEntity rack)) return false;
        var state=rack.getBlockState();
        int slot=CEEServerRackBlock.bayAt(state,pos,hit.getLocation());
        if(slot<0 || hit.getDirection()!=state.getValue(CEEServerRackBlock.FACING) || kind(rack.getBay(slot))==null) return false;
        if(level instanceof ServerLevel sl && player instanceof ServerPlayer p) Exchange.get(sl).open(p,of(rack).bind(rack,slot,sl));
        return true;
    }
    public static void tick(CEEServerRackBlockEntity rack,ServerLevel level) {
        RackState self=null;
        CEERackBus bus=null;
        for(int i=0;i<rack.usableBays();i++) {
            if(kind(rack.getBay(i))==null) continue;
            if(self==null) {self=of(rack);bus=CEERackBus.of(level,rack.getBlockPos());}
            Endpoint d=self.bind(rack,i,level);
            var hub=rack.hub(i);
            d.tripped=bus!=null && bus.isTripped() && !hub.hasOwnLiveFeed();
            d.busLoad=bus==null?0:(int)Math.round(bus.demandWatts());
            d.supply=hub.hasOwnLiveFeed()?"direct":d.tripped?"tripped":bus!=null && bus.isLive()?"bus":"nosupply";
            double direct=hub.getPowerVoltage();
            double supply=hub.hasOwnLiveFeed()?direct:Math.max(direct,bus==null?0:bus.volts());
            d.volts=(int)Math.clamp(Math.round(supply),0,1000000);
            boolean on=hub.isModuleLive() && d.enabled;
            if(d.powered!=on){
                d.powered=on; d.since=level.getGameTime();
                Exchange.get(level).net.dirty=true;
            }
        }
    }
    void panel(Endpoint d,int light) {
        int value=light | (d.enabled?d.soundLevel:0)<<3 | (d.retro?128:0) | (d.powered?256:0);
        if(panels[d.bay]==value) return;
        panels[d.bay]=value; d.sync();
    }
    public void changing(CEEServerRackBlockEntity rack,int bay) {
        if (bay<0 || bay>=4) return;
        if (rack.getLevel() instanceof ServerLevel world && kind(rack.getBay(bay))!=null) {
            var x=Exchange.get(world);
            x.destroy(x.book.rackKey(rack.getBlockPos().asLong(),bay),kind(rack.getBay(bay)));
        }
        lines[bay]=null; pending[bay]=null; panels[bay]=0;
    }
    public void detach(CEEServerRackBlockEntity rack) {
        if (!(rack.getLevel() instanceof ServerLevel world)) return;
        for (int i=0;i<4;i++) if(lines[i]!=null) {
            Exchange.detach(world,lines[i]);
            pending[i]=new CompoundTag(); lines[i].save(pending[i]); lines[i]=null;
        }
    }
    public static void destroy(Level level,BlockPos pos) {
        if (level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof CEEServerRackBlockEntity rack) {
            of(rack).detach(rack);
            Exchange.get(sl).book.forgetRack(pos.asLong());
        }
    }
    public void save(CompoundTag tag) {
        for(int i=0;i<4;i++) {
            if(lines[i]!=null) {var data=new CompoundTag();lines[i].save(data);tag.put(KEY+i,data);}
            else if(pending[i]!=null) tag.put(KEY+i,pending[i].copy());
        }
    }
    public void load(CompoundTag tag) {
        if (tag.contains(KEY+"Lights")) {
            int[] lights=tag.getIntArray(KEY+"Lights");
            if(lights.length==4) System.arraycopy(lights,0,panels,0,4);
            return;
        }
        for(int i=0;i<4;i++) pending[i]=tag.contains(KEY+i)?tag.getCompound(KEY+i).copy():null;
    }
    public void update(CompoundTag tag) {tag.putIntArray(KEY+"Lights",panels.clone());}
}
