package dev.telephoning;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.*;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.newclear.ccceaddon.registry.CCEEWireTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.*;
import static dev.telephoning.Kind.*;

@GameTestHolder(Telephoning.ID)
@PrefixGameTestTemplate(false)
public class LineTests {
    @GameTest(template="bench", timeoutTicks=1100)
    public static void circuit(GameTestHelper h) {
        var world=h.getLevel();
        var sd=InfrastructureSavedData.load(world);
        var ds=DevicesSavedData.load(world);
        var type=new Kind[]{EXCHANGE,SWITCH,SERVER,OFFICE,ROTARY,GATEWAY,EXCHANGE,SWITCH,SERVER,TERMINAL};
        var a=new BlockPos[type.length];
        var battery=h.absolutePos(new BlockPos(4,1,4));
        world.setBlockAndUpdate(battery,CEEBlocks.CREATIVE_BATTERY.get().defaultBlockState());
        for(int i=0;i<a.length;i++) {
            a[i]=h.absolutePos(new BlockPos(1+i%5*2,1,1+i/5*5));
            world.setBlockAndUpdate(a[i],Telephoning.BLOCKS.get(type[i]).get().defaultBlockState());
        }
        var x=Exchange.get(world);
        var left=a[3].asLong(); var right=a[4].asLong();
        int[][] links={{0,2,1,2},{0,3,2,2},{1,3,3,2},{4,2,7,3},{0,4,5,2},{5,3,6,2},{6,3,7,2},{6,4,8,2},{1,4,9,2}};
        h.runAtTickTime(10,()->{
            var b=ds.getDevice(battery,CreativeBatteryDevice.class);
            h.assertTrue(b!=null,"CEE battery unavailable");
            b.voltage=120;
            for(int i=0;i<a.length;i++) if(!type[i].phone())
                for(int port=0;port<2;port++) sd.connect(new InWorldNode(port,battery),new InWorldNode(port,a[i]),CEEWireTypes.COPPER.get());
            for(var link:links) sd.connect(new InWorldNode(link[1],a[link[0]]),new InWorldNode(link[3],a[link[2]]),CCEEWireTypes.PERIPHERAL_CABLE.get());
        });
        var trunk=new InWorldNodeConnection(new InWorldNode(3,a[5]),new InWorldNode(2,a[6]));
        h.runAtTickTime(60,()->{
            h.assertTrue(x.net.devices.get(left).online && x.net.devices.get(right).online,
              "Line offline. V="+x.net.devices.get(a[0].asLong()).volts+" active="+x.net.graph.active+" edges="+x.net.graph.edges);
            h.assertTrue(x.net.graph.route(a[0].asLong(),a[6].asLong()),"no trunk");
            var snapshot=x.book.save(new CompoundTag(),world.registryAccess());
            var copy=Directory.load(snapshot,world.registryAccess());
            h.assertTrue(copy.number(left).equals(x.book.number(left)) && !copy.number(left).equals(copy.number(right)),"number persistence");
            var p=new net.neoforged.neoforge.common.util.FakePlayer(world,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Caller"));
            var q=new net.neoforged.neoforge.common.util.FakePlayer(world,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Receiver"));
            p.setPos(a[3].getCenter()); q.setPos(a[4].getCenter());
            x.open(p,x.net.devices.get(left)); x.open(q,x.net.devices.get(right));
            for(char d:x.book.number(right).replace("-","").toCharArray())
                x.command(p,new Packets.Command(x.token(p),"digit",String.valueOf(d)));
            h.runAtTickTime(64,()->{
                x.command(p,new Packets.Command(x.token(p),"up",""));
                h.assertTrue(x.net.devices.get(right).ringing,"No ringing");
                x.command(q,new Packets.Command(x.token(q),"up",""));
                h.assertTrue(x.net.devices.get(right).lifted && x.net.devices.get(left).lifted,"Call not answered");
                sd.removeConnectionNoDrops(trunk);
            });
        });
        h.runAtTickTime(80,()->{
            h.assertTrue(!x.net.devices.get(left).lifted && !x.net.graph.route(a[0].asLong(),a[6].asLong()),"Trunk cut didn't end call");
            ds.getDevice(battery,CreativeBatteryDevice.class).voltage=0;
        });
        h.runAtTickTime(110,()->{
            h.assertTrue(!x.net.devices.get(left).online,"Power loss ignored");
            ds.getDevice(battery,CreativeBatteryDevice.class).voltage=120;
            sd.connect(trunk.node1(),trunk.node2(),CCEEWireTypes.LARGE_PERIPHERAL_CABLE.get());
        });
        h.runAtTickTime(150,()->{
            h.assertTrue(x.net.devices.get(left).online && x.net.graph.route(a[0].asLong(),a[6].asLong()),"Recovery failed");
            var computer=com.newclear.ccceaddon.registry.CCEERegistries.CEE_COMPUTER_BLOCK.get();
            world.setBlockAndUpdate(a[2],computer.defaultBlockState());
        });
        h.runAtTickTime(160,()->{
            for(int port=0;port<2;port++) sd.connect(new InWorldNode(1-port,battery),new InWorldNode(port,a[2]),CEEWireTypes.COPPER.get());
            sd.connect(new InWorldNode(3,a[0]),new InWorldNode(2,a[2]),CCEEWireTypes.LARGE_PERIPHERAL_CABLE.get());
        });
        h.runAtTickTime(220,()->{
            var computer=(com.newclear.ccceaddon.block.entity.CEEComputerBlockEntity)world.getBlockEntity(a[2]);
            h.assertTrue(computer.isGatePowered(),"CEE computer supply "+computer.getPowerVoltage());
            if (!computer.isModuleLive()) computer.pressPowerSwitch();
        });
        h.runAtTickTime(750,()->{
            var computer=(com.newclear.ccceaddon.block.entity.CEEComputerBlockEntity)world.getBlockEntity(a[2]);
            h.assertTrue(x.net.modules.containsKey(a[2].asLong()) && x.net.devices.get(left).online,"CEE host failure. powered="+computer.isGatePowered()+" live="+computer.isModuleLive()+" DATA="+sd.getConnections(new InWorldNode(2,a[2]))+" host="+x.net.graph.host.get(a[0].asLong())+" left="+left+" active="+x.net.graph.active+" pos="+a[2].asLong());
            var admin=new net.neoforged.neoforge.common.util.FakePlayer(world,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Admin"));
            admin.setPos(a[9].getCenter()); x.open(admin,x.net.devices.get(a[9].asLong()));
            String old=x.book.number(left);
            x.command(admin,new Packets.Command(x.token(admin),"assign",left+":201"));
            h.assertTrue(x.book.number(left).equals(old),"Unauthorized edit");
            x.net.devices.get(a[0].asLong()).owner=admin.getUUID();
            x.command(admin,new Packets.Command(x.token(admin),"assign",left+":201"));
            h.assertTrue(x.book.number(left).endsWith("-201"),"Terminal edit failed");
            x.command(admin,new Packets.Command(x.token(admin),"assign",right+":202"));
            h.assertTrue(!x.book.number(right).endsWith("-202"),"Cross-station edit");
            var rotary=new net.neoforged.neoforge.common.util.FakePlayer(world,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Rotary"));
            rotary.setPos(a[4].getCenter()); x.open(rotary,x.net.devices.get(right));
            String destination=x.book.number(left).replace("-","");
            for(int i=0;i<destination.length();i++) {
                String digit=destination.substring(i,i+1);
                h.runAtTickTime(755+i*29,()->x.command(rotary,new Packets.Command(x.token(rotary),"digit",digit)));
            }
            h.runAtTickTime(976,()->{
                h.assertTrue(x.net.devices.get(left).ringing,"Rotary dial did not ring");
                Exchange.disconnect(rotary.getUUID());
                h.assertTrue(!x.net.devices.get(left).ringing && x.net.devices.get(left).missed==1,"Missed call or logout handling");
                h.succeed();
            });
        });
    }

    @GameTest(template="bench")
    public static void mailbox(GameTestHelper h) {
        var world=h.getLevel();
        var pos=h.absolutePos(new BlockPos(2,1,2));
        world.setBlockAndUpdate(pos,Telephoning.BLOCKS.get(OFFICE).get().defaultBlockState());
        var line=((LineEntity)world.getBlockEntity(pos)).line;
        var owner=java.util.UUID.randomUUID();
        line.owner=owner;line.answerDelay=10;
        var data=new MailData();
        var recorder=new MailData.Recorder(20);
        for(int i=0;i<1200;i++) recorder.accept(new byte[]{1,2,3});
        var bytes=recorder.finish();
        h.assertTrue(data.store(line,"",new byte[]{0,1,1}),"Greeting");
        for(int i=0;i<MailData.CAPACITY;i++)
            h.assertTrue(data.store(line,"400-10"+i,bytes),"Mailbox space");
        h.assertTrue(!data.store(line,"400-110",bytes),"Overflow");
        var restored=MailData.load(data.save(new CompoundTag(),world.registryAccess()),world.registryAccess());
        var latest=restored.inbox(line).getFirst();
        h.assertTrue(latest.from.equals("400-104") && latest.seconds==20 && !latest.heard,"Retention order");
        var tag=new CompoundTag();line.save(tag);
        h.assertTrue(!tag.contains("messages") && !tag.contains("opus"),"Leaked audio");
        line.owner=java.util.UUID.randomUUID();
        restored.delete(line,latest.id);
        h.assertTrue(restored.inbox(line).isEmpty() && restored.find(line,"greeting")==null,"Second owner");
        line.load(tag);
        h.assertTrue(line.answerDelay==10 && restored.find(line,latest.id)!=null,"Ownership persistence");
        restored.clear(line.key());
        h.assertTrue(restored.inbox(line).isEmpty() && restored.find(line,"greeting")==null,"Removal");
        h.succeed();
    }

    @GameTest(template="bench")
    public static void rules(GameTestHelper h) {
        var plan=new Numbers(2,4,".");
        h.assertTrue(plan.resolve("40","0021").equals("40.0021") &&
            plan.resolve("40","410021").equals("41.0021") && plan.resolve("40","41.0021").equals("41.0021") &&
            plan.resolve("40","41.00a1").isEmpty(),"Dial plan");
        h.assertTrue(Numbers.free(java.util.Set.of("101","102"),3,101).equals("103"),"Number allocation");
        var active=java.util.Map.of(1L,EXCHANGE,2L,SWITCH,3L,SWITCH,4L,OFFICE,5L,SERVER,6L,EXCHANGE,7L,ROTARY,8L,SWITCH);
        var edges=new java.util.HashMap<Long,java.util.Set<Long>>();
        for (long[] pair:new long[][]{{1,2},{2,3},{2,8},{8,3},{3,4},{1,5},{1,7},{1,6}}) {
            edges.computeIfAbsent(pair[0],k->new java.util.HashSet<>()).add(pair[1]);
            edges.computeIfAbsent(pair[1],k->new java.util.HashSet<>()).add(pair[0]);
        }
        var graph=new Topology(active,edges,8);
        h.assertTrue(graph.station.get(4L)==1L && !graph.station.containsKey(7L) && !graph.route(1,6),"Bypass or loop");
        edges.get(6L).add(3L);edges.get(3L).add(6L);
        graph=new Topology(active,edges,8);
        h.assertTrue(graph.conflicts.contains(4L) && !graph.station.containsKey(4L),"Conflicting exchanges");
        h.succeed();
    }
}
