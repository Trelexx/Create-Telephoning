package dev.telephoning;

import java.util.*;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.newclear.ccceaddon.lua.*;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import com.newclear.ccceaddon.registry.CCEEWireTypes;
import com.newclear.ccceaddon.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;

/** CEE supplies the real edges. Only an enabled relay may transfer traffic between ports. */
final class Wiring {
    final ServerLevel level;
    final Map<Long,Endpoint> devices=new LinkedHashMap<>();
    final Map<Long,CEEServerModule> modules=new HashMap<>();
    final Map<Long,Integer> exported=new HashMap<>();
    final Map<Long,Map<String,Long>> serving=new HashMap<>();
    private long lastCheck=Long.MIN_VALUE;
    Topology graph=new Topology(Map.of(),Map.of(),1);
    private int wires=-1, machines=-1;
    boolean dirty=true;
    final Directory directory;
    Wiring(ServerLevel level) { this.level=level; directory=Directory.get(level); }
    boolean active(Endpoint d) {
        return d.mounted()?d.powered:d.kind.phone() || d.volts>=Settings.VOLTS.get();
    }
    String address(long id) {
        var d=devices.get(id);
        if(d!=null) return d.getBlockPos().toShortString()+(d.mounted()?" #"+(d.bay+1):"");
        var module=modules.get(id);
        if(module==null) return BlockPos.of(id).toShortString();
        return module.getBlockPos().toShortString()+(module.getBlockPos().asLong()!=id?" #"+(module.nodeBase()/32+1):"");
    }

    boolean refresh(long now) {
        int epoch=CEEWireEpoch.wires(level.dimension()), generation=CEEWireEpoch.machines();
        dirty |= wires!=epoch || machines!=generation;
        if (!dirty && (now%4!=0 || now==lastCheck)) return false;
        lastCheck=now;
        var sd=DevicesSavedData.load(level);
        for (var device:devices.values()) {
            if (device.kind.phone() || device.mounted()) continue;
            Power power=sd.getDevice(device.getBlockPos(),Power.class);
            device.volts=power==null?0:(int)Math.round(power.volts);
            dirty |= (device.volts>=Settings.VOLTS.get())!=graph.active.containsKey(device.key());
        }
        for (var entry:modules.entrySet()) {
            var m=entry.getValue();
            if (!level.hasChunkAt(m.getBlockPos()) || !m.isModuleLive() ||
                CEEServerModules.at(level,m.getBlockPos(),CEEComputerHosts.bayOfNode(m.nodeBase()))!=m) dirty=true;
        }
        // Bounded fallback for legacy hooks, newly powered rack bays and intervening chunk changes.
        if (!dirty && now%(CEEWireEpoch.hooked()?100:8)!=0) return false;
        wires=epoch; machines=generation; dirty=false;
        var active=new HashMap<Long,Kind>();
        var edges=new HashMap<Long,Set<Long>>();
        modules.clear();
        for (var d:devices.values()) {
            if (active(d)) active.put(d.key(),d.kind);
            for (int port=2;port<=(d.kind.phone()?2:d.mounted()?7:5);port++)
                scan(d,port+(d.mounted()?d.bay*32:0),active,edges);
        }
        graph=new Topology(active,edges,Settings.HOPS.get());
        return true;
    }
    private void scan(Endpoint origin,int port,Map<Long,Kind> active,Map<Long,Set<Long>> edges) {
        var sd=InfrastructureSavedData.load(level);
        var queue=new ArrayDeque<InWorldNode>();
        var start=new InWorldNode(port,origin.getBlockPos());
        queue.add(start);
        var seen=new HashSet<InWorldNode>(); seen.add(start);
        while (!queue.isEmpty() && seen.size()<512) {
            var node=queue.remove();
            for (var cable:sd.getConnections(node)) {
                var data=sd.getConnectionData(cable);
                if (data==null || !CCEEWireTypes.isDataCable(data.wireType())) continue;
                var far=cable.node1().equals(node)?cable.node2():cable.node1();
                BlockPos pos=far.sourcePos();
                if (!seen.add(far) || !level.hasChunkAt(pos)) continue;
                long key=pos.asLong();
                var entity=level.getBlockEntity(pos);
                boolean rack=entity instanceof CEEServerRackBlockEntity;
                int pin=far.id();
                if(rack) {
                    if(pin<0 || pin>=128) continue;
                    key=directory.rackKey(key,pin/32); pin%=32;
                }
                if(key==origin.key()) continue;
                var other=devices.get(key);
                if (other!=null) {
                    if (pin<2 || pin>(other.kind.phone()?2:other.mounted()?7:5)) continue;
                } else if (CEEServerModules.isModuleBlock(entity)) {
                    if(entity instanceof CEEServerRackBlockEntity r && RackState.kind(r.getBay(far.id()/32))!=null) continue;
                    var m=CEEServerModules.at(level,far);
                    if (m==null || !m.isModuleLive()) continue;
                    if (m instanceof CEEDataHub hub && CEEDataHubs.pinOf(hub,far)>0) active.put(key,Kind.SWITCH);
                    else if (m instanceof CEEComputerHost && far.id()==m.nodeBase()+2) active.put(key,Kind.SERVER);
                    else continue;
                    modules.put(key,m);
                } else {
                    // Passive CEE connectors can extend the very same node.
                    queue.add(far); continue;
                }
                edges.computeIfAbsent(origin.key(),k->new HashSet<>()).add(key);
                edges.computeIfAbsent(key,k->new HashSet<>()).add(origin.key());
            }
        }
    }
    void provision(Directory book) {
        serving.clear();
        for(var host:graph.host.values()) serving.put(host,new HashMap<>());
        book.lines.forEach((id,line)->{
            var host=graph.host.get(line.pbx());
            if (host!=null) serving.get(host).put(book.number(id),id);
        });
        serving.replaceAll((id,rows)->{
            var server=devices.get(id);
            if (server==null) return rows;
            if (!server.subscriberTable.equals(rows)) {
                server.subscriberTable.clear(); server.subscriberTable.putAll(rows); server.setChanged();
            }
            return server.subscriberTable;
        });
    }
    Long resolve(long pbx,String number) {
        return serving.getOrDefault(graph.host.get(pbx),Map.of()).get(number);
    }
    void export(Directory book) {
        graph.host.forEach((pbx,host)->{
            if (!(modules.get(host) instanceof CEEComputerHost computer)) return;
            var sc=computer.getServerComputer();
            if (sc==null || !sc.isOn()) return;
            var rows=new TreeMap<String,String>();
            serving.get(host).forEach((number,id)->{
                if (book.lines.get(id).pbx()==pbx) rows.put(number,BlockPos.of(id).toShortString());
            });
            String path="";
            for (var m:CEEFabric.members(level,modules.get(host))) {
                if (m instanceof CEEMemoryVolume disk && disk.mountPathOn(sc.getID())!=null) {
                    path=disk.mountPathOn(sc.getID()); break;
                }
            }
            int signature=Objects.hash(rows,path,sc.getID(),book.codes.get(pbx));
            if (!Objects.equals(exported.get(pbx),signature) || level.getGameTime()%200==0) {
                sc.queueEvent("telephoning_directory",new Object[]{book.codes.get(pbx),rows,path});
                exported.put(pbx,signature);
            }
        });
    }
}
