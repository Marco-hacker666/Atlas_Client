package atlas.module.extra;

import java.util.Queue;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public final class OrderedRelease {
    private OrderedRelease() {
    }

    public static <T> Supplier<T> closing(final Supplier<T> held, final Runnable off) {
        return new Supplier<T>() {
            private boolean done;

            @Override
            public T get() {
                T next = held.get();
                if (next == null && !this.done) {
                    this.done = true;
                    off.run();
                    next = held.get();
                }
                return next;
            }
        };
    }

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
