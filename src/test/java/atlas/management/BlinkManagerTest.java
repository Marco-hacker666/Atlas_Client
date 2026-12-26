package atlas.management;

import java.util.concurrent.atomic.AtomicInteger;
import atlas.enums.BlinkModules;
import atlas.util.ActionLedger;
import net.minecraft.network.INetHandler;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

public class BlinkManagerTest {
    public static final class Numbered implements Packet<INetHandler> {
        final int n;

        Numbered(int n) {
            this.n = n;
        }

        @Override
        public void readPacketData(PacketBuffer buf) {
        }

        @Override
        public void writePacketData(PacketBuffer buf) {
        }

        @Override
        public void processPacket(INetHandler handler) {
        }
    }

    static class Recording extends BlinkManager {
        final List<Integer> sent = new ArrayList<Integer>();

        @Override
        protected boolean connected() {
            return true;
        }

        @Override
        protected void send(Packet<?> packet) {
            if (packet instanceof Numbered) {
                this.sent.add(((Numbered) packet).n);
            }
        }
    }

    @Before
    public void reset() {
        ActionLedger.clear();
        Arbiter.setCatching("BlinkManagerTest", false);
    }

    @After
    public void tearDown() {
        Arbiter.setCatching("BlinkManagerTest", false);
        BlinkManager.holdTransactions = () -> false;
    }

    static class RecordingAll extends BlinkManager {
        final List<String> sent = new ArrayList<String>();

        @Override
        protected boolean connected() {
            return true;
        }

        @Override
        protected void send(Packet<?> packet) {
            this.sent.add(packet instanceof Numbered ? String.valueOf(((Numbered) packet).n)
                    : packet.getClass().getSimpleName().startsWith("C0F") ? "C0F" : "?");
        }
    }

    private static boolean offerOnClientThread(BlinkManager blink, Packet<?> packet) throws Exception {
        AtomicBoolean result = new AtomicBoolean();
        Thread thread = new Thread(() -> result.set(blink.offerPacket(packet)), "Client thread");
        thread.start();
        thread.join(5000L);
        return result.get();
    }

    @Test
    public void aWorldChangeDropsTheHoldButSendsTheReplies() throws Exception {
        BlinkManager.holdTransactions = () -> true;
        RecordingAll blink = new RecordingAll();
        blink.setBlinkState(true, BlinkModules.BLINK);
        offerOnClientThread(blink, new Numbered(1));
        offerOnClientThread(blink, new net.minecraft.network.play.client.C0FPacketConfirmTransaction());
        offerOnClientThread(blink, new Numbered(2));
        blink.dropForWorldChange(true);
        assertEquals(Arrays.asList("C0F"), blink.sent);
        assertTrue(blink.blinkedPackets.isEmpty());
        assertEquals(BlinkModules.NONE, blink.getBlinkingModule());
        assertFalse(blink.isBlinking());

        assertFalse(blink.setBlinkState(false, BlinkModules.BLINK));
        assertEquals(1, blink.sent.size());
    }

    @Test
    public void leavingDropsEverything() throws Exception {
        BlinkManager.holdTransactions = () -> true;
        RecordingAll blink = new RecordingAll();
        blink.setBlinkState(true, BlinkModules.BLINK);
        offerOnClientThread(blink, new Numbered(1));
        offerOnClientThread(blink, new net.minecraft.network.play.client.C0FPacketConfirmTransaction());
        blink.dropForWorldChange(false);
        assertTrue(blink.sent.isEmpty());
        assertTrue(blink.blinkedPackets.isEmpty());
    }

    @Test
    public void firstOwnerTakesTheBlink() {
        Recording blink = new Recording();
        assertTrue(blink.setBlinkState(true, BlinkModules.ANTI_VOID));
        assertEquals(BlinkModules.ANTI_VOID, blink.getBlinkingModule());
        assertTrue(blink.isBlinking());
    }

