package vn.t3tarot.api.credit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class RaceRunner {

    private static final long TIMEOUT_SECONDS = 60;

    public record Attempt<T>(T value, Throwable error) {

        public boolean succeeded() {
            return error == null;
        }
    }

    private RaceRunner() {
    }

    public static <T> List<Attempt<T>> race(List<Callable<T>> tasks) throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        try {
            List<Future<Attempt<T>>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        return new Attempt<>(task.call(), null);
                    } catch (Exception ex) {
                        return new Attempt<>(null, ex);
                    }
                }));
            }
            if (!ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("workers did not start in time");
            }
            start.countDown();
            List<Attempt<T>> attempts = new ArrayList<>();
            for (Future<Attempt<T>> future : futures) {
                try {
                    attempts.add(future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
                } catch (ExecutionException | TimeoutException ex) {
                    throw new IllegalStateException("race worker failed", ex);
                }
            }
            return attempts;
        } finally {
            executor.shutdownNow();
        }
    }
}
