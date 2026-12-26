/**
 * Copyright (c) 2010-2023 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.automation.jrule.internal.handler;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.automation.jrule.exception.JRuleRuntimeException;
import org.openhab.automation.jrule.internal.JRuleLog;
import org.openhab.automation.jrule.internal.engine.JRuleEngine;
import org.openhab.automation.jrule.internal.engine.excutioncontext.JRuleExecutionContext;
import org.openhab.automation.jrule.internal.engine.excutioncontext.JRuleLocalTimerExecutionContext;
import org.openhab.automation.jrule.rules.JRule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

/**
 * The {@link JRuleTimerHandler} handles all things with internal rule timers
 *
 * @author Robert Delbrück - Initial contribution
 */
public class JRuleTimerHandler {
    private static final Logger logger = LoggerFactory.getLogger(JRuleTimerHandler.class);
    public static final String LOCK_PREFIX = "$LOCK$-";
    private static final ExecutorService executorService = Executors
            .newCachedThreadPool(target -> new Thread(target, "jrule-timer"));

    // after executorService: static initializers run in textual order, so a constructor that ever
    // comes to touch the pool would see it as null from here
    private static final JRuleTimerHandler INSTANCE = new JRuleTimerHandler();

    public static JRuleTimerHandler get() {
        return INSTANCE;
    }

    private final CopyOnWriteArrayList<JRuleTimer> timers = new CopyOnWriteArrayList<>();

    private JRuleTimerHandler() {
    }

    public synchronized JRuleTimer createOrReplaceTimer(@Nullable final String timerName, Duration delay,
            Consumer<JRuleTimer> function, @Nullable JRuleExecutionContext context) {
        final String newTimerName = Optional.ofNullable(timerName).orElse(UUID.randomUUID().toString());
        cancelTimer(newTimerName);
        return createTimer(newTimerName, delay, function, context);
    }

    public synchronized boolean cancelTimer(@Nullable String timerName) {
        // look them up first: cancel() retires each timer, so they are gone from the registry afterwards
        List<JRuleTimer> cancelled = getTimers(timerName);
        cancelled.forEach(JRuleTimer::cancel);
        return !cancelled.isEmpty();
    }

    public synchronized boolean isTimerRunning(String timerName) {
        boolean noTimerWithName = timers.stream().noneMatch(timer -> timer.name.equals(timerName));
        if (noTimerWithName) {
            return false;
        }
        return timers.stream().filter(timer -> timer.name.equals(timerName))
                .noneMatch(timer -> timer.futures.stream().anyMatch(CompletableFuture::isDone));
    }

    public JRuleTimer createTimer(@Nullable final String timerName, Duration delay, Consumer<JRuleTimer> function,
            @Nullable JRuleExecutionContext context) {
        final String newTimerName = Optional.ofNullable(timerName).orElse(UUID.randomUUID().toString());
        Optional<JRuleTimer> any = timers.stream().filter(timer -> Objects.equals(timer.name, newTimerName)).findAny();
        if (any.isPresent()) {
            JRuleLog.debug(logger, any.get().getLogName(), "Timer '{}' already running", newTimerName);
            return any.get();
        }

        CompletableFuture<?> future = delayedExecution(delay);
        JRuleTimer timer = new JRuleTimer(newTimerName, function, future,
                context != null ? context : getCurrentContext(), delay);
        timers.add(timer);

        JRuleLog.debug(logger, timer.getLogName(), "Start timer '{}' with delay: {}", newTimerName, delay);
        future.thenAccept(s -> executorService.submit(() -> invokeTimerInternal(timer, function, false)));
        return timer;
    }

    public synchronized JRuleTimer createOrReplaceRepeatingTimer(@Nullable final String timerName, Duration delay,
            int numberOfRepeats, Consumer<JRuleTimer> function, @Nullable JRuleExecutionContext context) {
        final String newTimerName = Optional.ofNullable(timerName).orElse(UUID.randomUUID().toString());
        cancelTimer(newTimerName);
        return createRepeatingTimer(newTimerName, delay, numberOfRepeats, function, context);
    }

    public synchronized JRuleTimer createRepeatingTimer(@Nullable String timerName, Duration delay, int numberOfRepeats,
            Consumer<JRuleTimer> function, @Nullable JRuleExecutionContext context) {
        final String newTimerName = Optional.ofNullable(timerName).orElse(UUID.randomUUID().toString());
        Optional<JRuleTimer> any = timers.stream().filter(timer -> timer.name.equals(newTimerName)).findAny();
        if (any.isPresent()) {
            return any.get();
        }

        List<CompletableFuture<?>> newTimers = Stream.iterate(0, i -> i + 1).limit(numberOfRepeats)
                .map(i -> delayedExecution(delay.multipliedBy(i).plus(delay))).collect(Collectors.toList());
        JRuleTimer timer = new JRuleTimer(newTimerName, function, newTimers,
                context != null ? context : getCurrentContext(), delay);
        timers.add(timer);
        logger.trace("added repeating timers '{}': {}", newTimerName, newTimers.size());
        getTimers(newTimerName);

        newTimers.forEach(future -> future
                .thenAccept(s -> executorService.submit(() -> invokeTimerInternal(timer, function, false))));
        return timer;
    }

