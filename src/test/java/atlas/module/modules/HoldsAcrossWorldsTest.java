package atlas.module.modules;

import atlas.events.LoadWorldEvent;
import atlas.util.DelayLine;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.server.S09PacketHeldItemChange;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HoldsAcrossWorldsTest {
    private static final class NewWorld extends LoadWorldEvent {
        @Override
        public boolean isUnload() {
            return false;
        }
    }

    private static Object field(Object of, String name) throws Exception {
        Field field = of.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(of);
    }

    @Test
    public void knockbackDelayNeverWaitsForItsLockOnAWorldChange() throws Exception {
        final KnockbackDelay module = new KnockbackDelay();
        final Object lock = field(module, "lock");
        final CountDownLatch taken = new CountDownLatch(1);
        final CountDownLatch free = new CountDownLatch(1);
        Thread releasing = new Thread(() -> {
            synchronized (lock) {
                taken.countDown();
                try {
                    free.await();
                } catch (InterruptedException ignored) {
                }
            }
        });
        releasing.start();
        assertTrue(taken.await(5, TimeUnit.SECONDS));
        final CountDownLatch through = new CountDownLatch(1);
        Thread game = new Thread(() -> {
            module.onLoadWorld(new NewWorld());
            module.onLoadWorld(new LoadWorldEvent());
            through.countDown();
        });
        game.setDaemon(true);
        game.start();
        boolean ok = through.await(5, TimeUnit.SECONDS);
        free.countDown();
        assertTrue("the game loop waited for the lock", ok);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void onlyAClosedConnectionDropsWhatKnockbackDelayHolds() throws Exception {
        KnockbackDelay module = new KnockbackDelay();
        DelayLine<Packet<?>> line = (DelayLine<Packet<?>>) field(module, "line");
        line.add(new S09PacketHeldItemChange(3), 1L);

        synchronized (field(module, "lock")) {
            module.onLoadWorld(new NewWorld());
            assertEquals("the new world's first packets", 1, line.size());
            module.onLoadWorld(new LoadWorldEvent());
            assertTrue(line.isEmpty());
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void fakeLagTakesNothingAlongWhenTheConnectionEnds() throws Exception {
        FakeLag module = new FakeLag();
        java.util.Queue<Object> queue = (java.util.Queue<Object>) field(module, "queue");
        java.lang.reflect.Constructor<?> held = Class.forName("atlas.module.modules.FakeLag$Held").getDeclaredConstructor(Packet.class, long.class);
        held.setAccessible(true);
        queue.add(held.newInstance(new C03PacketPlayer(true), 1L));
        queue.add(held.newInstance(new C09PacketHeldItemChange(2), 2L));
        module.onLoadWorld(new LoadWorldEvent());
        assertTrue(queue.isEmpty());
    }

    @Test
    public void lagRangeStaysATickUnderTheLimit() {
        assertEquals(4, LagRange.withinCap(4, 400L));
        assertEquals(7, LagRange.withinCap(20, 400L));
        assertEquals("after a correction", 1, LagRange.withinCap(4, 100L));
        assertEquals(0, LagRange.withinCap(4, 50L));
    }

    @Test
    public void onlyAnswersAreOwedToTheServerAfterAWorldChange() {
        assertTrue(FakeLag.isOwed(new C0FPacketConfirmTransaction(0, (short) 1, true)));
        assertTrue(FakeLag.isOwed(new C00PacketKeepAlive(1)));
        assertFalse(FakeLag.isOwed(new C03PacketPlayer(true)));
        assertFalse(FakeLag.isOwed(new C02PacketUseEntity()));
        assertFalse(FakeLag.isOwed(new C09PacketHeldItemChange(2)));
    }

    @Test
    public void fakeLagStaysATickUnderTheLimit() {
        assertEquals(150.0, FakeLag.withinCap(150, 400L), 0.0);
        assertEquals(350.0, FakeLag.withinCap(1000, 400L), 0.0);
        assertEquals("after a correction", 25.0, FakeLag.withinCap(150, 75L), 0.0);
        assertEquals(0.0, FakeLag.withinCap(150, 50L), 0.0);
    }

    @Test
    public void blinkShowsOnlyWhatDoesSomething() {
        Blink blink = new Blink();
        assertFalse(blink.direction.isVisible());
        assertEquals("one a tick never catches up", 2, (int) blink.releaseRate.getMinimum());
        assertFalse(blink.releaseRate.setValue(1));
        assertEquals(2, (int) blink.releaseRate.getValue());
    }
}
