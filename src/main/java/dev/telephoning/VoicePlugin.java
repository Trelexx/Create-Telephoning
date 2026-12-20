package dev.telephoning;

import de.maxhenkel.voicechat.api.*;
import de.maxhenkel.voicechat.api.audiochannel.StaticAudioChannel;
import de.maxhenkel.voicechat.api.events.*;
import de.maxhenkel.voicechat.api.opus.*;
import java.util.*;
import java.nio.ByteBuffer;
import de.maxhenkel.voicechat.api.audiochannel.AudioPlayer;
import com.mojang.logging.LogUtils;

@ForgeVoicechatPlugin
public final class VoicePlugin implements VoicechatPlugin, Voice {
    private volatile VoicechatServerApi api;
    VoicechatServerApi serverApi() { return api; }
    private final Map<UUID,Stream> streams=new HashMap<>();
    private final Map<UUID,MailData.Recorder> captures=new HashMap<>();
    private final Map<UUID,Playback> players=new HashMap<>();
    @Override public String getPluginId() { return Telephoning.ID; }
    @Override public void registerEvents(EventRegistration r) {
        r.registerEvent(VoicechatServerStartedEvent.class,e->{api=e.getVoicechat(); Service.current=this;});
        r.registerEvent(VoicechatServerStoppedEvent.class,e->stop());
        r.registerEvent(MicrophonePacketEvent.class,this::relay,100);
    }
    private synchronized void stop() {
        Service.current=null;
        captures.clear();
        for(var id:List.copyOf(players.keySet())) stopPlayback(id);
        streams.values().forEach(Stream::close); streams.clear(); api=null;
    }
    @Override public boolean ready(UUID id) {
        var server=api;
        var c=server==null || id==null?null:server.getConnectionOf(id);
        return c!=null && c.isConnected() && !c.isDisabled() && c.isInstalled();
    }
    @Override public synchronized void connect(UUID a,UUID b,int va,int vb,boolean filter) {
        release(a,b);
        streams.put(a,new Stream(b,vb,filter));
        streams.put(b,new Stream(a,va,filter));
    }
    @Override public synchronized void volume(UUID receiver,int value) {
        var playback=players.get(receiver);
        if(playback!=null) playback.gain=value;
        for (var s:streams.values()) if (s.receiver.equals(receiver)) s.volume=value;
    }
    @Override public synchronized void release(UUID a,UUID b) {
        var first=streams.remove(a); var second=streams.remove(b);
        if (first!=null) first.close();
        if (second!=null) second.close();
    }
    private synchronized void relay(MicrophonePacketEvent event) {
        var conn=event.getSenderConnection();
        if (conn==null || event.isCancelled()) return;
        UUID sender=conn.getPlayer().getUuid();
        var capture=captures.get(sender);
        if(capture!=null) {
            if(event.cancel() && !conn.isDisabled()) capture.accept(event.getPacket().getOpusEncodedData());
            return;
        }
        var stream=streams.get(sender);
        if (stream==null || !event.cancel()) return;
        if (conn.isDisabled() || !ready(stream.receiver)) return;
        try {stream.send(event.getPacket().getOpusEncodedData());}
        catch (RuntimeException ex) {
            if (!stream.failed) LogUtils.getLogger().warn("Telephone audio frame rejected",ex);
            stream.failed=true; stream.close();
        }
    }
    @Override public synchronized boolean record(UUID id,int seconds) {
        if(!ready(id) || streams.containsKey(id) || captures.containsKey(id)) return false;
        stopPlayback(id);
        captures.put(id,new MailData.Recorder(seconds));
        return true;
    }
    @Override public synchronized byte[] finish(UUID id) {
        var recorder=captures.remove(id);
        return recorder==null?new byte[0]:recorder.finish();
    }
    @Override public synchronized boolean play(UUID id,byte[] audio,int volume) {
        if(!ready(id) || captures.containsKey(id) || streams.containsKey(id)) return false;
        stopPlayback(id);
        var channel=api.createStaticAudioChannel(UUID.randomUUID());
        var target=api.getConnectionOf(id);
        if(channel==null || target==null) return false;
        channel.addTarget(target);
        channel.setBypassGroupIsolation(true);
        var playback=new Playback(channel,api.createDecoder(),audio,volume);
        playback.player=api.createAudioPlayer(channel,api.createEncoder(),playback::next);
        playback.player.setOnStopped(playback::closed);
        players.put(id,playback);
        playback.player.startPlaying();
        return true;
    }
    @Override public synchronized boolean playing(UUID id) {
        var playback=players.get(id);
        return playback!=null && !playback.player.isStopped();
    }
    @Override public synchronized void stopPlayback(UUID id) {
        var playback=players.remove(id);
        if(playback!=null) {
            playback.channel.clearTargets();
            playback.player.stopPlaying();
        }
    }
    private static final class Playback {
        final StaticAudioChannel channel;
        final OpusDecoder decoder;
        final ByteBuffer in;
        AudioPlayer player;
        volatile int gain;
        Playback(StaticAudioChannel channel,OpusDecoder decoder,byte[] data,int gain) {
            this.channel=channel;this.decoder=decoder;this.in=ByteBuffer.wrap(data);this.gain=gain;
        }
        short[] next() {
            if(!in.hasRemaining()) return null;
            int n=Short.toUnsignedInt(in.getShort());
            if(n==0) return new short[960];
            try {
                byte[] packet=new byte[n]; in.get(packet);
                short[] pcm=decoder.decode(packet);
                if(pcm.length!=960) return new short[960];
                int level=gain;
                for(int i=0;i<pcm.length;i++) pcm[i]=(short)(pcm[i]*level/10);
                return pcm;
            } catch(RuntimeException invalid) {
                decoder.resetState();return new short[960];
            }
        }
        void closed() {
            decoder.close();
            channel.clearTargets();
        }
    }
    private final class Stream {
        final UUID receiver;
        final boolean filter;
        int volume;
        boolean failed;
        OpusEncoder encoder;
        OpusDecoder decoder;
        StaticAudioChannel channel;
        double low,base;
        Stream(UUID receiver,int volume,boolean filter) { this.receiver=receiver; this.volume=volume; this.filter=filter; }
        void send(byte[] data) {
            if (data.length==0) {close(); return;}
            if (volume==0 || failed) return;
            if (channel==null) {
                var target=api.getConnectionOf(receiver);
                if (target==null) return;
                channel=api.createStaticAudioChannel(UUID.randomUUID());
                channel.addTarget(target);
                channel.setBypassGroupIsolation(true);
                decoder=api.createDecoder(); encoder=api.createEncoder();
            }
            short[] samples=decoder.decode(data);
            for(int i=0;i<samples.length;i++) {
                double x=samples[i];
                if(filter) {
                    // 48 kHz mono. High pass ~300 Hz, low pass ~3.4 kHz.
                    base+=.0385*(x-base);
                    low+=.36*(x-base-low);
                    x=Math.rint(low/32)*32;
                }
                samples[i]=(short)Math.clamp(Math.round(x*volume/10d),-32768,32767);
            }
            channel.send(encoder.encode(samples));
        }
        void close() {
            if (channel!=null) {channel.flush(); channel.clearTargets(); channel=null;}
            if (decoder!=null) {decoder.close(); decoder=null;}
            if (encoder!=null) {encoder.close(); encoder=null;}
            low=base=0;
        }
    }
}
