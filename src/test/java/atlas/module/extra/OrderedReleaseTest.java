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
        Queue<String> held = new ConcurrentLinkedQueue<String>(Arrays.asList("chunk", "spawn"));
        assertEquals(2, release(held, false));
        gameLoop();
        assertEquals(Arrays.asList("chunk", "spawn"), this.applied);
    }

    @Test
    public void aDisableInsideTheTaskRunNeitherDeadlocksNorReorders() throws Exception {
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

        assertEquals(Arrays.asList("deferred", "1", "2", "3"), this.applied);
    }

    @Test
    public void switchedOffInTheMiddleNothingGetsAhead() throws InterruptedException {
        for (int round = 0; round < 400; round++) {
            this.applied.clear();
            final int count = 300;
            final int offAfter = 20 + round % 200;
            final Queue<String> held = new ConcurrentLinkedQueue<String>();
            final java.util.concurrent.atomic.AtomicBoolean on = new java.util.concurrent.atomic.AtomicBoolean(true);
            Thread network = new Thread(new Runnable() {
                @Override
                public void run() {
                    for (int i = 0; i < count; i++) {
                        final String packet = String.valueOf(i);
                        if (on.get()) {
                            held.add(packet);
                            if (!on.get()) {
                                release(held, false);
                            }
                        } else {
                            queue(new Runnable() {
                                @Override
                                public void run() {
                                    OrderedReleaseTest.this.apply.accept(packet);
                                }
                            });
                        }
                    }
                }
            });
            network.start();
            while (held.size() < offAfter) {
                Thread.yield();
            }
            OrderedRelease.release(this.tasks, OrderedRelease.closing(poll(held), new Runnable() {
                @Override
                public void run() {
                    on.set(false);
                }
            }), this.originOf, this.apply, this.current, true, RUN);
            network.join();
            gameLoop();
            List<String> all = new ArrayList<String>();
            for (int i = 0; i < count; i++) {
                all.add(String.valueOf(i));
            }
            assertEquals("round " + round, all, this.applied);
        }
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
