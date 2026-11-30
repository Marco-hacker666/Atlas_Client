package atlas.module.extra;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class OrderedReleaseTest {
    /** The client thread's task queue, guarded by its own lock as in Minecraft. */
    private final Queue<FutureTask<?>> tasks = new ArrayDeque<FutureTask<?>>();
    private final List<String> applied = Collections.synchronizedList(new ArrayList<String>());
    private final AtomicReference<Object> connection = new AtomicReference<Object>(new Object());

    private final Consumer<String> apply = new Consumer<String>() {
        @Override
        public void accept(String packet) {
            OrderedReleaseTest.this.applied.add(packet);
        }
    };
    private final Supplier<Object> current = new Supplier<Object>() {
        @Override
        public Object get() {
            return OrderedReleaseTest.this.connection.get();
        }
    };
    private static final Consumer<FutureTask<?>> RUN = new Consumer<FutureTask<?>>() {
        @Override
        public void accept(FutureTask<?> task) {
            task.run();
        }
    };

    /** Every packet here arrived on {@code origin}: by default the connection that was current at the start. */
    private Object origin = this.connection.get();
    private final Function<String, Object> originOf = new Function<String, Object>() {
        @Override
        public Object apply(String packet) {
            return OrderedReleaseTest.this.origin;
        }
    };

    private int release(Queue<String> held, boolean clientThread) {
        return OrderedRelease.release(this.tasks, poll(held), this.originOf, this.apply, this.current, clientThread, RUN);
    }

    private static Supplier<String> poll(final Queue<String> held) {
        return new Supplier<String>() {
            @Override
            public String get() {
                return held.poll();
            }
        };
    }

    /** As the game loop: runs the queued tasks while it holds the queue's lock. */
    private void gameLoop() {
        synchronized (this.tasks) {
            FutureTask<?> task;
            while ((task = this.tasks.poll()) != null) {
                task.run();
            }
        }
    }

    private void queue(final Runnable r) {
        synchronized (this.tasks) {
            this.tasks.add(new FutureTask<Void>(r, null));
        }
    }

    @Test
    public void aScheduledDisableNeverAppliesAHeldPacketBeforeAnEarlierDeferredOne() {
        final Queue<String> held = new ConcurrentLinkedQueue<String>(Collections.singletonList("B"));
        // a task (a config change turning the module off) runs first; the network thread had already let A go,
        // so A waits behind it; B was held after A
        queue(new Runnable() {
            @Override
            public void run() {
                release(held, true);
            }
        });
        queue(new Runnable() {
            @Override
            public void run() {
                OrderedReleaseTest.this.applied.add("A");
            }
        });
        gameLoop();
        assertEquals(Arrays.asList("A", "B"), this.applied);
    }

    @Test
    public void onTheClientThreadEarlierTasksRunFirstAndTheHeldOnesAreAppliedAtOnce() {
        queue(new Runnable() {
            @Override
            public void run() {
                OrderedReleaseTest.this.applied.add("deferred");
            }
        });
        Queue<String> held = new ConcurrentLinkedQueue<String>(Arrays.asList("1", "2"));
        assertEquals(2, release(held, true));
        assertEquals(Arrays.asList("deferred", "1", "2"), this.applied);
        assertTrue(this.tasks.isEmpty());
    }

    @Test
    public void releasesFromSeveralThreadsKeepTheOrderThePacketsWereHeldIn() throws Exception {
        final int count = 20000;
        final Queue<String> held = new ConcurrentLinkedQueue<String>();
        for (int i = 0; i < count; i++) {
            held.add(Integer.toString(i));
        }
        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch finished = new CountDownLatch(3);
        final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        // a network thread and the client thread let packets go a few at a time while the game loop runs
        Runnable network = releaser(held, false, start, finished, failure);
        Runnable client = releaser(held, true, start, finished, failure);
        Runnable loop = new Runnable() {
            @Override
            public void run() {
                try {
                    start.await();
                    while (!held.isEmpty()) {
                        gameLoop();
                    }
                } catch (Throwable t) {
                    failure.set(t);
                } finally {
                    finished.countDown();
                }
            }
        };
        new Thread(network).start();
        new Thread(client).start();
        new Thread(loop).start();
        start.countDown();
        assertTrue("timed out", finished.await(30, TimeUnit.SECONDS));
        gameLoop();
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
        assertEquals(count, this.applied.size());
        for (int i = 0; i < count; i++) {
            assertEquals("position " + i, Integer.toString(i), this.applied.get(i));
        }
    }

    private Runnable releaser(final Queue<String> held, final boolean clientThread, final CountDownLatch start,
                              final CountDownLatch finished, final AtomicReference<Throwable> failure) {
        return new Runnable() {
            @Override
            public void run() {
                try {
                    start.await();
                    while (!held.isEmpty()) {
                        final int[] left = {3};
                        OrderedRelease.release(OrderedReleaseTest.this.tasks, new Supplier<String>() {
                            @Override
                            public String get() {
                                return left[0]-- > 0 ? held.poll() : null;
                            }
                        }, OrderedReleaseTest.this.originOf, OrderedReleaseTest.this.apply,
                                OrderedReleaseTest.this.current, clientThread, RUN);
                    }
                } catch (Throwable t) {
                    failure.set(t);
                } finally {
                    finished.countDown();
                }
            }
        };
    }

    @Test
    public void aPacketTakenInDuringAnUnloadIsNeverAppliedToTheNextConnection() throws Exception {
        final Queue<String> held = new ConcurrentLinkedQueue<String>();
        final CountDownLatch passedHoldCheck = new CountDownLatch(1);
        final CountDownLatch cleared = new CountDownLatch(1);
        final CountDownLatch released = new CountDownLatch(1);
        // the network thread has decided to hold a packet, then pauses while the world unloads and clears
        // the queue; it resumes, adds it, sees the hold is over and lets it go, still on the old connection
        Thread network = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    passedHoldCheck.countDown();
                    cleared.await();
                    held.add("old");
                    release(held, false);
                } catch (InterruptedException ignored) {
                } finally {
                    released.countDown();
                }
            }
        });
        network.start();
        assertTrue(passedHoldCheck.await(5, TimeUnit.SECONDS));
        held.clear();
        cleared.countDown();
        assertTrue(released.await(5, TimeUnit.SECONDS));
        // the unload completes: no connection, then the next one
        this.connection.set(null);
        this.connection.set(new Object());
        gameLoop();
        assertTrue("applied " + this.applied, this.applied.isEmpty());
    }

    @Test
    public void aPacketLetGoOnlyAfterTheNextConnectionIsUpIsDropped() throws Exception {
        final Queue<String> held = new ConcurrentLinkedQueue<String>();
        final CountDownLatch received = new CountDownLatch(1);
        final CountDownLatch reconnected = new CountDownLatch(1);
        final CountDownLatch released = new CountDownLatch(1);
        // the packet arrived on the first connection (origin); its thread pauses until a new connection is
        // current, then adds and lets it go
        Thread network = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    received.countDown();
                    reconnected.await();
                    held.add("old");
                    release(held, false);
                } catch (InterruptedException ignored) {
                } finally {
                    released.countDown();
                }
            }
        });
        network.start();
        assertTrue(received.await(5, TimeUnit.SECONDS));
        this.connection.set(null);
        this.connection.set(new Object());
        reconnected.countDown();
        assertTrue(released.await(5, TimeUnit.SECONDS));
        gameLoop();
        assertTrue("applied " + this.applied, this.applied.isEmpty());
        assertTrue(this.tasks.isEmpty());
    }

    @Test
    public void aRespawnKeepsTheConnectionSoItsPacketsStay() {
        // a respawn changes the world, not the connection: what was held is still applied, in order
        Queue<String> held = new ConcurrentLinkedQueue<String>(Arrays.asList("chunk", "spawn"));
        assertEquals(2, release(held, false));
        gameLoop();
        assertEquals(Arrays.asList("chunk", "spawn"), this.applied);
    }

    @Test
    public void aDisableInsideTheTaskRunNeitherDeadlocksNorReorders() throws Exception {
        // the holder's lifecycle: the network thread holds the holder's lock and lets packets go (it waits for
        // the task queue's lock); the game loop is running a task that turns the holder off and lets the rest
        // go without taking the holder's lock (as BackTrack does inside the task run)
        final Object holderLock = new Object();
        final Queue<String> held = new ConcurrentLinkedQueue<String>(Arrays.asList("1", "2", "3"));
        final CountDownLatch networkHasHolderLock = new CountDownLatch(1);
        final CountDownLatch networkDone = new CountDownLatch(1);
        Thread network = new Thread(new Runnable() {
            @Override
            public void run() {
                synchronized (holderLock) {
                    networkHasHolderLock.countDown();
                    final int[] left = {1};
                    OrderedRelease.release(OrderedReleaseTest.this.tasks, new Supplier<String>() {
                        @Override
                        public String get() {
                            return left[0]-- > 0 ? held.poll() : null;
                        }
                    }, OrderedReleaseTest.this.originOf, OrderedReleaseTest.this.apply,
                            OrderedReleaseTest.this.current, false, RUN);
                }
                networkDone.countDown();
            }
        });
        queue(new Runnable() {
            @Override
            public void run() {
                OrderedReleaseTest.this.applied.add("deferred");
            }
        });
        final CountDownLatch loopDone = new CountDownLatch(1);
        Thread loop = new Thread(new Runnable() {
            @Override
            public void run() {
                synchronized (OrderedReleaseTest.this.tasks) {
                    try {
                        network.start();
                        networkHasHolderLock.await();
                        // the disable task, run by the loop: no holder lock
                        release(held, true);
                    } catch (InterruptedException ignored) {
                    }
                }
                gameLoop();
                loopDone.countDown();
            }
        });
        loop.start();
        assertTrue("deadlock", loopDone.await(10, TimeUnit.SECONDS));
        assertTrue("deadlock", networkDone.await(10, TimeUnit.SECONDS));
        gameLoop();
        // the loop's own release took 1, 2, 3 before the network thread could queue anything: nothing is lost,
        // nothing overtakes the deferred task
        assertEquals(Arrays.asList("deferred", "1", "2", "3"), this.applied);
    }

    @Test
    public void withoutAConnectionNothingIsQueued() {
        this.connection.set(null);
        Queue<String> held = new ConcurrentLinkedQueue<String>(Arrays.asList("1", "2"));
        assertEquals(0, release(held, false));
        assertTrue(held.isEmpty());
        assertTrue(this.tasks.isEmpty());
    }
}
