package dev.telephoning;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class Exchange {
    private static final Map<ServerLevel,Exchange> WORLDS=new IdentityHashMap<>();
    static Exchange get(ServerLevel level) {return WORLDS.computeIfAbsent(level,Exchange::new);}
    static void tickLevel(ServerLevel level) {var x=WORLDS.get(level); if(x!=null) x.tick();}
    static void detach(ServerLevel level,Endpoint be) {
        var x=WORLDS.get(level);
        if (x==null || !x.net.devices.remove(be.key(),be)) return;
        x.net.dirty=true;
        x.dropDevice(be);
    }
    static void unload(ServerLevel level) {
        var x=WORLDS.remove(level);
        if (x!=null) {
            for (var c:List.copyOf(x.calls)) x.end(c,"offline");
            for (var id:List.copyOf(x.sessions.keySet())) x.close(id,false);
        }
    }
    static void disconnect(UUID player) { for(var x:WORLDS.values()) x.close(player,false); }

    final ServerLevel level;
    final Wiring net;
    final RackSignals signals;
    final Directory book;
    final MailData mail;
    private final Map<UUID,Session> sessions=new HashMap<>();
    private final Set<Call> calls=new LinkedHashSet<>();
    private final Map<Long,Call> occupied=new HashMap<>();
    private final Map<Long,Session> hands=new HashMap<>();
    private int serial;
    private long now;
    private static final class Session {
        final Endpoint be;
        final UUID id;
        final ServerPlayer player;
        final int token;
        String digits="",notice="";
        long messageUntil, dialAt, lockUntil, inputTick;
        int page,inputs;
        String mode="",playing="";
        long since;
        byte[] draft;
        void mode(String state,long tick) {mode=state;since=tick;}
        Session(Endpoint be,ServerPlayer player,int token) {this.be=be; this.player=player; this.id=player.getUUID(); this.token=token;}
        void notice(String text,long tick) {notice=text;messageUntil=tick+60;}
    }
    private static final class Call {
        final Session source;
        final Endpoint from,to;
        final long started;
        final String caller,callee;
        Session destination;
        long answered;
        boolean audio,machine;
        Call(Session source,Endpoint to,long now,Directory book) {
            this.source=source; this.from=source.be; this.to=to; started=now;
            caller=book.number(from.key()); callee=book.number(to.key());
        }
    }
    Exchange(ServerLevel level) {
        this.level=level; signals=new RackSignals(level); net=new Wiring(level); book=Directory.get(level); mail=MailData.get(level); now=level.getGameTime();
    }
    void attach(Endpoint be) {
        var old=net.devices.put(be.key(),be);
        if (old!=null && old!=be) dropDevice(old);
        net.dirty=true;
    }
    void destroy(long key,Kind kind) {
        var be=net.devices.get(key);
        if (be!=null) detach(level,be);
        if(kind.phone()) mail.clear(key);
        book.remove(key,kind); net.dirty=true;
    }
    private void dropDevice(Endpoint be) {
        var call=occupied.get(be.key());
        if (call!=null) end(call,"offline");
        for (var s:List.copyOf(sessions.values())) if(s.be==be) close(s.id,true);
    }
    private boolean near(ServerPlayer player,Endpoint be) {
        return player!=null && player.serverLevel()==level && player.isAlive() && !player.isSpectator()
            && Vec3.atCenterOf(be.getBlockPos()).distanceToSqr(player.position())<=36
            && !be.isRemoved() && net.devices.get(be.key())==be && level.hasChunkAt(be.getBlockPos());
    }
    private boolean online(long key) {
        if (!net.graph.active.containsKey(key)) return false;
        var kind=net.graph.active.get(key);
        if (kind==Kind.EXCHANGE) return net.graph.host.containsKey(key);
        if (kind==Kind.GATEWAY) return net.graph.linkedGateways.contains(key);
        var pbx=net.graph.station.get(key);
        if (pbx==null || !net.graph.host.containsKey(pbx)) return false;
        if (!kind.phone()) return true;
        var l=book.lines.get(key);
        return l!=null && l.pbx()==pbx && !book.number(key).isEmpty();
    }
    private Endpoint station(Endpoint be) {
        if (be.kind==Kind.EXCHANGE) return be;
        return net.devices.get(net.graph.station.get(be.key()));
    }
    private boolean permission(ServerPlayer p,Endpoint station) {
        return station!=null && (p.hasPermissions(2) || p.getUUID().equals(station.owner));
    }
    private boolean allowed(Endpoint a,Endpoint b) {
        if (a==null || b==null || !net.graph.route(a.key(),b.key())) return false;
        return a==b || a.external && b.external && !a.blocked.contains(b.key()) && !b.blocked.contains(a.key());
    }
    private boolean route(Endpoint a,Endpoint b) {
        return online(a.key()) && online(b.key()) && allowed(station(a),station(b));
    }
    private void refresh() {
        now=level.getGameTime();
        if (net.refresh(now)) {
            book.discover(net.graph,net.devices);
            net.provision(book);
            for (var be:net.devices.values()) {
                boolean ready=online(be.key());
                if (be.kind==Kind.EXCHANGE && ready!=be.online) be.remember((ready?"ON ":"OFF ")+now);
                if (!ready && hands.containsKey(be.key())) putDown(hands.get(be.key()));
                be.visual(hands.containsKey(be.key()),ready,ready && be.ringing);
            }
            for (var c:List.copyOf(calls)) if (!route(c.from,c.to)) end(c,"offline");
        }
    }
    private void sound(Endpoint be,String event) {
        String id=event.startsWith("dtmf")?"dtmf":event.startsWith("pulse")?"pulse":event;
        if(!Settings.audible(id) || Settings.PHONE.get()==0) return;
        level.playSound(null,be.getBlockPos(),Telephoning.SOUNDS.get(be.kind.id()+"_"+event).get(),
            SoundSource.BLOCKS,(event.equals("ring")?1.25f:.48f)*Settings.PHONE.get().floatValue(),1);
    }
    private void traffic(Endpoint from,Endpoint to,String event) {
        var path=new LinkedHashSet<Long>();
        var graph=net.graph;
        Long start=graph.station.get(from.key());
        if(start==null) return;
        for(var phone:to==null?List.of(from):List.of(from,to)) {
            var pbx=graph.station.get(phone.key());
            if(pbx==null) continue;
            graph.trace(pbx,phone.key(),Kind.SWITCH,path);
            var server=graph.host.get(pbx);
            if(server!=null && !event.equals("stream")) graph.trace(pbx,server,Kind.SWITCH,path);
            if(!start.equals(pbx)) graph.trace(start,pbx,Kind.GATEWAY,path);
        }
        for(var key:path) signals.signal(net.devices.get(key),event,now);
    }
    private void tick() {
        if (net.devices.isEmpty() && sessions.isEmpty() && calls.isEmpty()) return;
        refresh();
        for(var d:net.devices.values()) if(d.mounted()) signals.tick(d,now);
        if (now%40==0 && !net.modules.isEmpty()) net.export(book);
        for (var s:List.copyOf(sessions.values())) {
            var p=s.player;
            if (!near(p,s.be)) {close(s.id,true);continue;}
            if(!s.mode.isEmpty()) tickMail(s);
            if (s.dialAt>0 && now>=s.dialAt) dial(s);
            if (hands.get(s.be.key())==s && !occupied.containsKey(s.be.key()) && s.mode.isEmpty() && s.digits.isEmpty() && now%60==0)
                sound(s.be,"tone");
            if (now%5==0) send(p,s,false);
        }
        for (var c:List.copyOf(calls)) {
            if (!route(c.from,c.to)) {end(c,"offline"); continue;}
            if (c.destination==null) {
                if(c.machine) {
                    if((now-c.answered)%20==0) traffic(c.from,c.to,"stream");
                    continue;
                }
                int delay=c.to.answerDelay;
                if(delay>0 && c.to.owner!=null && Settings.MAIL.get() && Voice.Service.available(c.source.id)
                    && now-c.started>=Math.min(delay,Settings.RING.get())*20L) pickupMachine(c);
                else if (now-c.started>=Settings.RING.get()*20L) end(c,"missed");
                else if (now>c.started && (now-c.started)%60==0) ring(c);
            } else {
                if((now-c.answered)%20==0) traffic(c.from,c.to,"stream");
                var voice=Voice.Service.current;
                boolean ready=voice!=null && voice.ready(c.source.id) && voice.ready(c.destination.id);
                if (c.audio && !ready) end(c,"novoice");
                else if (ready && !c.audio) {
                    voice.connect(c.source.id,c.destination.id,c.from.volume,c.to.volume,Settings.FILTER.get());
                    c.audio=true;
                }
            }
        }
    }
    int token(ServerPlayer p) {return sessions.get(p.getUUID()).token;}
    void open(ServerPlayer player,Endpoint be) {
        if (!near(player,be)) return;
        disconnect(player.getUUID()); refresh();
        var s=new Session(be,player,++serial);
        sessions.put(s.id,s);
        send(player,s,true);
    }
    private void close(UUID id,boolean notify) {
        var s=sessions.remove(id);
        if (s==null) return;
        if (hands.get(s.be.key())==s) putDown(s);
        if (notify) {
            var p=level.getServer().getPlayerList().getPlayer(id);
            if (p!=null) {
                var view=new Packets.View(); view.session=s.token; view.close=true; Packets.send(p,view);
            }
        }
    }
    private void fail(Session s,String code) {
        s.notice(code,now); s.dialAt=0;
        if (s.be.kind.phone()) sound(s.be,code.equals("busy")?"busy":"error");
    }
    private boolean lift(Session s) {
        if (!online(s.be.key())) {fail(s,"offline");return false;}
        if (hands.get(s.be.key())==s) return true;
        if (occupied.containsKey(s.be.key()) || hands.putIfAbsent(s.be.key(),s)!=null) {fail(s,"busy");return false;}
        s.be.visual(true,true,false);
        sound(s.be,"lift"); return true;
    }
    private void putDown(Session s) {
        clearAudio(s);
        var c=occupied.get(s.be.key());
        if (c!=null && (c.source==s || c.destination==s)) end(c,"ended");
        if (hands.remove(s.be.key(),s)) {
            s.be.visual(false,online(s.be.key()),false); sound(s.be,"down");
        }
        s.digits=""; s.dialAt=0;
    }
    private void dial(Session s) {
        s.dialAt=0;
        var origin=s.be;
        if (occupied.containsKey(origin.key()) || !lift(s)) return;
        var station=station(origin);
        String full=Settings.plan().resolve(book.codes.get(station.key()),s.digits);
        if (full.isEmpty()) { fail(s,"invalid"); return; }
        origin.last=s.digits; origin.setChanged();
        var targetStation=book.byCode.get(full.substring(0,Settings.CODE.get()));
        if (targetStation==null) {fail(s,"unknown");return;}
        if (!allowed(station,net.devices.get(targetStation))) {fail(s,"offline");return;}
        traffic(origin,null,"lookup");
        var dest=net.resolve(targetStation,full);
        if (dest==null) {fail(s,"unknown");return;}
        var target=net.devices.get(dest);
        if (target==null || !route(origin,target)) {fail(s,"offline");return;}
        if (hands.containsKey(dest) || occupied.containsKey(dest) || calls.size()>=Settings.LIMIT.get()) {
            fail(s,"busy");return;
        }
        var c=new Call(s,target,now,book); calls.add(c);
        occupied.put(origin.key(),c); occupied.put(dest,c);
        target.visual(false,true,true);
        station.remember("> "+c.caller+" / "+full);
        if (station!=station(target)) station(target).remember("< "+c.caller+" / "+full);
        s.digits=""; ring(c);
    }
    private void ring(Call c) {traffic(c.from,c.to,"ring"); sound(c.to,"ring"); sound(c.from,"back");}
    private void answer(Session s,Call c) {
        if (c.machine || s.be!=c.to || c.destination!=null || s.id.equals(c.source.id) || !route(c.from,c.to)) return;
        c.destination=s; c.answered=now;
        hands.put(c.to.key(),s); c.to.visual(true,true,false);
        traffic(c.from,c.to,"connect");
        sound(c.to,"lift"); sound(c.to,"connect"); sound(c.from,"connect");
        var v=Voice.Service.current;
        if (v!=null) {
            v.connect(c.source.id,s.id,c.from.volume,c.to.volume,Settings.FILTER.get());
            c.audio=v.ready(c.source.id) && v.ready(s.id);
        }
    }
    private void end(Call c,String reason) {
        if (!calls.remove(c)) return;
        if(c.machine) clearAudio(c.source);
        traffic(c.from,c.to,"release");
        occupied.remove(c.from.key()); occupied.remove(c.to.key());
        if (c.destination!=null && Voice.Service.current!=null) Voice.Service.current.release(c.source.id,c.destination.id);
        String duration=c.destination==null?"--":((now-c.answered)/20)+" s";
        if (c.destination==null) c.to.missed++;
        c.from.remember("> "+c.callee+"  "+duration);
        c.to.remember((c.destination==null?"! ":"< ")+c.caller+"  "+duration);
        for (var be:List.of(c.from,c.to)) {
            var held=hands.remove(be.key());
            if (held!=null) {held.notice(reason,now); held.digits=""; held.dialAt=0;}
            be.visual(false,online(be.key()),false);
            sound(be,"end");
            var pbx=station(be);
            if (pbx!=null && (be==c.from || station(c.from)!=pbx)) pbx.remember("× "+c.caller+" / "+c.callee+" "+duration);
        }
    }

    void command(ServerPlayer p,Packets.Command cmd) {
        var s=sessions.get(p.getUUID());
        if (s==null || s.player!=p || s.token!=cmd.session() || !near(p,s.be)) return;
        if ("close".equals(cmd.action())) {close(s.id,false);return;}
        if (s.inputTick!=level.getGameTime()) {s.inputTick=level.getGameTime();s.inputs=0;}
        if (++s.inputs>6) return;
        refresh();
        s.messageUntil=0;
        if (s.be.kind.phone()) phone(s,cmd.action(),cmd.value());
        else manage(p,s,cmd.action(),cmd.value());
        send(p,s,false);
    }
    private void phone(Session s,String action,String value) {
        var be=s.be; var call=occupied.get(be.key());
        var owner=hands.get(be.key());
        if (owner!=null && owner!=s) {s.notice("busy",now); return;}
        if (action.equals("read")) {be.missed=0; be.setChanged();return;}
        if (action.equals("volume") && (value.equals("+") || value.equals("-"))) {
            be.volume=Math.clamp(be.volume+(value.equals("+")?1:-1),0,10); be.setChanged();
            var held=hands.get(be.key());
            if (held!=null && Voice.Service.current!=null) Voice.Service.current.volume(held.id,be.volume);
            return;
        }
        if (action.equals("down")) {
            if (call!=null && !call.machine && call.destination==null && call.to==be) end(call,"ended");
            else putDown(s);
            return;
        }
        if (!s.mode.isEmpty() || action.startsWith("mail")) {
            mailCommand(s,call,action,value);return;
        }
        if (call!=null) {
            if (action.equals("up")) answer(s,call);
            return;
        }
        if (now<s.lockUntil) return;
        switch(action) {
            case "digit" -> {
                if (!Settings.plan().valid(value,1) || s.digits.length()>=Settings.CODE.get()+Settings.EXT.get() || !lift(s)) return;
                s.digits+=value;
                if (be.kind==Kind.ROTARY) {
                    int digit=value.charAt(0)-'0';
                    be.spin=digit==0?10:digit; be.spinStart=now; be.sync();
                    s.lockUntil=now+7+2*be.spin;
                    s.dialAt=s.lockUntil+Settings.PAUSE.get(); sound(be,"pulse"+digit);
                } else sound(be,"dtmf"+value);
            }
            case "back" -> {
                if (!s.digits.isEmpty()) s.digits=s.digits.substring(0,s.digits.length()-1);
                if (s.digits.isEmpty()) s.dialAt=0;
            }
            case "again" -> {
                if (be.kind==Kind.OFFICE && !be.last.isEmpty() && lift(s)) {s.digits=be.last; dial(s);}
            }
            case "up" -> {
                if (s.digits.isEmpty()) {
                    if(hands.get(be.key())!=s && lift(s)) sound(be,"tone");
                } else if (be.kind==Kind.OFFICE) dial(s);
            }
        }
    }
    private void pickupMachine(Call call) {
        if(mail.inbox(call.to).size()>=MailData.CAPACITY) {end(call,"boxFull");return;}
        call.machine=true;call.answered=now;
        call.to.visual(false,true,false);
        traffic(call.from,call.to,"connect");
        var s=call.source;
        var greeting=mail.find(call.to,"greeting");
        var voice=Voice.Service.current;
        if(greeting!=null && voice!=null && voice.play(s.id,greeting.audio,s.be.volume)) s.mode("greeting",now);
        else offer(s);
    }
    private void offer(Session s) {
        s.mode("offer",now);sound(s.be,"connect");
    }
    private void clearAudio(Session s) {
        if(s.mode.isEmpty()) return;
        var voice=Voice.Service.current;
        if(voice!=null) {
            if(s.mode.equals("recording")) voice.finish(s.id);
            voice.stopPlayback(s.id);
        }
        s.draft=null;s.playing="";s.mode("",now);
    }
    private void tickMail(Session s) {
        var voice=Voice.Service.current;
        var call=occupied.get(s.be.key());
        if(!Settings.MAIL.get() || voice==null || !voice.ready(s.id) || !online(s.be.key())) {
            putDown(s);s.notice("novoice",now);return;
        }
        long elapsed=now-s.since;
        switch(s.mode) {
            case "greeting" -> {if(!voice.playing(s.id)) {voice.stopPlayback(s.id);offer(s);}}
            case "offer","draft" -> {if(elapsed>=600) putDown(s);}
            case "recording" -> {
                if(elapsed>=20L*(call==null?MailData.GREETING:MailData.MESSAGE)) finishRecording(s,voice);
            }
            case "playing" -> {if(!voice.playing(s.id)) putDown(s);}
        }
    }
    private void finishRecording(Session s,Voice voice) {
        s.draft=voice.finish(s.id);
        s.mode("draft",now);
        if(s.draft.length==0) {putDown(s);s.notice("emptyAudio",now);}
    }
    private void mailCommand(Session s,Call call,String action,String value) {
        var be=s.be;
        if(!Settings.MAIL.get() || !online(be.key())) return;
        boolean leaving=call!=null;
        if(leaving) {
            if(!call.machine || call.source!=s || !route(call.from,call.to)) return;
        } else if(!s.id.equals(be.owner)) {s.notice("private",now);return;}
        var voice=Voice.Service.current;
        if(!s.mode.isEmpty()) {
            if(voice==null || !voice.ready(s.id)) {putDown(s);s.notice("novoice",now);return;}
            if(s.mode.equals("offer") && leaving && action.equals("mailRecord")) {
                if(voice.record(s.id,MailData.MESSAGE)) {
                    s.mode("recording",now);sound(be,"connect");
                } else s.notice("novoice",now);
            }
            if(!action.equals("mailSave") && !action.equals("mailStop")) return;
            if(s.mode.equals("recording")) finishRecording(s,voice);
            if(s.mode.equals("draft") && action.equals("mailSave")) {
                boolean saved=mail.store(leaving?call.to:be,leaving?call.caller:"",s.draft);
                putDown(s);s.notice(saved?(leaving?"sent":"saved"):"boxFull",now);
            }
            return;
        }
        if(leaving || hands.containsKey(be.key())) return;
        if(action.equals("mailDelay")) {
            be.answerDelay=switch(value) {case "5"->5; case "10"->10; case "20"->20;default->0;};
            be.setChanged();return;
        }
        if(action.equals("mailDelete")) {mail.delete(be,value);return;}
        if(!action.equals("mailPlay") && !action.equals("mailGreet")) return;
        if(voice==null || !voice.ready(s.id)) {s.notice("novoice",now);return;}
        if(!lift(s)) return;
        if(action.equals("mailGreet")) {
            if(voice.record(s.id,MailData.GREETING)) {
                s.mode("recording",now);sound(be,"connect");return;
            }
        } else {
            var n=mail.find(be,value);
            if(n!=null && voice.play(s.id,n.audio,be.volume)) {
                s.playing=value;s.mode("playing",now);
                if(!n.heard) {n.heard=true;mail.setDirty();}
                return;
            }
        }
        putDown(s);s.notice("novoice",now);
    }
    private List<Long> subscribers(long pbx) {
        var ids=new TreeSet<Long>();
        book.lines.forEach((id,l)->{if (l.pbx()==pbx) ids.add(id);});
        net.graph.station.forEach((id,key)->{if(key==pbx && net.graph.active.get(id).phone()) ids.add(id);});
        return ids.stream().sorted(Comparator.comparing(book::number)).toList();
    }
    private void manage(ServerPlayer p,Session s,String action,String value) {
        var d=s.be;
        if(d.mounted() && (action.equals("enable") || action.equals("gain") || action.equals("retro"))) {
            if(!permission(p,d)) {fail(s,"denied");return;}
            if(action.equals("enable")) {
                d.enabled=!d.enabled;
                RackState.tick(d.rack(),level);
                refresh();
            } else if(action.equals("retro") && d.kind==Kind.EXCHANGE) d.retro=!d.retro;
            else if(action.equals("gain") && (value.equals("+") || value.equals("-")))
                d.soundLevel=Math.clamp(d.soundLevel+(value.equals("+")?1:-1),0,10);
            else return;
            d.setChanged();signals.tick(d,now);s.notice("saved",now);return;
        }
        var pbx=station(s.be);
        if (pbx==null || !permission(p,pbx) || !net.graph.active.containsKey(s.be.key())
            || (s.be.kind!=Kind.EXCHANGE && s.be.kind!=Kind.TERMINAL)) {fail(s,"denied");return;}
        long key=pbx.key();
        boolean busy=calls.stream().anyMatch(c->station(c.from)==pbx || station(c.to)==pbx);
        switch(action) {
            case "page" -> {s.page=Math.max(0,s.page+(value.equals("+")?1:-1));return;}
            case "auto" -> {pbx.automatic=!pbx.automatic;net.dirty=true;}
            case "external" -> {pbx.external=!pbx.external;net.dirty=true;}
            case "code" -> {
                if (busy) {fail(s,"busy");return;}
                if (!book.changeCode(key,value)) {fail(s,"invalid");return;}
                pbx.remember("# "+value); net.dirty=true;
            }
            case "peer" -> {
                for (long peer:net.graph.trunks.getOrDefault(key,Set.of()))
                    if (value.equals(book.codes.get(peer))) {
                        if (!pbx.blocked.remove(peer)) pbx.blocked.add(peer);
                        net.dirty=true; pbx.remember("↔ "+value);
                    }
            }
            case "assign" -> {
                var parts=value.split(":",2);
                if (parts.length!=2 || !online(key)) {fail(s,"offline");return;}
                long target;
                try {target=Long.parseLong(parts[0]);} catch (NumberFormatException ex) {return;}
                if (!Objects.equals(net.graph.station.get(target),key) || !net.devices.containsKey(target)
                    || !net.devices.get(target).kind.phone() || occupied.containsKey(target)) {fail(s,"offline");return;}
                String result=book.assign(target,key,parts[1]);
                if (!result.equals("saved")) {fail(s,result);return;}
                net.dirty=true; pbx.remember("= "+book.number(target));
            }
            default -> {return;}
        }
        pbx.setChanged(); s.notice("saved",now); refresh();
    }
    private void send(ServerPlayer p,Session s,boolean open) {
        var v=new Packets.View();
        var be=s.be;
        v.open=open; v.session=s.token; v.kind=be.kind; v.online=online(be.key());
        v.state=v.online?"idle":"offline"; v.volts=be.volts;
        if (net.graph.conflicts.contains(be.key())) v.state="conflict";
        v.ports=net.graph.edges.getOrDefault(be.key(),Set.of()).size();
        if (now<s.messageUntil) v.notice=s.notice;
        if (be.kind.phone()) {
            v.number=book.number(be.key()); v.up=hands.get(be.key())==s;
            v.volume=be.volume; v.missed=be.missed; v.dial=s.digits;
            v.voice=Voice.Service.available(s.id);
            var call=occupied.get(be.key());
            if (call!=null) {
                if (call.to==be && call.destination==null && !call.machine) {v.state="incoming";v.peer=call.caller;}
                else if (!v.up) v.state="busy";
                else {
                    v.peer=call.from==be?call.callee:call.caller;
                    v.state=call.destination==null?"outgoing":"connected";
                    if (call.destination!=null) {
                        v.seconds=(int)((now-call.answered)/20); v.voice=call.audio;
                    }
                }
            } else if (v.up) v.state="dialing";
            else if (hands.containsKey(be.key())) v.state="busy";
            v.mailAllowed=Settings.MAIL.get();
            v.owner=s.id.equals(be.owner);
            if(v.owner && v.mailAllowed) {
                v.answerDelay=be.answerDelay;
                v.greeting=mail.find(be,"greeting")!=null;
                for(var n:mail.inbox(be)) {
                    v.inbox.add(n.id+"|"+(n.heard?"  ":"* ")+n.from+"   "+n.seconds+" s");
                    if(!n.heard) v.unread++;
                }
            }
            if(!s.mode.isEmpty()){
                v.state=s.mode;v.playing=s.playing;
                v.limit=call==null?MailData.GREETING:MailData.MESSAGE;
                v.seconds=(int)((now-s.since)/20);
            }
            v.events.addAll(be.history);
        } else {
            if(be.mounted()) {
                v.bay=be.bay;v.owner=permission(p,be);v.enabled=be.enabled;v.retro=be.retro;
                v.led=be.light;v.volume=be.soundLevel;v.operations=be.calls;
                v.supply=be.supply;v.load=be.busLoad;v.operation=be.lastOperation;
                var hub=be.rack().hub(be.bay);
                for(int pin=1;pin<=6;pin++) if(hub.isDataPin(pin)) v.contacts|=1<<(pin-1);
            }
            var pbx=station(be);
            if (pbx!=null) {
                long key=pbx.key();
                v.code=book.codes.getOrDefault(key,"");
                v.control=be.kind==Kind.EXCHANGE || be.kind==Kind.TERMINAL;
                v.admin=v.control && permission(p,pbx);
                v.automatic=pbx.automatic; v.external=pbx.external;
                var host=net.graph.host.get(key);
                if(host!=null) v.host=net.address(host);
                if (v.admin) {
                    var subs=subscribers(key);
                    v.pages=Math.max(1,(subs.size()+5)/6); v.page=s.page=Math.min(s.page,v.pages-1);
                    for (int i=s.page*6;i<Math.min(subs.size(),s.page*6+6);i++) {
                        long id=subs.get(i);
                        v.rows.add(id+"|"+(online(id)?"+":"-")+" "+book.number(id)+"   "+BlockPos.of(id).toShortString());
                    }
                    v.events.addAll(pbx.history);
                    for (var c:calls) if ((station(c.from)==pbx || station(c.to)==pbx) && v.calls.size()<128)
                        v.calls.add(c.caller+(c.destination==null?" > ":" = ")+c.callee);
                    for (var peer:net.graph.trunks.getOrDefault(key,Set.of())) if (v.peers.size()<128)
                        v.peers.add((pbx.blocked.contains(peer)?"- ":"+ ")+book.codes.get(peer));
                    for (var sw:net.graph.switches.getOrDefault(key,Set.of())) if (v.switches.size()<128)
                        v.switches.add(net.address(sw));
                }
            }
        }
        Packets.send(p,v);
    }
}
