package dev.telephoning;

import net.neoforged.neoforge.common.ModConfigSpec;

final class Settings {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    static final ModConfigSpec.IntValue CODE = B.defineInRange("exchangeDigits", 3, 1, 6);
    static final ModConfigSpec.IntValue EXT = B.defineInRange("extensionDigits", 3, 1, 8);
    static final ModConfigSpec.ConfigValue<String> SEP = B.define("separator", "-", s -> s instanceof String a && a.matches("[-./ ]?"));
    static final ModConfigSpec.IntValue MAX = B.defineInRange("subscribersPerExchange", 256, 1, 4096);
    static final ModConfigSpec.IntValue HOPS = B.defineInRange("maxHops", 32, 2, 128);
    static final ModConfigSpec.IntValue LIMIT = B.defineInRange("simultaneousCalls", 64, 1, 1024);
    static final ModConfigSpec.IntValue RING = B.defineInRange("ringSeconds", 30, 5, 120);
    static final ModConfigSpec.IntValue PAUSE = B.defineInRange("rotaryPauseTicks", 44, 20, 120);
    static final ModConfigSpec.BooleanValue MAIL = B.define("allowVoicemail",true);
    static final ModConfigSpec.BooleanValue FILTER = B.define("telephoneFilter", true);
    static final ModConfigSpec.IntValue VOLTS = B.defineInRange("minimumVolts", 105, 1, 240);
    static final ModConfigSpec.DoubleValue RACK = B.defineInRange("audio.equipmentVolume",.75,0,2);
    static final ModConfigSpec.DoubleValue PHONE = B.defineInRange("audio.phoneVolume",1.,0,2);
    static final java.util.Map<String,ModConfigSpec.BooleanValue> AUDIO = new java.util.HashMap<>();
    static {
        for (String id:"hum fan startup shutdown ready beep relay contact warning mechanical lift down dtmf pulse tone busy ring error end back connect".split(" "))
            AUDIO.put(id,B.define("audio."+id,true));
    }
    static boolean audible(String id) {return AUDIO.get(id).get();}
    static final ModConfigSpec SPEC = B.build();
    static Numbers plan() { return new Numbers(CODE.get(), EXT.get(), SEP.get()); }
}
