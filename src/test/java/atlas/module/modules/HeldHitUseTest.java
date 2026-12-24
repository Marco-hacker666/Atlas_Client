package atlas.module.modules;

import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HeldHitUseTest {
    private static C07PacketPlayerDigging digging(C07PacketPlayerDigging.Action action) {
        return new C07PacketPlayerDigging(action, BlockPos.ORIGIN, EnumFacing.DOWN);
    }

    @Test
    public void raisingTheSwordWaitsForTheHit() {
        assertTrue(Hitflick.waitsForHit(new C08PacketPlayerBlockPlacement((ItemStack) null), false));
    }

    @Test
    public void aPlacedBlockNeverWaits() {
        C08PacketPlayerBlockPlacement placed =
                new C08PacketPlayerBlockPlacement(BlockPos.ORIGIN, 1, null, 0.5F, 0.5F, 0.5F);
        assertFalse(Hitflick.waitsForHit(placed, false));
        assertFalse(Hitflick.waitsForHit(placed, true));
        assertFalse(Hitflick.waitsForHit(digging(C07PacketPlayerDigging.Action.START_DESTROY_BLOCK), true));
    }

    @Test
    public void lettingGoAndSwitchingKeepTheirPlaceBehindTheUse() {
        C07PacketPlayerDigging release = digging(C07PacketPlayerDigging.Action.RELEASE_USE_ITEM);
        assertFalse(Hitflick.waitsForHit(release, false));
        assertTrue(Hitflick.waitsForHit(release, true));
        assertFalse(Hitflick.waitsForHit(new C09PacketHeldItemChange(1), false));
        assertTrue(Hitflick.waitsForHit(new C09PacketHeldItemChange(1), true));
        assertFalse(Hitflick.waitsForHit(new C03PacketPlayer(true), true));
    }

    @Test
    public void noTurnDuringACatch() {
        atlas.management.Arbiter.setCatching("Clutch", true);
        try {
            assertTrue(Hitflick.standsAside());
        } finally {
            atlas.management.Arbiter.setCatching("Clutch", false);
        }
        assertFalse(atlas.management.Arbiter.catching());
    }

    @Test
    public void strafeSpeedStopsGrowing() {
        double speed = 0.28;
        for (int tick = 0; tick < 2000; tick++) {
            speed = Speed.boosted(speed, 3.0) * 0.91;
        }
        assertTrue("grew to " + speed, speed <= 3.0);
    }

    @Test
    public void ordinaryStrafeIsUntouched() {
        assertTrue(Speed.boosted(0.28, 1.0) == 0.28);
        assertTrue(Speed.boosted(0.28, 1.5) == 0.28 * 1.5);
        assertTrue("a slow-down stays one", Speed.boosted(0.28, 0.5) == 0.14);
        assertTrue("a launch from outside is kept", Speed.boosted(5.0, 1.0) == 5.0);
    }
}
