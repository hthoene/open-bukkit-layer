// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import io.netty.channel.AbstractEventLoop;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelPromise;
import io.netty.channel.DefaultChannelPromise;
import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.ImmediateEventExecutor;
import io.netty.util.concurrent.ScheduledFuture;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * The event loop of one tapped channel: it has no thread of its own. Whoever holds its lock is
 * the loop's thread, so Soulshale's network thread runs a packet through the pipeline
 * synchronously ({@link #call}) and gets the result in the same call; a task from another
 * thread runs at once when the loop is free and otherwise after the running one, by the thread
 * that holds the lock. Tasks run one at a time and in order, as on a Netty loop. Scheduled tasks
 * wait on the mirrors' shared loop and then run here.
 */
final class InlineLoop extends AbstractEventLoop {
    private static final class Owner extends ReentrantLock {
        Thread owner() {
            return getOwner();
        }
    }

    private final Owner lock = new Owner();
    private final ConcurrentLinkedQueue<Runnable> queue = new ConcurrentLinkedQueue<>();
    private final Future<?> termination = ImmediateEventExecutor.INSTANCE.newPromise();

    InlineLoop() {
        super(null);
    }

    /** Runs {@code task} on the calling thread as this loop's thread (after the queued tasks). */
    <T> T call(Supplier<T> task) {
        lock.lock();
        try {
            runQueued();
            try {
                return task.get();
            } finally {
                runQueued();
            }
        } finally {
            lock.unlock();
            drain();
        }
    }

    private void runQueued() {
        for (Runnable r = queue.poll(); r != null; r = queue.poll()) {
            safeExecute(r);
        }
    }

    /** Runs the queued tasks unless another thread is the loop's thread now (it runs them then). */
    private void drain() {
        while (!queue.isEmpty() && lock.tryLock()) {
            try {
                runQueued();
            } finally {
                lock.unlock();
            }
        }
    }

    @Override
    public void execute(Runnable task) {
        queue.add(task);
        if (!lock.isHeldByCurrentThread()) {
            drain();
        }
    }

    @Override
    public boolean inEventLoop(Thread thread) {
        return lock.owner() == thread;
    }

    /**
     * A due task as {@link #execute}d: the timer thread never blocks on the lock, because the
     * network thread holding it may wait for the layer's lock, whose holder may wait for the
     * timer thread.
     */
    private Runnable locked(Runnable task) {
        return () -> execute(task);
    }

    @Override
    public ScheduledFuture<?> schedule(Runnable command, long delay, TimeUnit unit) {
        return VirtualChannel.loop().schedule(locked(command), delay, unit);
    }

    @Override
    public <V> ScheduledFuture<V> schedule(Callable<V> callable, long delay, TimeUnit unit) {
        return VirtualChannel.loop()
                .schedule(
                        () -> call(() -> {
                            try {
                                return callable.call();
                            } catch (Exception e) {
                                throw new RuntimeException(e);
                            }
                        }),
                        delay,
                        unit);
    }

    @Override
    public ScheduledFuture<?> scheduleAtFixedRate(Runnable command, long initialDelay, long period, TimeUnit unit) {
        return VirtualChannel.loop().scheduleAtFixedRate(locked(command), initialDelay, period, unit);
    }

    @Override
    public ScheduledFuture<?> scheduleWithFixedDelay(Runnable command, long initialDelay, long delay, TimeUnit unit) {
        return VirtualChannel.loop().scheduleWithFixedDelay(locked(command), initialDelay, delay, unit);
    }

    @Override
    public ChannelFuture register(Channel channel) {
        return register(new DefaultChannelPromise(channel, this));
    }

    @Override
    public ChannelFuture register(ChannelPromise promise) {
        promise.channel().unsafe().register(this, promise);
        return promise;
    }

    @Override
    @Deprecated
    public ChannelFuture register(Channel channel, ChannelPromise promise) {
        channel.unsafe().register(this, promise);
        return promise;
    }

    @Override
    public boolean isShuttingDown() {
        return false;
    }

    @Override
    public Future<?> shutdownGracefully(long quietPeriod, long timeout, TimeUnit unit) {
        return termination;
    }

    @Override
    public Future<?> terminationFuture() {
        return termination;
    }

    @Override
    @Deprecated
    public void shutdown() {}

    @Override
    public boolean isShutdown() {
        return false;
    }

    @Override
    public boolean isTerminated() {
        return false;
    }

    @Override
    public boolean awaitTermination(long timeout, TimeUnit unit) {
        return false;
    }
}
