package atlas.module.modules;

import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import org.junit.Test;

import java.util.Collections;
import java.util.EnumSet;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StasisAnswerTest {
    private static S08PacketPlayerPosLook to(double x, double y, double z) {
        return new S08PacketPlayerPosLook(x, y, z, 0.0F, 0.0F, Collections.<S08PacketPlayerPosLook.EnumFlags>emptySet());
    }

    private static C03PacketPlayer at(double x, double y, double z) {
        return new C03PacketPlayer.C06PacketPlayerPosLook(x, y, z, 0.0F, 0.0F, false);
    }

    @Test
    public void thePlaceItselfIsTheAnswer() {
        assertTrue(Stasis.answers(at(10.5, 65.0, -3.5), to(10.5, 65.0, -3.5)));
    }

    @Test
    public void aStepFromSomewhereElseIsNot() {
        assertFalse(Stasis.answers(at(10.5, 64.9, -3.5), to(10.5, 65.0, -3.5)));
        assertFalse(Stasis.answers(at(10.5, 65.0, -3.5), null));
        assertFalse(Stasis.answers(new C03PacketPlayer(true), to(0.0, 0.0, 0.0)));
        assertFalse(Stasis.answers(new C03PacketPlayer.C04PacketPlayerPosition(1.0, 2.0, 3.0, true), to(1.0, 2.0, 3.0)));
    }

    @Test
    public void aRelativeAxisIsNotCompared() {
        S08PacketPlayerPosLook up = new S08PacketPlayerPosLook(0.0, 2.0, 0.0, 0.0F, 0.0F,
                EnumSet.of(S08PacketPlayerPosLook.EnumFlags.X, S08PacketPlayerPosLook.EnumFlags.Y,
                        S08PacketPlayerPosLook.EnumFlags.Z));
        assertTrue(Stasis.answers(at(120.0, 71.0, 8.0), up));
    }
}