    public boolean isTimeLocked(String lockName) {
        return getTimers(LOCK_PREFIX + lockName).size() > 0;
    }

    public boolean getTimeLock(String lockName, Duration duration) {
        if (isTimeLocked(lockName)) {
            return false;
        }
        CompletableFuture<?> future = delayedExecution(duration);
        future.thenRun(() -> removeTimer(LOCK_PREFIX + lockName)).thenRun(() -> JRuleLog.info(logger,
                getCurrentContext().getLogName(), String.format("Timer '%s' completed! Releasing lock", lockName)));
        timers.add(new JRuleTimer(LOCK_PREFIX + lockName, null, future, getCurrentContext(), duration));
        return true;
    }

    private static JRuleExecutionContext getCurrentContext() {
        return JRule.JRULE_EXECUTION_CONTEXT.get();
    }

    public synchronized List<JRuleTimer> getTimers(String timerName) {
        List<JRuleTimer> list = timers.stream().filter(timer -> timer.name.equals(timerName))
                .collect(Collectors.toList());
        logger.trace("timers for name '{}': {}", timerName, list.size());
        return list;
    }

    /**
     * @param rethrow whether exceptions the scheduled path only logs are passed on to the caller instead, so that
     *            {@link JRuleTimer#invoke()} can rethrow them
     */
    private void invokeTimerInternal(JRuleTimer timer, Consumer<JRuleTimer> runnable, boolean rethrow) {
        try {
            JRule.JRULE_EXECUTION_CONTEXT.set(new JRuleLocalTimerExecutionContext(timer.context, timer.name));
            JRuleLog.debug(logger, timer.context.getLogName(), "Invoking timer from context: {}", timer.context);

            JRuleLog.debug(logger, timer.context.getLogName(), "setting mdc tags: {}", timer.context.getLoggingTags());
            MDC.put(JRuleEngine.MDC_KEY_RULE, timer.context.getLogName());
            MDC.put(JRuleEngine.MDC_KEY_TIMER, timer.name);
            Arrays.stream(timer.context.getLoggingTags()).forEach(s -> MDC.put(s, s));
            runnable.accept(timer);
        } catch (IllegalArgumentException | SecurityException e) {
            if (rethrow) {
                throw e;
            }
            JRuleLog.error(logger, timer.context.getLogName(), "Error {}", ExceptionUtils.getStackTrace(e));
        } finally {
            Arrays.stream(timer.context.getLoggingTags()).forEach(MDC::remove);
            MDC.remove(JRuleEngine.MDC_KEY_RULE);
            MDC.remove(JRuleEngine.MDC_KEY_TIMER);
            logger.debug("Removing thread local after rule completion");
            if (timer.isDone()) {
                // Remove only this instance: the callback may have registered a successor under the same name
                // (e.g. via rescheduleTimer), which must stay registered so it can be found and cancelled
                timers.remove(timer);
            }
            JRule.JRULE_EXECUTION_CONTEXT.remove();
        }
    }

    private synchronized void removeTimer(String timerName) {
        logger.trace("remove timer: '{}'", timerName);
        timers.removeIf(timer -> timer.name.equals(timerName));
    }

    private CompletableFuture<?> delayedExecution(Duration delay) {
        Executor delayedExecutor = CompletableFuture.delayedExecutor(delay.toMillis(), TimeUnit.MILLISECONDS,
                executorService);
        return CompletableFuture.supplyAsync(() -> null, delayedExecutor);
    }

    public void cancelAll() {
        this.timers.forEach(jRuleTimer -> cancelTimer(jRuleTimer.name));
    }

    public final class JRuleTimer {
        private final Duration delay;
        private final String name;
        private final List<CompletableFuture<?>> futures;

        private final JRuleExecutionContext context;
        private Consumer<JRuleTimer> function;
        // set by cancel(): cancelling a future that has already completed leaves no trace on the future itself
        private volatile boolean cancelled;

        public JRuleTimer(String name, Consumer<JRuleTimer> function, CompletableFuture<?> future,
                JRuleExecutionContext context, Duration delay) {
            this.name = name;
            this.function = function;
            this.futures = List.of(future);
            this.context = context;
            this.delay = delay;
        }

        public JRuleTimer(String name, Consumer<JRuleTimer> function, List<CompletableFuture<?>> futures,
                JRuleExecutionContext context, Duration delay) {
            this.name = name;
            this.function = function;
            this.futures = futures;
            this.context = context;
            this.delay = delay;
        }

        public void cancel() {
            this.cancelled = true;
            logger.debug("before: {}", futures);
            this.futures.forEach(future -> future.cancel(false));
            logger.debug("after: {}", futures);
            // a cancelled timer never fires again, so nothing else would retire it. Remove only this instance: a
            // newer timer registered under the same name has to stay registered
            timers.remove(this);
        }

        public String getLogName() {
            return String.format("%s / %s", this.context.getLogName(), this.name);
        }

        public boolean isRunning() {
            return futures.stream().anyMatch(future -> !future.isDone());
        }