    @Test
    public void secondOwnerIsRefusedAndTheFirstKeepsItsPackets() throws Exception {
        Recording blink = new Recording();
        blink.setBlinkState(true, BlinkModules.ANTI_VOID);
        assertTrue(offerOnClientThread(blink, new Numbered(1)));
        assertTrue(offerOnClientThread(blink, new Numbered(2)));

        assertFalse(blink.setBlinkState(true, BlinkModules.SCAFFOLD));
        assertEquals(BlinkModules.ANTI_VOID, blink.getBlinkingModule());
        assertEquals(1, blink.refusals());
        assertEquals("SCAFFOLD refused, ANTI_VOID holds", blink.lastRefusal());

        assertFalse(blink.setBlinkState(false, BlinkModules.SCAFFOLD));
        assertEquals(2, blink.blinkedPackets.size());
        assertTrue(blink.sent.isEmpty());

        assertTrue(blink.setBlinkState(false, BlinkModules.ANTI_VOID));
        assertEquals(Arrays.asList(1, 2), blink.sent);
        assertEquals(BlinkModules.NONE, blink.getBlinkingModule());
        assertFalse(blink.isBlinking());
        assertTrue(blink.blinkedPackets.isEmpty());
    }

    @Test
    public void explicitTakeoverStillWorks() throws Exception {
        Recording blink = new Recording();
        blink.setBlinkState(true, BlinkModules.ANTI_VOID);
        offerOnClientThread(blink, new Numbered(7));
        blink.setBlinkState(false, blink.getBlinkingModule());
        assertEquals(Arrays.asList(7), blink.sent);
        assertTrue(blink.setBlinkState(true, BlinkModules.NO_FALL));
        assertEquals(BlinkModules.NO_FALL, blink.getBlinkingModule());
        assertEquals(0, blink.refusals());
    }

    @Test
    public void sameOwnerAskingAgainIsFine() {
        Recording blink = new Recording();
        assertTrue(blink.setBlinkState(true, BlinkModules.SCAFFOLD));
        assertTrue(blink.setBlinkState(true, BlinkModules.SCAFFOLD));
        assertEquals(0, blink.refusals());
    }

    @Test
    public void catchRefusesEveryone() {
        Recording blink = new Recording();
        Arbiter.setCatching("BlinkManagerTest", true);
        assertFalse(blink.setBlinkState(true, BlinkModules.ANTI_VOID));
        assertEquals(BlinkModules.NONE, blink.getBlinkingModule());
    }

    @Test
    public void noneIsNeverAnOwner() {
        Recording blink = new Recording();
        assertFalse(blink.setBlinkState(true, BlinkModules.NONE));
        assertFalse(blink.isBlinking());
    }

    @Test
    public void heldPacketsAreNamedToTheOwner() throws Exception {
        Recording blink = new Recording();
        blink.setBlinkState(true, BlinkModules.ANTI_VOID);
        offerOnClientThread(blink, new Numbered(1));
        assertEquals("held-send", ActionLedger.kindsFor("AntiVoid", 5000L));
    }

    @Test
    public void repliesAreNeverHeld() throws Exception {
        Recording blink = new Recording();
        blink.setBlinkState(true, BlinkModules.ANTI_VOID);
        assertFalse(offerOnClientThread(blink, new C00PacketKeepAlive()));
        assertFalse(offerOnClientThread(blink, new C0FPacketConfirmTransaction()));
        assertTrue(blink.blinkedPackets.isEmpty());
    }

    @Test
    public void networkThreadSendsAreNeverHeld() {
        Recording blink = new Recording();
        blink.setBlinkState(true, BlinkModules.ANTI_VOID);

        assertFalse(blink.offerPacket(new Numbered(1)));
    }

    @Test
    public void releaseWithoutAConnectionDropsThePackets() throws Exception {
        BlinkManager blink = new BlinkManager() {
            @Override
            protected boolean connected() {
                return false;
            }
        };
        blink.setBlinkState(true, BlinkModules.ANTI_VOID);
        offerOnClientThread(blink, new Numbered(1));
        assertTrue(blink.setBlinkState(false, BlinkModules.ANTI_VOID));
        assertTrue(blink.blinkedPackets.isEmpty());
    }

    @Test
    public void transactionsAreHeldInOrderWhenAsked() throws Exception {
        BlinkManager.holdTransactions = () -> true;
        RecordingAll blink = new RecordingAll();
        blink.setBlinkState(true, BlinkModules.BLINK);
        assertTrue(offerOnClientThread(blink, new Numbered(1)));

        assertTrue(blink.offerPacket(new C0FPacketConfirmTransaction()));
        assertTrue(offerOnClientThread(blink, new Numbered(2)));
        blink.setBlinkState(false, BlinkModules.BLINK);
        assertEquals(Arrays.asList("1", "C0F", "2"), blink.sent);
    }

