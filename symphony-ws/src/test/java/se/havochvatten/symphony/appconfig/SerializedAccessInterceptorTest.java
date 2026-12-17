package se.havochvatten.symphony.appconfig;

import jakarta.interceptor.InvocationContext;
import org.junit.Test;
import se.havochvatten.symphony.exception.SerializedAccessTimeoutException;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Callable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class SerializedAccessInterceptorTest {
    static class ServiceA {}
    static class ServiceB {}
    /** Named like the subclasses Weld generates, so the lock key must resolve to ServiceC. */
    static class ServiceC {}
    static class ServiceC$Proxy$_$$_WeldSubclass extends ServiceC {}
    /** Named like the subclasses Quarkus ArC generates. */
    static class ServiceD {}
    static class ServiceD_Subclass extends ServiceD {}

    private static InvocationContext context(Object target, Callable<Object> proceed) throws Exception {
        InvocationContext ctx = mock(InvocationContext.class);
        when(ctx.getTarget()).thenReturn(target);
        when(ctx.proceed()).thenAnswer(inv -> proceed.call());
        return ctx;
    }

    @Test
    public void secondCallerWaitsForFirst() throws Exception {
        var interceptor = new SerializedAccessInterceptor(Duration.ofSeconds(5));
        List<String> events = new CopyOnWriteArrayList<>();
        var firstHolds = new CountDownLatch(1);
        var target = new ServiceA();

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Object> first = pool.submit(() -> interceptor.serialize(context(target, () -> {
                events.add("first-start");
                firstHolds.countDown();
                Thread.sleep(300);
                events.add("first-end");
                return null;
            })));

            assertEquals(true, firstHolds.await(5, TimeUnit.SECONDS));
            interceptor.serialize(context(target, () -> {
                events.add("second-start");
                return null;
            }));
            first.get(5, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertEquals(List.of("first-start", "first-end", "second-start"), events);
    }

    @Test
    public void timesOutWithSerializedAccessTimeoutException() throws Exception {
        var interceptor = new SerializedAccessInterceptor(Duration.ofMillis(100));
        var firstHolds = new CountDownLatch(1);
        var target = new ServiceA();

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Object> first = pool.submit(() -> interceptor.serialize(context(target, () -> {
                firstHolds.countDown();
                Thread.sleep(500);
                return null;
            })));

            assertEquals(true, firstHolds.await(5, TimeUnit.SECONDS));
            assertThrows(SerializedAccessTimeoutException.class,
                () -> interceptor.serialize(context(target, () -> "never runs")));
            first.get(5, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    public void sameThreadCanReenter() throws Exception {
        var interceptor = new SerializedAccessInterceptor(Duration.ofMillis(100));
        var target = new ServiceA();

        Object result = interceptor.serialize(context(target,
            () -> interceptor.serialize(context(target, () -> "inner"))));

        assertEquals("inner", result);
    }

    @Test
    public void differentClassesDoNotBlockEachOther() throws Exception {
        var interceptor = new SerializedAccessInterceptor(Duration.ofMillis(100));
        var aHolds = new CountDownLatch(1);
        var bDone = new CountDownLatch(1);

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Object> a = pool.submit(() -> interceptor.serialize(context(new ServiceA(), () -> {
                aHolds.countDown();
                // Holds A's lock until B has finished, so B can only finish if it is not blocked by A.
                return bDone.await(5, TimeUnit.SECONDS);
            })));

            assertEquals(true, aHolds.await(5, TimeUnit.SECONDS));
            Object b = interceptor.serialize(context(new ServiceB(), () -> "b"));
            bDone.countDown();

            assertEquals("b", b);
            assertEquals(true, a.get(5, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    public void generatedSubclassSharesLockWithItsRealClass() throws Exception {
        assertSharesLock(new ServiceC(), new ServiceC$Proxy$_$$_WeldSubclass());
        assertSharesLock(new ServiceD_Subclass(), new ServiceD());
    }

    private static void assertSharesLock(Object holder, Object waiter) throws Exception {
        var interceptor = new SerializedAccessInterceptor(Duration.ofMillis(100));
        var holds = new CountDownLatch(1);

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Object> first = pool.submit(() -> interceptor.serialize(context(holder, () -> {
                holds.countDown();
                Thread.sleep(500);
                return null;
            })));

            assertEquals(true, holds.await(5, TimeUnit.SECONDS));
            assertThrows(SerializedAccessTimeoutException.class,
                () -> interceptor.serialize(context(waiter, () -> "never runs")));
            first.get(5, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }
}
