package com.owenbard.backcountry_wilds.core;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Helper threads for large regional builds (river courses, their lakes) that chunk workers would
 * otherwise build one after another while every other worker waits on them.
 *
 * <p>Only pure work goes here, so results never depend on which thread ran it or when. A task is
 * claimed exactly once: if no helper has started it by the time its result is needed, the thread
 * asking runs it itself. Nothing ever waits on a task that is still queued, so helpers can never
 * deadlock the caller, and a busy or missing pool only costs the parallelism.
 */
public final class RegionalWork {
    private static final ExecutorService POOL;
    static {
        // Every helper keeps its own per-worker terrain caches while it lives, so the pool stays small and
        // its threads exit when idle; past six threads the extra memory bought little.
        int threads=Math.max(2,Math.min(6,Runtime.getRuntime().availableProcessors()/2));
        var counter=new AtomicInteger();
        var pool=new ThreadPoolExecutor(threads,threads,10,TimeUnit.SECONDS,new LinkedBlockingQueue<>(),task->{
            var thread=new Thread(task,"Backcountry-Regional-"+counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        pool.allowCoreThreadTimeOut(true);
        POOL=pool;
    }
    private RegionalWork(){}

    /** A result that a helper may compute ahead of time; {@link #join} computes it inline otherwise. */
    public static final class Task<T> implements Runnable {
        private final Supplier<T> work;
        private final AtomicBoolean claimed=new AtomicBoolean();
        private final CountDownLatch done=new CountDownLatch(1);
        private T result;
        private Throwable failure;
        Task(Supplier<T> work){this.work=work;}
        @Override public void run() {
            if(!claimed.compareAndSet(false,true))return;
            try { result=work.get(); }
            catch(Throwable t) { failure=t; }
            finally { done.countDown(); }
        }
        public T join() {
            run();
            boolean interrupted=false;
            for(;;) {
                try { done.await(); break; }
                catch(InterruptedException e) { interrupted=true; }
            }
            if(interrupted)Thread.currentThread().interrupt();
            if(failure instanceof RuntimeException r)throw r;
            if(failure instanceof Error e)throw e;
            if(failure!=null)throw new IllegalStateException(failure);
            return result;
        }
    }

    /** Queue work for a helper; call {@link Task#join} for the result. */
    public static <T> Task<T> fork(Supplier<T> work) {
        var task=new Task<>(work);
        try { POOL.execute(task); } catch(RuntimeException rejected) { /* runs inline on join */ }
        return task;
    }

    /** Warm a cache in the background; the caller reads it normally later. Failures are left for that read. */
    public static void prefetch(Runnable work) {
        fork(()->{work.run();return null;});
    }
}
