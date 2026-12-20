package dev.telephoning;

public enum Kind {
    EXCHANGE(36), SWITCH(12), SERVER(60), GATEWAY(18), TERMINAL(15), OFFICE(0), ROTARY(0);
    public final int watts;
    Kind(int watts) { this.watts = watts; }
    public boolean module() { return this!=TERMINAL && !phone(); }
    public boolean phone() { return watts == 0; }
    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }
}
