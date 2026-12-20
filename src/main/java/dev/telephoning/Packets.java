package dev.telephoning;

import java.util.*;
import java.util.function.Consumer;
import com.google.gson.Gson;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class Packets {
    static final Gson JSON=new Gson();
    static Consumer<View> display;
    record Command(int session,String action,String value) implements CustomPacketPayload {
        static final Type<Command> TYPE=new Type<>(Telephoning.id("command"));
        static final StreamCodec<RegistryFriendlyByteBuf,Command> CODEC=StreamCodec.of(
            (buf,c)->{buf.writeVarInt(c.session); buf.writeUtf(c.action,16); buf.writeUtf(c.value,48);},
            buf->new Command(buf.readVarInt(),buf.readUtf(16),buf.readUtf(48)));
        public Type<Command> type(){return TYPE;}
    }
    static final class View implements CustomPacketPayload {
        static final Type<View> TYPE=new Type<>(Telephoning.id("display"));
        static final StreamCodec<RegistryFriendlyByteBuf,View> CODEC=StreamCodec.of(
            (buf,v)->buf.writeUtf(JSON.toJson(v),32000),buf->JSON.fromJson(buf.readUtf(32000),View.class));
        public Type<View> type(){return TYPE;}
        int session,volume,missed,seconds,volts,ports,page,pages,bay=-1,led,load,operations;
        boolean enabled,retro,owner;
        String supply="",operation="";
        int contacts,answerDelay,unread,limit;
        boolean mailAllowed,greeting;
        String playing="";
        List<String> inbox=new ArrayList<>();
        boolean open,close,online,admin,voice,automatic,external,control,up;
        Kind kind;
        String number="",dial="",peer="",state="idle",notice="",code="",host="";
        List<String> rows=new ArrayList<>(),events=new ArrayList<>(),calls=new ArrayList<>(),peers=new ArrayList<>(),switches=new ArrayList<>();
    }
    static void register(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("3");
        registrar.playToServer(Command.TYPE,Command.CODEC,(p,ctx)->{
            if (ctx.player() instanceof ServerPlayer player) Exchange.get(player.serverLevel()).command(player,p);
        });
        registrar.playToClient(View.TYPE,View.CODEC,(v,ctx)->{if (display!=null) display.accept(v);});
    }
    static void send(ServerPlayer player,View view) { PacketDistributor.sendToPlayer(player,view); }
}
