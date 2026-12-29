package atlas.module.modules;

import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.util.ProbeBook.Result;

abstract class Trial {
    enum Need { NOTHING, LADDER, ROOF, BLOCK }

    protected float ahead;
    protected boolean jump;
    protected boolean sneak;
    protected boolean sprint;

    protected net.minecraft.util.Vec3 toward;

    Need need() {
        return Need.NOTHING;
    }

    boolean goes() {
        return false;
    }

    boolean ready() {
        return true;
    }

    void begin() {
    }

    abstract boolean tick(int t);

    void strafe(StrafeEvent event, int t, double way) {
    }

    void send(PacketEvent event) {
    }

    boolean receive(PacketEvent event) {
        return false;
    }

    void putBack() {
    }

    void end() {
    }

    void gone() {
    }

    Result verdict(boolean time) {
        return time ? Result.PASSED : null;
    }

    boolean owes() {
        return false;
    }

    int patience() {
        return 60;
    }

    boolean tidy(int t) {
        return true;
    }

    int room() {
        return HoleProbe.ROOM;
    }

    boolean hurts() {
        return false;
    }

    String detail() {
        return "";
    }
}