    @Test
    public void rhythmHoldsItsRepliesInOrderWithoutTheSwitch() throws Exception {
        RecordingAll blink = new RecordingAll();
        blink.setBlinkState(true, BlinkModules.RHYTHM);
        assertTrue(offerOnClientThread(blink, new Numbered(1)));
        assertTrue(blink.offerPacket(new C0FPacketConfirmTransaction()));
        assertTrue(offerOnClientThread(blink, new Numbered(2)));
        assertFalse(offerOnClientThread(blink, new C00PacketKeepAlive()));
        blink.release(new Numbered(0));
        blink.setBlinkState(false, BlinkModules.RHYTHM);
        assertEquals(Arrays.asList("0", "1", "C0F", "2"), blink.sent);
    }

    @Test
    public void keepAlivesStayUnheldEvenWithTransactionsHeld() throws Exception {
        BlinkManager.holdTransactions = () -> true;
        RecordingAll blink = new RecordingAll();
        blink.setBlinkState(true, BlinkModules.BLINK);
        assertFalse(offerOnClientThread(blink, new C00PacketKeepAlive()));
    }

    @Test
    public void discardDropsMovementAndHitsButSendsTheRestInOrder() throws Exception {
        BlinkManager.holdTransactions = () -> true;
        RecordingAll blink = new RecordingAll();
        blink.setBlinkState(true, BlinkModules.BLINK);
        offerOnClientThread(blink, new C03PacketPlayer(true));
        blink.offerPacket(new C0FPacketConfirmTransaction());

        offerOnClientThread(blink, new Numbered(1));
        offerOnClientThread(blink, new C02PacketUseEntity());
        offerOnClientThread(blink, new C03PacketPlayer(false));
        blink.offerPacket(new C0FPacketConfirmTransaction());
        offerOnClientThread(blink, new Numbered(2));
        blink.discardHeld();
        assertEquals(Arrays.asList("C0F", "1", "C0F", "2"), blink.sent);
        assertTrue(blink.blinkedPackets.isEmpty());
    }

    @Test
    public void whatOutlivesACorrection() {
        assertFalse(BlinkManager.outlivesCorrection(new C03PacketPlayer(true)));
        assertFalse(BlinkManager.outlivesCorrection(new C03PacketPlayer.C04PacketPlayerPosition()));
        assertFalse(BlinkManager.outlivesCorrection(new C02PacketUseEntity()));
        assertTrue(BlinkManager.outlivesCorrection(new C09PacketHeldItemChange(3)));
        assertTrue(BlinkManager.outlivesCorrection(new C0BPacketEntityAction()));
        assertTrue(BlinkManager.outlivesCorrection(new C07PacketPlayerDigging()));
        assertTrue(BlinkManager.outlivesCorrection(new C0FPacketConfirmTransaction()));
    }

    @Test
    public void discardWithoutHeldRepliesIsAPlainClear() throws Exception {
        RecordingAll blink = new RecordingAll();
        blink.setBlinkState(true, BlinkModules.BLINK);
        offerOnClientThread(blink, new C03PacketPlayer(true));
        assertFalse(offerOnClientThread(blink, new C0FPacketConfirmTransaction()));
        blink.discardHeld();
        assertTrue(blink.sent.isEmpty());
        assertTrue(blink.blinkedPackets.isEmpty());
    }

    @Test
    public void nothingIsLostWhenTheBlinkEndsOnAnotherThread() throws Exception {
        final AtomicInteger sent = new AtomicInteger();
        final BlinkManager blink = new BlinkManager() {
            @Override
            protected boolean connected() {
                return true;
            }

            @Override
            protected void send(Packet<?> packet) {
                sent.incrementAndGet();
            }
        };
        final AtomicInteger kept = new AtomicInteger();
        final AtomicBoolean done = new AtomicBoolean();
        Thread offering = new Thread(() -> {
            for (int i = 0; i < 400000; i++) {
                if (blink.offerPacket(new C0FPacketConfirmTransaction(0, (short) i, true))) {
                    kept.incrementAndGet();
                }
            }
            done.set(true);
        });
        offering.start();
        while (!done.get()) {
            blink.setBlinkState(true, BlinkModules.RHYTHM);
            blink.setBlinkState(false, BlinkModules.RHYTHM);
        }
        offering.join();
        blink.setBlinkState(false, blink.getBlinkingModule());
        assertTrue("some were held", kept.get() > 0);
        assertEquals(0, blink.blinkedPackets.size());
        assertEquals(kept.get(), sent.get());
    }
}
