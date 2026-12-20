package dev.telephoning;

import java.util.*;

/** One immutable wiring snapshot per dimension. Keys are packed block positions. */
final class Topology {
    final Map<Long,Kind> active;
    final Map<Long,Set<Long>> edges;
    final Map<Long,Long> station = new HashMap<>(), host = new HashMap<>();
    final Map<Long,Set<Long>> trunks = new HashMap<>();
    final Set<Long> linkedGateways=new HashSet<>();
    final Set<Long> conflicts = new HashSet<>();
    final Map<Long,Set<Long>> switches = new HashMap<>();
    private final int limit;
    Topology(Map<Long,Kind> active, Map<Long,Set<Long>> edges, int limit) {
        this.active = Map.copyOf(active);
        this.edges = edges;
        this.limit = limit;
        var gatewayOrigin=new HashMap<Long,Long>();
        for (var entry : active.entrySet()) {
            if (entry.getValue()!=Kind.EXCHANGE) continue;
            long pbx = entry.getKey();
            var local = flood(pbx,Kind.SWITCH);
            var sw = new HashSet<Long>();
            for (var key:local) {
                var kind = active.get(key);
                if (kind == Kind.SWITCH) sw.add(key);
                if (kind == Kind.SERVER) host.merge(pbx,key,Math::min);
                if (kind == Kind.TERMINAL || kind == Kind.SERVER || kind == Kind.SWITCH) bind(key,pbx);
            }
            switches.put(pbx,sw);
            // Phones must be reached through at least one switch, even if a direct cable also exists.
            for (long key : sw)
                for (long end : edges.getOrDefault(key,Set.of()))
                    if (active.containsKey(end) && active.get(end).phone()) bind(end,pbx);
            var peers = new HashSet<Long>();
            for (long key : flood(pbx, Kind.GATEWAY))
                if (active.get(key)==Kind.GATEWAY) {
                    if(host.containsKey(pbx) && gatewayOrigin.putIfAbsent(key,pbx)!=null &&
                            edges.getOrDefault(key,Set.of()).size()>=2) linkedGateways.add(key);
                    for (long end : edges.getOrDefault(key,Set.of()))
                        if (end!=pbx && active.get(end)==Kind.EXCHANGE) peers.add(end);
                }
            trunks.put(pbx,peers);
        }
        conflicts.forEach(station::remove);
    }
    private void bind(long device,long pbx) {
        Long previous = station.putIfAbsent(device,pbx);
        if (previous!=null && previous!=pbx) conflicts.add(device);
    }
    private Set<Long> flood(long start,Kind relay) {
        Set<Long> seen = new HashSet<>();
        seen.add(start);
        var todo = new ArrayDeque<Long>();
        todo.add(start);
        for (int i=0; i<limit && !todo.isEmpty(); i++) {
            for (int n=todo.size(); n>0; n--) {
                for (long end:edges.getOrDefault(todo.remove(), Set.of())) {
                    if (active.containsKey(end) && seen.add(end) && active.get(end)==relay) todo.add(end);
                }
            }
        }
        seen.remove(start);
        return seen;
    }
    // Use the shortest permitted cable path for signalling and front panel activity.
    void trace(long from,long to,Kind relay,Set<Long> result) {
        if (from==to) {result.add(from);return;}
        var back=new HashMap<Long,Long>();
        var todo=new ArrayDeque<Long>();
        back.put(from,from);todo.add(from);
        for(int depth=0;depth<=limit && !todo.isEmpty();depth++) {
            for(int n=todo.size();n>0;n--) {
                long node=todo.remove();
                for(long next:edges.getOrDefault(node,Set.of())) {
                    if(back.containsKey(next)) continue;
                    if(next==to && !(node==from && (active.get(to).phone() || relay==Kind.GATEWAY))) {
                        result.add(to);
                        while(node!=from) {result.add(node);node=back.get(node);}
                        result.add(from);return;
                    }
                    if(active.get(next)==relay) {back.put(next,node);todo.add(next);}
                }
            }
        }
    }
    boolean route(long from, long to) {
        if (!host.containsKey(from) || !host.containsKey(to)) return false;
        return from==to || (trunks.getOrDefault(from,Set.of()).contains(to) && trunks.getOrDefault(to,Set.of()).contains(from));
    }
}
