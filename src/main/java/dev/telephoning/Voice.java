package dev.telephoning;

import java.util.UUID;

/** No references to optional API classes on the mod's common loading path. */
interface Voice {
    boolean ready(UUID player);
    void connect(UUID a, UUID b, int volumeA, int volumeB, boolean filter);
    void volume(UUID receiver,int amount);
    boolean record(UUID player,int seconds);
    byte[] finish(UUID player);
    boolean play(UUID player,byte[] audio,int volume);
    boolean playing(UUID player);
    void stopPlayback(UUID player);
    void release(UUID a,UUID b);
    class Service {
        static volatile Voice current;
        static boolean available(UUID player) {var v=current; return v!=null && v.ready(player);}
    }
}
