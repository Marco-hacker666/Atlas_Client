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
    public void whatIsLetGoFirstStaysBehindTheAnswersOfThatTick() throws Exception {
        BlinkManager.holdTransactions = () -> true;
        RecordingAll blink = new RecordingAll();
        blink.setBlinkState(true, BlinkModules.RHYTHM);
        offerOnClientThread(blink, new C0FPacketConfirmTransaction());
        offerOnClientThread(blink, new C0FPacketConfirmTransaction());
        offerOnClientThread(blink, new Numbered(1));
        offerOnClientThread(blink, new C0FPacketConfirmTransaction());
        blink.releaseAsFirstAct(new Numbered(7));
        assertEquals(Arrays.asList("C0F", "C0F", "7"), blink.sent);
        assertTrue(blink.setBlinkState(false, BlinkModules.RHYTHM));
        assertEquals(Arrays.asList("C0F", "C0F", "7", "1", "C0F"), blink.sent);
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

    @Test(timeout = 60000L)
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
            for (int i = 0; i < 400000 || kept.get() < 100; i++) {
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

    private static List<Integer> answeredMeanwhile(java.util.function.Consumer<BlinkManager> letOut) throws Exception {
        final List<Integer> out = java.util.Collections.synchronizedList(new ArrayList<Integer>());
        final Thread[] answering = new Thread[1];
        final BlinkManager blink = new BlinkManager() {
            @Override
            protected boolean connected() {
                return true;
            }

            @Override
            protected void send(Packet<?> packet) {
                if (answering[0] == null) {
                    final BlinkManager self = this;
                    answering[0] = new Thread(() -> {
                        if (!self.offerPacket(new C0FPacketConfirmTransaction(0, (short) 99, true))) {
                            out.add(99);
                        }
                    });
                    answering[0].start();
                    try {
                        answering[0].join(100L);
                    } catch (InterruptedException e) {
                        throw new AssertionError(e);
                    }
                }
                out.add((int) ((C0FPacketConfirmTransaction) packet).getUid());
            }
        };
        BlinkManager.holdTransactions = () -> true;
        blink.setBlinkState(true, BlinkModules.BLINK);
        for (int i = 1; i <= 3; i++) {
            assertTrue(blink.offerPacket(new C0FPacketConfirmTransaction(0, (short) i, true)));
        }
        letOut.accept(blink);
        answering[0].join();
        blink.setBlinkState(false, BlinkModules.BLINK);
        return out;
    }

    @Test
    public void anAnswerGivenWhileOnePacketIsLetOutStaysBehind() throws Exception {
        assertEquals(Arrays.asList(1, 2, 3, 99), answeredMeanwhile(blink -> blink.release(blink.blinkedPackets.poll())));
    }

    @Test
    public void anAnswerGivenWhileTheHoldEndsStaysBehind() throws Exception {
        assertEquals(Arrays.asList(1, 2, 3, 99), answeredMeanwhile(blink -> blink.setBlinkState(false, BlinkModules.BLINK)));
    }

    @Test
    public void aLongHoldRunsOutStepByStepAndSkipsStandingStill() {
        final List<Packet<?>> out = new ArrayList<Packet<?>>();
        final BlinkManager blink = new BlinkManager() {
            @Override
            protected boolean connected() {
                return true;
            }

            @Override
            protected void send(Packet<?> packet) {
                out.add(packet);
            }
        };
        String name = Thread.currentThread().getName();
        Thread.currentThread().setName("Client thread");
        try {
            runOut(blink, out);
        } finally {
            Thread.currentThread().setName(name);
        }
    }

    private static void runOut(BlinkManager blink, List<Packet<?>> out) {
        BlinkManager.holdTransactions = () -> true;
        blink.setBlinkState(true, BlinkModules.BLINK);
        for (int i = 0; i < 5; i++) {
            blink.offerPacket(new C03PacketPlayer.C04PacketPlayerPosition(i, 4.0, 0.0, true));
            blink.offerPacket(new C0FPacketConfirmTransaction(0, (short) i, true));
        }
        assertFalse("only its owner", blink.drain(BlinkModules.ANTI_VOID, 2, 1));
        assertTrue(blink.drain(BlinkModules.BLINK, 2, 1));
        assertEquals("two moves and the answers behind them", 4, out.size());
        assertTrue(blink.isDraining());
        assertTrue("a tick of standing still is swallowed", blink.offerPacket(new C03PacketPlayer(true)));
        assertEquals(3, blink.countMovement());
        assertTrue(blink.offerPacket(new C03PacketPlayer.C04PacketPlayerPosition(9.0, 4.0, 0.0, true)));
        assertEquals(4, blink.countMovement());
    }

    @Test
    public void takingAWayBackKeepsTheAnswersAndTheInventory() {
        assertTrue(BlinkManager.outlivesTakeBack(new C0FPacketConfirmTransaction(0, (short) 1, true)));
        assertTrue(BlinkManager.outlivesTakeBack(new C00PacketKeepAlive(1)));
        assertTrue(BlinkManager.outlivesTakeBack(new C09PacketHeldItemChange(2)));
        assertTrue(BlinkManager.outlivesTakeBack(new net.minecraft.network.play.client.C0EPacketClickWindow()));
        assertTrue(BlinkManager.outlivesTakeBack(new net.minecraft.network.play.client.C0DPacketCloseWindow(0)));
        assertFalse(BlinkManager.outlivesTakeBack(new C03PacketPlayer(true)));
        assertFalse(BlinkManager.outlivesTakeBack(new C02PacketUseEntity()));
        assertFalse(BlinkManager.outlivesTakeBack(new C0BPacketEntityAction()));
    }

    @Test
    public void aWorldChangeSendsHeldKeepAlivesInOrderToo() throws Exception {
        final List<Packet<?>> out = new ArrayList<Packet<?>>();
        final BlinkManager blink = new BlinkManager() {
            @Override
            protected boolean connected() {
                return true;
            }

            @Override
            protected void send(Packet<?> packet) {
                out.add(packet);
            }
        };
        C0FPacketConfirmTransaction first = new C0FPacketConfirmTransaction(0, (short) 1, true);
        C00PacketKeepAlive second = new C00PacketKeepAlive(7);
        BlinkManager.holdTransactions = () -> true;
        for (int i = 0; i < 10; i++) {
            ConfirmOrder.asked(1000L + i);
        }
        try {
            blink.setBlinkState(true, BlinkModules.BLINK);
            assertTrue(blink.offerPacket(first));
            assertTrue("this server compares them", blink.offerPacket(second));
            blink.dropForWorldChange(true);
            assertEquals(Arrays.<Packet<?>>asList(first, second), out);
        } finally {
            ConfirmOrder.joined();
        }
    }

    @Test
    public void theHoldLastsUntilTheRepliesAreOut() throws Exception {
        final List<Boolean> held = new ArrayList<Boolean>();
        final BlinkManager blink = new BlinkManager() {
            @Override
            protected boolean connected() {
                return true;
            }

            @Override
            protected void send(Packet<?> packet) {
                held.add(this.isBlinking());
            }
        };
        BlinkManager.holdTransactions = () -> true;
        blink.setBlinkState(true, BlinkModules.BLINK);
        offerOnClientThread(blink, new C0FPacketConfirmTransaction(0, (short) 1, true));
        offerOnClientThread(blink, new C0FPacketConfirmTransaction(0, (short) 2, true));
        blink.dropForWorldChange(true);
        assertEquals("still the owner while they go out", Arrays.asList(true, true), held);
        assertFalse(blink.isBlinking());
        assertEquals(BlinkModules.NONE, blink.getBlinkingModule());
    }

    @Test
    public void whoeverNeedsTheHoldGetsItFromADrainThatIsLeft() throws Exception {
        final List<Packet<?>> out = new ArrayList<Packet<?>>();
        final BlinkManager blink = new BlinkManager() {
            @Override
            protected boolean connected() {
                return true;
            }

            @Override
            protected void send(Packet<?> packet) {
                out.add(packet);
            }
        };
        blink.setBlinkState(true, BlinkModules.BLINK);
        offerOnClientThread(blink, new net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition(1.0, 4.0, 1.0, true));
        offerOnClientThread(blink, new net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition(1.2, 4.0, 1.0, true));
        assertFalse("while the module is on nobody gets it", blink.setBlinkState(true, BlinkModules.ANTI_VOID));
        assertTrue(blink.drain(BlinkModules.BLINK, 0, 1));
        assertTrue(blink.isDraining());
        assertEquals("both still wait", 2, blink.blinkedPackets.size());
        assertEquals(BlinkModules.BLINK, blink.getBlinkingModule());
        assertTrue(out.isEmpty());
        assertTrue(blink.setBlinkState(true, BlinkModules.ANTI_VOID));
        assertEquals("the rest went out first", 2, out.size());
        assertFalse(blink.isDraining());
        assertEquals(BlinkModules.ANTI_VOID, blink.getBlinkingModule());
    }
}
