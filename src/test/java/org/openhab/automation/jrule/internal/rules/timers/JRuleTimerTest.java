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
package org.openhab.automation.jrule.internal.rules.timers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.List;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.openhab.automation.jrule.exception.JRuleRuntimeException;
import org.openhab.automation.jrule.internal.handler.JRuleTimerHandler;
import org.openhab.automation.jrule.internal.rules.JRuleAbstractTest;
import org.openhab.automation.jrule.items.JRuleItemRegistry;
import org.openhab.core.events.Event;
import org.openhab.core.items.ItemNotFoundException;
import org.openhab.core.items.events.ItemCommandEvent;
import org.openhab.core.items.events.ItemEventFactory;
import org.openhab.core.library.items.StringItem;
import org.openhab.core.library.types.StringType;
import org.openhab.core.types.UnDefType;

/**
 * Testcases for rule timers
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleTimerTest extends JRuleAbstractTest {

    @Test
    public void testTimer() throws ItemNotFoundException, InterruptedException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        // Set item state in ItemRegistry
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TRIGGER_ITEM), UnDefType.UNDEF);

        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM, TargetItem.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "timers")));
        verify(rule, times(1)).testTimers();
        Thread.sleep(3000); // Wait for timer inside rule to execute
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "command"));
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "timedCommand"));
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "nestedTimedCommand"));
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "unique timer"));
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "after the other one 3"));
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "timer2 running true"));
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "timer2 done false"));
        assertFalse(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "canceled timer"));
    }

    @Test
    public void testTimerReschedule() throws ItemNotFoundException, InterruptedException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        // Set item state in ItemRegistry
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TRIGGER_ITEM), UnDefType.UNDEF);

        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM, TargetItem.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "reschedule")));
        verify(rule, times(1)).testRescheduleTimers();
        Thread.sleep(1500); // Wait for timer inside rule to execute
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "command"));
        assertTrue(eventPublisher.countCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "timedCommand") >= 2);
    }

    @Test
    public void testRescheduledTimerStaysRegisteredAndCanBeCancelled()
            throws ItemNotFoundException, InterruptedException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TRIGGER_ITEM), UnDefType.UNDEF);

        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM, TargetItem.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "reschedule-endless")));
        verify(rule, times(1)).testRescheduleTimerEndlessly();
        Thread.sleep(1000); // the timer has fired and rescheduled itself a few times
        assertTrue(eventPublisher.countCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "rescheduled") >= 2);
        assertTrue(JRuleTimerHandler.get().isTimerRunning(JRuleTimerTestRules.RESCHEDULING_TIMER),
                "rescheduled timer must still be registered");

        assertTrue(JRuleTimerHandler.get().cancelTimer(JRuleTimerTestRules.RESCHEDULING_TIMER));
        Thread.sleep(400); // let a callback that was already running finish
        long count = eventPublisher.countCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "rescheduled");
        Thread.sleep(1000);
        assertEquals(count, eventPublisher.countCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "rescheduled"),
                "cancelled timer must not fire again");
        assertFalse(JRuleTimerHandler.get().isTimerRunning(JRuleTimerTestRules.RESCHEDULING_TIMER));
    }

    @Test
    public void testRepeatingTimer() throws ItemNotFoundException, InterruptedException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        // Set item state in ItemRegistry
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM_REPEATING), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM_REPEATING_WITH_NAME), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM_REPEATING_WITH_NAME_REPLACED), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TRIGGER_ITEM), UnDefType.UNDEF);

        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM_REPEATING, TargetItem.class);
        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM_REPEATING_WITH_NAME, TargetItem.class);
        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM_REPEATING_WITH_NAME_REPLACED, TargetItem.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "timers-repeating")));
        verify(rule, times(1)).testRepeatingTimers();
        Thread.sleep(3000); // Wait for timer inside rule to execute
        assertTrue(eventPublisher.isLastCommandEvent(JRuleTimerTestRules.TARGET_ITEM_REPEATING_WITH_NAME,
                "repeating-with-name-2"));
        assertTrue(eventPublisher.isLastCommandEvent(JRuleTimerTestRules.TARGET_ITEM_REPEATING_WITH_NAME_REPLACED,
                "repeating-with-name-replaced-5"));
        assertTrue(eventPublisher.isLastCommandEvent(JRuleTimerTestRules.TARGET_ITEM_REPEATING, "repeating-10"));
    }

    @Test
    public void testRepeatingTimerComplex() throws ItemNotFoundException, InterruptedException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        // Set item state in ItemRegistry
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM_REPEATING_WITH_NAME_REPLACED), UnDefType.UNDEF);

        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM_REPEATING_WITH_NAME_REPLACED, TargetItem.class);
        fireEvents(true, List.of(itemCommandEvent(JRuleTimerTestRules.TRIGGER_ITEM, "timers-repeating-complex")));
        Thread.sleep(500);
        fireEvents(true, List.of(itemCommandEvent(JRuleTimerTestRules.TRIGGER_ITEM, "timers-repeating-complex")));
        Thread.sleep(3000); // Wait for timer inside rule to execute
        verify(rule, times(2)).testRepeatingTimersComplex();
        assertEquals(1,
                eventPublisher.getCommandEvents(JRuleTimerTestRules.TARGET_ITEM_REPEATING_WITH_NAME_REPLACED).stream()
                        .filter(c -> ((ItemCommandEvent) c.getEvent()).getItemCommand().toString()
                                .equals("repeating-with-name-replaced-5"))
                        .count());
    }

    @Test
    public void testGetTimedLock() throws ItemNotFoundException, InterruptedException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        // Set item state in ItemRegistry
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TRIGGER_ITEM), UnDefType.UNDEF);

        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM, TargetItem.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "locks")));
        verify(rule, times(1)).testLocks();
        Thread.sleep(3000); // Wait for timer inside rule to execute
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "first: true"));
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "second: false"));
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "third: true"));
    }

    @Test
    public void testDebounce() throws ItemNotFoundException, InterruptedException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        // Set item state in ItemRegistry
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TRIGGER_ITEM), UnDefType.UNDEF);

        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM, TargetItem.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "debounce")));
        Thread.sleep(600);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "debounce")));
        Thread.sleep(600);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "debounce")));
        verify(rule, times(1)).testDebounce();
        Thread.sleep(3000); // Wait for timer inside rule to execute
        assertEquals(1, eventPublisher.countCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "no debounce"));
    }

    @Test
    public void testIsTimerRunning() throws ItemNotFoundException, InterruptedException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        // Set item state in ItemRegistry
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TRIGGER_ITEM), UnDefType.UNDEF);

        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM, TargetItem.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "isTimerRunning")));
        verify(rule, times(1)).testIsTimerRunning();
        Thread.sleep(2000); // Wait for timer inside rule to execute
        assertEquals(1, eventPublisher.countCommandEvent(JRuleTimerTestRules.TARGET_ITEM,
                "isTimerRunning (unknown-timer): false"));
        assertEquals(1, eventPublisher.countCommandEvent(JRuleTimerTestRules.TARGET_ITEM,
                "isTimerRunning (known-timer): true"));
        assertEquals(1, eventPublisher.countCommandEvent(JRuleTimerTestRules.TARGET_ITEM,
                "isTimerRunning (known-timer): false"));
    }

    /**
     * invoke() is meant for tests. A rule calling it is rejected, and the rule's execution context survives the
     * rejected call.
     */
    @Test
    public void testInvokeFromRuleIsRejected() throws ItemNotFoundException {
        JRuleTimerTestRules rule = triggerRule("invoke-from-rule");
        verify(rule, times(1)).testInvokeFromRule();

        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "invoke from rule rejected"));
        assertFalse(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "invoke from rule returned"));
        assertFalse(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "invoked from rule"));
        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "context survived"));
    }

    /**
     * The path a rule test actually takes: it never holds the JRuleTimer the rule created, so it looks the timer up
     * by name and invokes it from outside the rule. This is what JRuleTestBase.invokeTimer does in the jrule-test
     * framework, and the only reason getTimers is public.
     */
    @Test
    public void testInvokeTimerLookedUpByName() throws ItemNotFoundException {
        JRuleTimerTestRules rule = triggerRule("invoke-by-name");
        verify(rule, times(1)).testInvokeTimerByName();

        // the rule scheduled it an hour out and did not invoke it, so nothing has run yet
        assertFalse(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "invoked by name"));

        List<JRuleTimerHandler.JRuleTimer> timers = JRuleTimerHandler.get()
                .getTimers(JRuleTimerTestRules.TIMER_INVOKED_BY_NAME);
        assertEquals(1, timers.size(), "rule should have registered exactly one timer under that name");
        timers.get(0).invoke();

        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "invoked by name"));
        // invoke() runs the function without touching the schedule
        assertTrue(timers.get(0).isRunning(), "the scheduled invocation has to stay pending");
    }

    /**
     * Invoking a stale (cancelled) handle neither runs its function nor touches a newer timer registered under the
     * same name.
     */
    @Test
    public void testInvokeOldHandleKeepsSuccessor() throws ItemNotFoundException {
        JRuleTimerTestRules rule = triggerRule("invoke-old-handle");
        verify(rule, times(1)).testInvokeOldHandle();

        JRuleTimerTestRules.oldHandle.invoke();

        assertFalse(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "old handle invoked"));
        assertTrue(JRuleTimerHandler.get().isTimerRunning(JRuleTimerTestRules.REPLACED_TIMER),
                "the successor has to keep running");
        assertEquals(1, JRuleTimerHandler.get().getTimers(JRuleTimerTestRules.REPLACED_TIMER).size(),
                "the successor has to stay registered");
    }

    /**
     * Whoever cancelled a timer meant its function not to run any more, invoke() included.
     */
    @Test
    public void testInvokeCancelledTimerDoesNothing() throws ItemNotFoundException {
        JRuleTimerTestRules rule = triggerRule("invoke-by-name");
        verify(rule, times(1)).testInvokeTimerByName();

        JRuleTimerHandler.JRuleTimer timer = JRuleTimerHandler.get()
                .getTimers(JRuleTimerTestRules.TIMER_INVOKED_BY_NAME).get(0);
        timer.cancel();
        timer.invoke();

        assertFalse(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "invoked by name"));
        // cancelling through the handle has to retire the timer, or cancelled timers pile up in the registry
        assertTrue(JRuleTimerHandler.get().getTimers(JRuleTimerTestRules.TIMER_INVOKED_BY_NAME).isEmpty(),
                "a cancelled timer must not stay registered");
    }

    /**
     * Cancelling a future that has already completed leaves no trace on it, so a timer cancelled after it has fired
     * must still count as cancelled.
     */
    @Test
    public void testInvokeTimerCancelledAfterFiringDoesNothing() throws ItemNotFoundException {
        JRuleTimerTestRules rule = triggerRule("invoke-fired");
        verify(rule, times(1)).testInvokeFiredTimer();

        Awaitility.await().atMost(Duration.ofSeconds(5))
                .until(() -> eventPublisher.countCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "fired timer ran") == 1);
        JRuleTimerHandler.JRuleTimer timer = JRuleTimerTestRules.firedHandle;
        timer.cancel();
        timer.invoke();

        assertEquals(1, eventPublisher.countCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "fired timer ran"),
                "invoke() must not run a timer cancelled after it fired");
    }

    /**
     * A timer function must not invoke a timer, not even through a fresh handle of its own (rescheduleTimer returns a
     * new instance): each nested call would block one more timer thread.
     */
    @Test
    public void testInvokeFromOwnFunctionIsRejected() throws ItemNotFoundException {
        JRuleTimerTestRules rule = triggerRule("invoke-self");
        verify(rule, times(1)).testSelfInvokingTimer();

        JRuleTimerHandler.get().getTimers(JRuleTimerTestRules.SELF_INVOKING_TIMER).get(0).invoke();

        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "self invoke rejected"));
        assertFalse(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "self invoke returned"));
    }

    /**
     * Two timers invoking each other would block timer threads without end, so a timer function must not invoke
     * another timer either.
     */
    @Test
    public void testInvokeOtherTimerFromFunctionIsRejected() throws ItemNotFoundException {
        JRuleTimerTestRules rule = triggerRule("invoke-other");
        verify(rule, times(1)).testTimerInvokingOtherTimer();

        JRuleTimerHandler.get().getTimers(JRuleTimerTestRules.INVOKING_OTHER_TIMER).get(0).invoke();

        assertTrue(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "other invoke rejected"));
        assertFalse(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "other invoke returned"));
        assertFalse(eventPublisher.hasCommandEvent(JRuleTimerTestRules.TARGET_ITEM, "other timer invoked"));
    }

    /**
     * A test invoking a timer has to see the function fail, or a broken callback lets the test pass.
     */
    @Test
    public void testInvokeRethrowsExceptionsFromFunction() throws ItemNotFoundException {
        JRuleTimerTestRules rule = triggerRule("invoke-throwing");
        verify(rule, times(1)).testThrowingTimers();

        JRuleRuntimeException illegalState = Assertions.assertThrows(JRuleRuntimeException.class,
                () -> JRuleTimerHandler.get().getTimers(JRuleTimerTestRules.TIMER_THROWING_ILLEGAL_STATE).get(0)
                        .invoke());
        assertTrue(illegalState.getCause() instanceof IllegalStateException, String.valueOf(illegalState.getCause()));

        JRuleRuntimeException illegalArgument = Assertions.assertThrows(JRuleRuntimeException.class,
                () -> JRuleTimerHandler.get().getTimers(JRuleTimerTestRules.TIMER_THROWING_ILLEGAL_ARGUMENT).get(0)
                        .invoke());
        assertTrue(illegalArgument.getCause() instanceof IllegalArgumentException,
                String.valueOf(illegalArgument.getCause()));

        AssertionError assertion = Assertions.assertThrows(AssertionError.class,
                () -> JRuleTimerHandler.get().getTimers(JRuleTimerTestRules.TIMER_FAILING_ASSERTION).get(0).invoke());
        assertEquals("assertion in callback", assertion.getMessage());
    }

    /**
     * A timer created outside a rule thread can end up without an execution context. invoke() has to say so instead
     * of failing with a NullPointerException.
     */
    @Test
    public void testInvokeWithoutContextIsRejected() {
        String name = "timer-without-context";
        // the test thread carries no execution context, and createRepeatingTimer does not need one
        JRuleTimerHandler.JRuleTimer timer = JRuleTimerHandler.get().createRepeatingTimer(name, Duration.ofHours(1), 1,
                t -> {
                }, null);
        try {
            JRuleRuntimeException e = Assertions.assertThrows(JRuleRuntimeException.class, timer::invoke);
            assertTrue(e.getMessage().contains("no execution context"), e.getMessage());
        } finally {
            timer.cancel();
        }
        assertTrue(JRuleTimerHandler.get().getTimers(name).isEmpty(), "a cancelled timer must not stay registered");
    }

    /**
     * An interrupted caller must not get a normal return, as if the function had finished.
     */
    @Test
    public void testInvokeInterrupted() throws ItemNotFoundException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TRIGGER_ITEM), UnDefType.UNDEF);

        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM, TargetItem.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "invoke-by-name")));
        verify(rule, times(1)).testInvokeTimerByName();
        JRuleTimerHandler.JRuleTimer timer = JRuleTimerHandler.get()
                .getTimers(JRuleTimerTestRules.TIMER_INVOKED_BY_NAME).get(0);

        Thread.currentThread().interrupt();
        try {
            JRuleRuntimeException e = Assertions.assertThrows(JRuleRuntimeException.class, timer::invoke);
            assertTrue(e.getCause() instanceof InterruptedException, String.valueOf(e.getCause()));
            assertTrue(Thread.currentThread().isInterrupted(), "interrupt flag has to stay set");
        } finally {
            // do not leak the interrupt into the next test
            Thread.interrupted();
        }
    }

    @Test
    public void testInvokeRejectsTimeLock() throws ItemNotFoundException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TRIGGER_ITEM), UnDefType.UNDEF);

        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM, TargetItem.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", "long-lock")));
        verify(rule, times(1)).testLongLock();

        // getTimers hands out time locks too, and those carry no function - invoking one has to say so
        List<JRuleTimerHandler.JRuleTimer> locks = JRuleTimerHandler.get()
                .getTimers(JRuleTimerHandler.LOCK_PREFIX + JRuleTimerTestRules.LONG_LOCK);
        assertEquals(1, locks.size());
        JRuleRuntimeException e = Assertions.assertThrows(JRuleRuntimeException.class, () -> locks.get(0).invoke());
        assertTrue(e.getMessage().contains("time locks cannot be invoked"), e.getMessage());
    }

    private JRuleTimerTestRules triggerRule(String to) throws ItemNotFoundException {
        JRuleTimerTestRules rule = initRule(JRuleTimerTestRules.class);
        registerItem(new StringItem(JRuleTimerTestRules.TARGET_ITEM), UnDefType.UNDEF);
        registerItem(new StringItem(JRuleTimerTestRules.TRIGGER_ITEM), UnDefType.UNDEF);
        JRuleItemRegistry.get(JRuleTimerTestRules.TARGET_ITEM, TargetItem.class);
        fireEvents(false, List.of(itemChangeEvent(JRuleTimerTestRules.TRIGGER_ITEM, "nothing", to)));
        return rule;
    }

    private Event itemChangeEvent(String item, String from, String to) {
        return ItemEventFactory.createStateChangedEvent(item, new StringType(to), new StringType(from), null, null);
    }

    private Event itemCommandEvent(String item, String to) {
        return ItemEventFactory.createCommandEvent(item, new StringType(to));
    }
}
