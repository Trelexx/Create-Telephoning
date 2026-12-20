package dev.telephoning;
import java.util.*;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.newclear.ccceaddon.registry.*;
import com.newclear.ccceaddon.block.CEEServerRackBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.common.util.FakePlayer;
import de.maxhenkel.voicechat.api.audiochannel.AudioChannel;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import java.util.function.*;
import java.lang.reflect.Proxy;
import de.maxhenkel.voicechat.api.*;
import de.maxhenkel.voicechat.api.events.*;
import de.maxhenkel.voicechat.api.audiochannel.StaticAudioChannel;
import de.maxhenkel.voicechat.api.packets.MicrophonePacket;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Telephoning.ID)
@PrefixGameTestTemplate(false)
public class AudioTests {
    private static <T> T stub(Class<T> type,BiFunction<String,Object[],Object> f) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(obj,m,params)->f.apply(m.getName(),params)));
    }
    private static VoicechatConnection connection(UUID id) {
        var player=stub(ServerPlayer.class,(name,args)->id);
        return stub(VoicechatConnection.class,(name,args)->switch(name){
            case "getPlayer"->player;
            case "isInstalled","isConnected"->true;
            default->false;
        });
    }
    private static boolean send(Consumer<Event> listener,UUID from, byte[] raw) {
        var packet=stub(MicrophonePacket.class,(m,args)->raw);
        boolean[] cancelled={false};
        listener.accept(stub(MicrophonePacketEvent.class,(name,args)->switch(name) {
            case "getSenderConnection" -> connection(from);
            case "getPacket" -> packet;
            case "cancel" -> cancelled[0]=true;
            default -> false;
        }));
        return cancelled[0];
    }
    @GameTest(template="bench",batch="audio",timeoutTicks=1000)
    public static void privateAudio(GameTestHelper h) {
        var world=h.getLevel();
        var sd=InfrastructureSavedData.load(world);
        var pos=h.absolutePos(new BlockPos(4,1,4));
        var battery=pos.east(2);
        var src=pos.north(2);var dst=src.east();
        var x=Exchange.get(world);
        var state=CCEERegistries.CEE_SERVER_RACK_BLOCK.get().defaultBlockState();
        world.setBlockAndUpdate(pos.above(),state);
        world.setBlockAndUpdate(pos,state.setValue(CEEServerRackBlock.CAP,false));
        world.setBlockAndUpdate(battery,CEEBlocks.CREATIVE_BATTERY.get().defaultBlockState());
        world.setBlockAndUpdate(src,Telephoning.BLOCKS.get(Kind.OFFICE).get().defaultBlockState());
        world.setBlockAndUpdate(dst,Telephoning.BLOCKS.get(Kind.ROTARY).get().defaultBlockState());
        var p=new FakePlayer(world,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"Caller"));
        var q=new FakePlayer(world,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"Subscriber"));
        p.setPos(src.getCenter());q.setPos(dst.getCenter());
        for(int i=0;i<3;i++) {
            var stack=new ItemStack(Telephoning.ITEMS.get(Kind.values()[i]).get());
            p.setItemInHand(InteractionHand.MAIN_HAND,stack);
            world.getBlockState(pos).useItemOn(stack,world,p,InteractionHand.MAIN_HAND,RackTests.hit(pos,i));
        }
        h.runAtTickTime(10,()->{
            DevicesSavedData.load(world).getDevice(battery,CreativeBatteryDevice.class).voltage=120;
            for(int i=0;i<3;i++)for(int j=0;j<2;j++)
                sd.connect(new InWorldNode(1-j,battery),new InWorldNode(i*32+j,pos),CEEWireTypes.COPPER.get());
            for(int[] pair:new int[][]{{2,34},{3,66}})
                sd.connect(new InWorldNode(pair[0],pos),new InWorldNode(pair[1],pos),CCEEWireTypes.PERIPHERAL_CABLE.get());
            sd.connect(new InWorldNode(36,pos),new InWorldNode(2,src),CCEEWireTypes.PERIPHERAL_CABLE.get());
            sd.connect(new InWorldNode(37,pos),new InWorldNode(2,dst),CCEEWireTypes.PERIPHERAL_CABLE.get());
        });
        h.runAtTickTime(90,()->{
            var original=Voice.Service.current;
            h.assertTrue(original instanceof VoicePlugin,"SVC failed to register the plugin");
            var api=((VoicePlugin)original).serverApi();
            var plugin=new VoicePlugin();
            var messages=new java.util.concurrent.CopyOnWriteArrayList<UUID>();
            var listeners=new HashMap<Class<?>,Consumer<Event>>();
            plugin.registerEvents(new EventRegistration(){
                public <T extends Event> void registerEvent(Class<T> t,Consumer<T> c,int priority) {
                    listeners.put(t,e->c.accept(t.cast(e)));
                }
            });
            var decoder=api.createDecoder();var encoder=api.createEncoder();
            var testApi=stub(VoicechatServerApi.class,(name,args)->switch(name){
                case "getConnectionOf"->connection((UUID)args[0]);
                case "createDecoder"->api.createDecoder();
                case "createEncoder"->api.createEncoder();
                case "createAudioPlayer"->api.createAudioPlayer((AudioChannel)args[0],(OpusEncoder)args[1],(Supplier<short[]>)args[2]);
                case "createStaticAudioChannel"->{
                    UUID[] target={null};
                    yield stub(StaticAudioChannel.class,(method,params)->{
                        if (method.equals("addTarget")) target[0]=((VoicechatConnection)params[0]).getPlayer().getUuid();
                        if (method.equals("send")) {
                            h.assertTrue(decoder.decode((byte[])params[0]).length==960,"Bad Opus frame");
                            messages.add(target[0]);
                        }
                        return null;
                    });
                }
                default->throw new AssertionError(name);
            });
            Runnable cleanup=()->{
                listeners.get(VoicechatServerStoppedEvent.class).accept(stub(VoicechatServerStoppedEvent.class,(m,args)->testApi));
                Voice.Service.current=original; decoder.close(); encoder.close();
            };
            try {
                listeners.get(VoicechatServerStartedEvent.class).accept(stub(VoicechatServerStartedEvent.class,(m,args)->testApi));
                var mic=listeners.get(MicrophonePacketEvent.class);
                short[] samples=new short[960];
                for(int i=0;i<960;i++) samples[i]=(short)(12000*Math.sin(i*Math.PI/48));
                var data=encoder.encode(samples);
                UUID a=UUID.randomUUID(),b=UUID.randomUUID();
                h.assertTrue(!send(mic,a,data),"Intercepted before answer");
                plugin.connect(a,b,10,8,true);
                h.assertTrue(send(mic,a,data) && send(mic,b,data),"Proximity event was not cancelled");
                h.assertTrue(!send(mic,UUID.randomUUID(),data),"Unrelated player intercepted");
                plugin.volume(b,0);
                h.assertTrue(send(mic,a,data) && messages.equals(List.of(b,a)),"Wrong targets or mute");
                plugin.release(a,b);
                h.assertTrue(!send(mic,b,data) && messages.size()==2,"Audio after hangup");
                var phone=x.net.devices.get(dst.asLong());
                h.assertTrue(phone.online,"No voicemail route");
                phone.owner=q.getUUID();
                x.open(p,x.net.devices.get(src.asLong()));x.open(q,phone);
                BiConsumer<String,String> caller=(k,s)->x.command(p,new Packets.Command(x.token(p),k,s));
                BiConsumer<String,String> owner=(k,s)->x.command(q,new Packets.Command(x.token(q),k,s));
                owner.accept("mailDelay","5");
                owner.accept("mailGreet","");
                h.assertTrue(send(mic,q.getUUID(),data),"Greeting not captured");
                owner.accept("mailSave","");
                h.assertTrue(x.mail.find(phone,"greeting")!=null,"Missing greeting");
                for(char d:x.book.lines.get(dst.asLong()).ext().toCharArray())caller.accept("digit",""+d);
                caller.accept("up","");
                h.assertTrue(phone.ringing,"Missing ringing");
                h.startSequence().thenWaitUntil(()->h.assertTrue(!phone.ringing && !plugin.playing(p.getUUID()),"Greeting still playing"))
                    .thenExecuteAfter(3,()->{
                    h.assertTrue(!phone.ringing && messages.equals(List.of(b,a,p.getUUID())),"Greeting route "+messages);
                    h.assertTrue(!send(mic,p.getUUID(),data),"Recorded without consent");
                    caller.accept("mailRecord","");
                    h.assertTrue(send(mic,p.getUUID(),data),"Missed microphone event");
                    caller.accept("mailStop","");
                    h.assertTrue(!send(mic,p.getUUID(),data) && x.mail.inbox(phone).isEmpty(),"Premature storage");
                    caller.accept("mailSave","");
                    var copy=MailData.load(x.mail.save(new CompoundTag(),world.registryAccess()),world.registryAccess());
                    var n=copy.inbox(phone).getFirst();
                    h.assertTrue(!n.heard && n.from.equals(x.book.number(src.asLong())),"Sender metadata");
                    x.open(p,phone);
                    caller.accept("mailDelete",n.id);caller.accept("mailPlay",n.id);caller.accept("mailDelay","0");
                    h.assertTrue(!x.mail.find(phone,n.id).heard && phone.answerDelay==5,"Owner check");
                    owner.accept("mailPlay",n.id);
                }).thenWaitUntil(()->h.assertTrue(!plugin.playing(q.getUUID()),"Playback still running"))
                    .thenExecuteAfter(3,()->{
                    var note=x.mail.inbox(phone).getFirst();
                    h.assertTrue(note.heard && messages.equals(List.of(b,a,p.getUUID(),q.getUUID())),"Private playback "+messages);
                    owner.accept("mailDelete",note.id);
                    h.assertTrue(x.mail.inbox(phone).isEmpty(),"Delete");
                    owner.accept("mailGreet","");
                    send(mic,q.getUUID(),data);
                    Exchange.disconnect(q.getUUID());
                    h.assertTrue(!send(mic,q.getUUID(),data),"Capture survived disconnect");
                    world.removeBlock(dst,false);
                    h.assertTrue(x.mail.find(phone,"greeting")==null,"Mailbox survived removal");
                    cleanup.run();
                    h.succeed();
                });
            } catch(RuntimeException | Error failure) {cleanup.run();throw failure;}
        });
    }
}
