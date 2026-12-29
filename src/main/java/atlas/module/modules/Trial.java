package atlas.module.modules;

import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.util.ProbeBook.Result;

/** One odd thing that {@link HoleProbe} tries. Ticks count from 1. */
abstract class Trial {
    enum Need { NOTHING, LADDER, ROOF, BLOCK }

    /** What the player does in this tick, set anew in each. */
    protected float ahead;
    protected boolean jump;
    protected boolean sneak;
    protected boolean sprint;
    /** Where he is to walk to by himself, or null. */
    protected net.minecraft.util.Vec3 toward;

    Need need() {
        return Need.NOTHING;
    }

    /** Whether it takes him away from where he stands: it needs room. */
    boolean goes() {
        return false;
    }

    /** Whether he has what it takes. */
    boolean ready() {
        return true;
    }

    void begin() {
    }

    /** Start of a tick. @return whether it is over, so that only the answer is waited for */
    abstract boolean tick(int t);

    void strafe(StrafeEvent event, int t, double way) {
    }

    /** What the client is about to send. */
    void send(PacketEvent event) {
    }

    /** Off the thread of the game. @return whether this is what it has been waiting for, and no put-back */
    boolean receive(PacketEvent event) {
        return false;
    }

    /** Whatever happened. */
    void end() {
    }

    /** The world is gone and nobody is there to send anything to: only what the client itself holds is let go. */
    void gone() {
    }

    /** While the answer is waited for. @return null = as long as nobody puts him back it has passed */
    Result verdict(boolean time) {
        return time ? Result.PASSED : null;
    }

    /** Whether it has left something in the world that it has to take away again. */
    boolean owes() {
        return false;
    }

    /** How many ticks the clearing away may take. */
    int patience() {
        return 60;
    }

    /** Clears away after itself. @return whether that is done */
    boolean tidy(int t) {
        return true;
    }

    String detail() {
        return "";
    }
}
