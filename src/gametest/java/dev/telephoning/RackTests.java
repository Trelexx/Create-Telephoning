package dev.telephoning;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.*;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.newclear.ccceaddon.registry.*;
import com.newclear.ccceaddon.block.CEEServerRackBlock;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import static dev.telephoning.Kind.*;

@GameTestHolder(Telephoning.ID)
@PrefixGameTestTemplate(false)
public class RackTests {
    static BlockHitResult hit(BlockPos pos,int i){
        return new BlockHitResult(pos.getCenter().add(0,(i+.5)/4-.5,-.5),Direction.NORTH,pos,false);
    }
    @GameTest(template="bench",batch="rack",timeoutTicks=300)
    public static void modules(GameTestHelper h) {
        var world=h.getLevel();
        var sd=InfrastructureSavedData.load(world);
        var ds=DevicesSavedData.load(world);
        var pos=h.absolutePos(new BlockPos(4,1,4));
        var battery=pos.east(2);
        var a=pos.north(2);var b=a.east();
        var x=Exchange.get(world);
        var state=CCEERegistries.CEE_SERVER_RACK_BLOCK.get().defaultBlockState();
        world.setBlockAndUpdate(pos.above(),state);
        world.setBlockAndUpdate(pos,state.setValue(CEEServerRackBlock.CAP,false));
        world.setBlockAndUpdate(battery,CEEBlocks.CREATIVE_BATTERY.get().defaultBlockState());
        world.setBlockAndUpdate(a,Telephoning.BLOCKS.get(OFFICE).get().defaultBlockState());
        world.setBlockAndUpdate(b,Telephoning.BLOCKS.get(ROTARY).get().defaultBlockState());
        var rack=(CEEServerRackBlockEntity)world.getBlockEntity(pos);
        var slots=RackState.of(rack);
        var kinds=new Kind[]{EXCHANGE,SWITCH,SERVER,GATEWAY};
        var p=new FakePlayer(world,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Installer"));
        var q=new FakePlayer(world,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Callee"));
        p.setPos(a.getCenter());q.setPos(b.getCenter());
        for(int i=0;i<4;i++) {
            var stack=new ItemStack(Telephoning.ITEMS.get(kinds[i]).get());
            p.setItemInHand(InteractionHand.MAIN_HAND,stack);
            world.getBlockState(pos).useItemOn(stack,world,p,InteractionHand.MAIN_HAND,hit(pos,i));
            h.assertTrue(stack.isEmpty() && RackState.kind(rack.getBay(i))==kinds[i],"insert bay "+i);
            h.assertTrue(p.getUUID().equals(slots.line(i).owner),"module owner");
        }
        world.getBlockState(pos).useWithoutItem(world,p,hit(pos,0));
        h.assertTrue(x.token(p)>0,"no GUI");
        x.command(p,new Packets.Command(x.token(p),"retro",""));
        h.assertTrue(slots.line(0).retro,"front panel mode");
        var top=(CEEServerRackBlockEntity)world.getBlockEntity(pos.above());
        top.setBay(0,new ItemStack(CCEERegistries.CEE_POWER_MODULE_BLOCK.get()));
        CEEServerRackBlock.refreshNodes(world,pos.above());
        h.runAtTickTime(10,()->{
            ds.getDevice(battery,CreativeBatteryDevice.class).voltage=120;
            top.psu(0).setSwitchOn(true);
            for(int port=0;port<2;port++)
                sd.connect(new InWorldNode(1-port,battery),new InWorldNode(port,pos.above()),CEEWireTypes.COPPER.get());
            for(int[] pair:new int[][]{{2,34},{3,66},{4,98}})
                sd.connect(new InWorldNode(pair[0],pos),new InWorldNode(pair[1],pos),CCEEWireTypes.PERIPHERAL_CABLE.get());
            sd.connect(new InWorldNode(36,pos),new InWorldNode(2,a),CCEEWireTypes.PERIPHERAL_CABLE.get());
            sd.connect(new InWorldNode(37,pos),new InWorldNode(2,b),CCEEWireTypes.PERIPHERAL_CABLE.get());
        });
        h.runAtTickTime(65,()->{
            world.getBlockState(pos).useWithoutItem(world,q,hit(pos,0));
            x.command(q,new Packets.Command(x.token(q),"enable",""));
            h.assertTrue(slots.line(0).enabled,"non-owner changed module");
            x.command(p,new Packets.Command(x.token(p),"enable",""));
            h.assertTrue(!slots.line(0).enabled && !slots.line(1).online,"standby");
            x.command(p,new Packets.Command(x.token(p),"enable",""));
            h.assertTrue(slots.line(0).enabled,"reactivation");
        });
        h.runAtTickTime(90,()->{
            h.assertTrue(rack.hub(0).isModuleLive() && slots.line(0).online,"V="+rack.hub(0).getPowerVoltage()+" edges="+x.net.graph.edges+" active="+x.net.graph.active);
            h.assertTrue(rack.hub(0).isDataPin(1) && rack.hub(0).isDataPin(2),"CEE data pin detection");
            h.assertTrue(slots.light(0)==RackState.READY && slots.light(3)==RackState.FAULT,"lights "+slots.light(0)+" "+slots.light(3));
            h.assertTrue(rack.saveWithFullMetadata(world.registryAccess()).getCompound("Telephoning0").getBoolean("retro"),"mode saved");
            h.assertTrue(slots.line(2).subscriberTable.containsKey(x.book.number(b.asLong())),"server database");
            var copy=(CEEServerRackBlockEntity)BlockEntity.loadStatic(pos,rack.getBlockState(),rack.saveWithFullMetadata(world.registryAccess()),world.registryAccess());
            for(int i=0;i<4;i++) h.assertTrue(RackState.kind(copy.getBay(i))==kinds[i],"rack persistence");
            x.open(p,x.net.devices.get(a.asLong()));x.open(q,x.net.devices.get(b.asLong()));
            for(char d:x.book.number(b.asLong()).replace("-","").toCharArray())
                x.command(p,new Packets.Command(x.token(p),"digit",String.valueOf(d)));
        });
        h.runAtTickTime(94,()->{
            x.command(p,new Packets.Command(x.token(p),"up",""));
            h.assertTrue(x.net.devices.get(b.asLong()).ringing,"rack routing");
            x.command(q,new Packets.Command(x.token(q),"up",""));
            h.assertTrue(x.net.devices.get(b.asLong()).lifted,"pickup");
        });
        h.runAtTickTime(98,()->{
            for(int i=0;i<3;i++) h.assertTrue(slots.light(i)==RackState.TRAFFIC,"activity "+i);
        });
        h.runAtTickTime(100,()->ds.getDevice(battery,CreativeBatteryDevice.class).voltage=0);
        var remote=pos.west(2);
        var phone=remote.north(2);
        h.runAtTickTime(145,()->{
            h.assertTrue(!slots.line(0).online && !x.net.devices.get(b.asLong()).lifted,"power cut");
            world.setBlockAndUpdate(remote,state);
            world.setBlockAndUpdate(phone,Telephoning.BLOCKS.get(OFFICE).get().defaultBlockState());
            for(int i=0;i<3;i++){
                var stack=new ItemStack(Telephoning.ITEMS.get(kinds[i]).get());
                p.setItemInHand(InteractionHand.MAIN_HAND,stack);
                world.getBlockState(remote).useItemOn(stack,world,p,InteractionHand.MAIN_HAND,hit(remote,i));
            }
        });
        h.runAtTickTime(159,()->{
            ds.getDevice(battery,CreativeBatteryDevice.class).voltage=120;
            top.psu(0).setSwitchOn(true);
            for(int i=0;i<3;i++)for(int j=0;j<2;j++)
                sd.connect(new InWorldNode(1-j,battery),new InWorldNode(i*32+j,remote),CEEWireTypes.COPPER.get());
            for(int[] pair:new int[][]{{2,34},{3,66}})
                sd.connect(new InWorldNode(pair[0],remote),new InWorldNode(pair[1],remote),CCEEWireTypes.PERIPHERAL_CABLE.get());
            sd.connect(new InWorldNode(99,pos),new InWorldNode(4,remote),CCEEWireTypes.PERIPHERAL_CABLE.get());
            sd.connect(new InWorldNode(36,remote),new InWorldNode(2,phone),CCEEWireTypes.PERIPHERAL_CABLE.get());
        });
        h.runAtTickTime(230,()->{
            h.assertTrue(slots.line(3).online && x.net.devices.get(phone.asLong()).online,"rack trunk powered");
            x.open(p,x.net.devices.get(a.asLong()));x.open(q,x.net.devices.get(phone.asLong()));
            for(char d:x.book.number(phone.asLong()).replace("-","").toCharArray())
                x.command(p,new Packets.Command(x.token(p),"digit",String.valueOf(d)));
        });
        h.runAtTickTime(235,()->{
            x.command(p,new Packets.Command(x.token(p),"up",""));
            h.assertTrue(x.net.devices.get(phone.asLong()).ringing,"rack to rack gateway");
            x.command(q,new Packets.Command(x.token(q),"up",""));
        });
        h.runAtTickTime(241,()->{
            h.assertTrue(slots.light(3)==RackState.TRAFFIC && x.net.devices.get(phone.asLong()).lifted,"gateway traffic");
            p.setShiftKeyDown(true);
            world.getBlockState(pos).useWithoutItem(world,p,hit(pos,1));
            h.assertTrue(rack.isBayEmpty(1) && slots.line(1)==null,"native removal");
        });
        h.runAtTickTime(245,()->{
            h.assertTrue(!x.net.devices.get(phone.asLong()).lifted,"extraction did not stop call");
            h.succeed();
        });
    }
}
