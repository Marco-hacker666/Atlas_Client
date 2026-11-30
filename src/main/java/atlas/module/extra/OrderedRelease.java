package atlas.module.extra;

import java.util.Queue;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Lets held packets go so that none is ever applied ahead of one held before it, whichever thread lets them go.
 *
 * <p>Every packet let go becomes a task at the end of the client thread's task queue, and it is taken off its
 * holder and queued while that queue's lock is held. So releases from several threads (the network thread, the
 * client thread, a task the game loop is running) line up in the order the packets were held. Nothing else is
 * locked in here: the game loop holds the queue's lock while it runs the tasks, and a task may let packets go
 * too, so a release must never wait on a holder's own lock from inside the queue's.
 *
 * <p>On the client thread outside the game loop's run of the tasks, the queue is run at once: what was queued
 * before first, these packets after (they are applied as soon as they were before). Inside that run they are
 * only queued, and the loop reaches them after the tasks ahead of them.
 *
 * <p>Each packet carries the connection it arrived on. It is applied only while that connection is still the
 * current one: a packet from a connection that has closed or been replaced is dropped, never applied to the
 * next, however late its thread got to letting it go. A respawn keeps the connection, so its packets stay.
 */
public final class OrderedRelease {
    private OrderedRelease() {
    }

    /**
     * @param tasks        the client thread's task queue (its own lock guards it)
     * @param source       gives the next held item, already taken off its holder, or null when done; it is only
     *                     called while the queue's lock is held
     * @param originOf     the connection an item arrived on
     * @param apply        applies one item on the client thread
     * @param connection   the current connection, or null when there is none
     * @param clientThread whether this runs on the client thread
     * @param runner       runs one task the way the game loop does
     * @return how many items were queued (the rest were dropped)
     */
    public static <T> int release(Queue<FutureTask<?>> tasks, Supplier<T> source, Function<T, ?> originOf,
                                  final Consumer<T> apply, final Supplier<?> connection, boolean clientThread,
                                  Consumer<FutureTask<?>> runner) {
        boolean inLoop = Thread.holdsLock(tasks);
        int queued = 0;
        synchronized (tasks) {
            Object current = connection.get();
            T item;
            while ((item = source.get()) != null) {
                final Object origin = originOf.apply(item);
                if (current == null || origin != current) {
                    continue;
                }
                final T held = item;
                tasks.add(new FutureTask<Void>(new Runnable() {
                    @Override
                    public void run() {
                        if (connection.get() == origin) {
                            apply.accept(held);
                        }
                    }
                }, null));
                queued++;
            }
            if (queued > 0 && clientThread && !inLoop) {
                FutureTask<?> task;
                while ((task = tasks.poll()) != null) {
                    runner.accept(task);
                }
            }
        }
        return queued;
    }
}