        public JRuleTimerHandler.JRuleTimer createTimerAfter(@Nullable String timerName, Duration delay,
                Consumer<JRuleTimer> function) {
            return JRuleTimerHandler.this.createTimer(timerName, delay.plus(this.delay), function, context);
        }

        public JRuleTimerHandler.JRuleTimer createTimerAfter(Duration delay, Consumer<JRuleTimer> function) {
            return JRuleTimerHandler.this.createTimer(null, delay.plus(this.delay), function, context);
        }

        public JRuleTimerHandler.JRuleTimer createOrReplaceTimerAfter(@Nullable String timerName, Duration delay,
                Consumer<JRuleTimer> function) {
            return JRuleTimerHandler.this.createOrReplaceTimer(timerName, delay.plus(this.delay), function, context);
        }

        public JRuleTimerHandler.JRuleTimer createOrReplaceRepeatingTimerAfter(@Nullable String timerName,
                Duration delay, int numberOfRepeats, Consumer<JRuleTimer> function) {
            return JRuleTimerHandler.this.createOrReplaceRepeatingTimer(timerName, delay.plus(this.delay),
                    numberOfRepeats, function, context);
        }

        public JRuleTimerHandler.JRuleTimer createRepeatingTimerAfter(@Nullable String timerName, Duration delay,
                int numberOfRepeats, Consumer<JRuleTimer> function) {
            return JRuleTimerHandler.this.createRepeatingTimer(timerName, delay.plus(this.delay), numberOfRepeats,
                    function, context);
        }

        public JRuleTimerHandler.JRuleTimer createRepeatingTimerAfter(Duration delay, int numberOfRepeats,
                Consumer<JRuleTimer> function) {
            return JRuleTimerHandler.this.createRepeatingTimer(null, delay.plus(this.delay), numberOfRepeats, function,
                    context);
        }

        public JRuleTimerHandler.JRuleTimer rescheduleTimer(Duration delay) {
            return JRuleTimerHandler.this.createOrReplaceTimer(this.name, delay, this.function, context);
        }

        /**
         * Runs the timer's function now instead of waiting for the delay to pass, and returns once it has finished.
         * The pending invocation is left alone, so a timer that has not fired yet still fires at its scheduled time.
         * <p>
         * This is meant for rule tests, which would otherwise have to sleep through the delay (see
         * {@code JRuleTestBase.invokeTimer} in jrule-test). It must not be called from a rule or from a timer
         * function: there it is rejected, since a function invoking another timer, directly or along a chain, would
         * block one more timer thread on each step.
         * <p>
         * The function runs on a timer thread, under its own execution context - the same one the scheduled
         * invocation gets.
         * <p>
         * A timer that has been cancelled is not invoked: its function does not run, and a warning is logged instead.
         * A timer that has already fired can still be invoked, as long as it has not been cancelled since. Unlike on
         * the scheduled path, where they are only logged or dropped, exceptions from the function reach the caller:
         * an {@link Error} (such as a failing assertion) is rethrown as it is, anything else wrapped in a
         * {@link JRuleRuntimeException}.
         * <p>
         * The function is not serialized against the scheduled invocation: invoking a timer shortly before it is due
         * can run the function twice at the same time, on two threads.
         *
         * @return this timer
         * @throws JRuleRuntimeException if called from a rule or a timer function, if the timer has no function (a
         *             time lock) or no execution context, if the function throws, or if the calling thread is
         *             interrupted while waiting; the function may then still be running, and the thread's interrupt
         *             flag stays set
         */
        public JRuleTimerHandler.JRuleTimer invoke() {
            if (getCurrentContext() != null) {
                // rules and timer functions run with an execution context, a test calling in from outside does not
                throw new JRuleRuntimeException(String.format(
                        "Timer '%s' cannot be invoked from a rule or a timer function, invoke() is meant for tests",
                        this.name));
            }
            if (this.function == null) {
                // time locks are registered as timers without a function, see getTimeLock
                throw new JRuleRuntimeException(
                        String.format("Timer '%s' has no function to invoke, time locks cannot be invoked", this.name));
            }
            if (this.cancelled) {
                // whoever cancelled it meant its function not to run any more
                JRuleLog.warn(logger, this.name, "Timer '{}' has been cancelled, not invoking it", this.name);
                return this;
            }
            if (this.context == null) {
                // invokeTimerInternal runs the function under this context and cannot do without it
                throw new JRuleRuntimeException(
                        String.format("Timer '%s' has no execution context, it cannot be invoked", this.name));
            }
            try {
                executorService.submit(() -> invokeTimerInternal(this, this.function, true)).get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                // do not return as if the function had finished: it may still be running on the timer thread
                throw new JRuleRuntimeException(
                        String.format("Interrupted while waiting for timer '%s' to finish", this.name), e);
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                if (cause instanceof Error error) {
                    // keep a failing assertion a failing assertion
                    throw error;
                }
                throw new JRuleRuntimeException(String.format("Timer '%s' failed: %s", this.name, cause), cause);
            }
            return this;
        }

        public boolean isDone() {
            return futures.stream().allMatch(CompletableFuture::isDone);
        }
    }
}
