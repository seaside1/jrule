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

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.openhab.automation.jrule.exception.JRuleRuntimeException;
import org.openhab.automation.jrule.internal.handler.JRuleTimerHandler;
import org.openhab.automation.jrule.items.JRuleStringItem;
import org.openhab.automation.jrule.rules.JRule;
import org.openhab.automation.jrule.rules.JRuleDebounce;
import org.openhab.automation.jrule.rules.JRuleLogName;
import org.openhab.automation.jrule.rules.JRuleName;
import org.openhab.automation.jrule.rules.JRuleWhenItemChange;
import org.openhab.automation.jrule.rules.JRuleWhenItemReceivedCommand;

/**
 * Rule used in testcase JRuleTimerTest
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleTimerTestRules extends JRule {

    public static final String TRIGGER_ITEM = "triggerItem";
    public static final String TARGET_ITEM = "targetItem";
    public static final String RESCHEDULING_TIMER = "rescheduling-timer";
    public static final String TIMER_INVOKED_BY_NAME = "invoked-by-name-timer";
    public static final String LONG_LOCK = "long-lock";
    public static final String REPLACED_TIMER = "replaced-timer";
    public static final String SELF_INVOKING_TIMER = "self-invoking-timer";
    public static final String CANCELLED_TIMER = "cancelled-timer";
    public static final String TARGET_ITEM_REPEATING = "repeating";
    public static final String TARGET_ITEM_REPEATING_WITH_NAME = "repeating-with-name";
    public static final String TARGET_ITEM_REPEATING_WITH_NAME_REPLACED = "repeating-with-name-replaced";

    @JRuleName("Rule name")
    @JRuleLogName("Rule log name")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "timers")
    public void testTimers() {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);
        stringItem.sendCommand("command");
        cancelTimer("NON_EXISTING_TIMER");
        createOrReplaceTimer("CREATE_OR_REPLACE_TIMER", Duration.ofSeconds(1),
                t -> logInfo("Replaced timer completed"));
        createTimer(null, Duration.ofSeconds(1), t -> {
            logInfo("log something");
            stringItem.sendCommand("unique timer");
        });

        JRuleTimerHandler.JRuleTimer timer = createTimer("TimerName", Duration.ofMillis(500), t -> {
            stringItem.sendCommand("timedCommand");
            createTimer("NestedTimer", Duration.ofMillis(500), t2 -> {
                stringItem.sendCommand("nestedTimedCommand");
            });
        });
        stringItem.sendCommand("timer2 running " + timer.isRunning());
        stringItem.sendCommand("timer2 done " + timer.isDone());

        final AtomicInteger chainedCounter = new AtomicInteger(0);
        createTimer("inner-1", Duration.ofSeconds(1), t -> {
            logInfo("calling inner-1");
            chainedCounter.incrementAndGet();
        }).createTimerAfter("inner-2", Duration.ofMillis(500), t -> {
            logInfo("calling inner-2");
            chainedCounter.incrementAndGet();
        }).createTimerAfter("inner-3", Duration.ofMillis(200), t -> {
            logInfo("calling inner-3");
            stringItem.sendCommand("after the other one " + chainedCounter.incrementAndGet());
        });

        JRuleTimerHandler.JRuleTimer canceledTimer = createTimer(null, Duration.ofSeconds(1),
                t -> stringItem.sendCommand("canceled timer"));
        canceledTimer.cancel();
    }

    @JRuleName("Reschedule Timer Endlessly")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "reschedule-endless")
    public void testRescheduleTimerEndlessly() {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);
        createTimer(RESCHEDULING_TIMER, Duration.ofMillis(300), t -> {
            stringItem.sendCommand("rescheduled");
            t.rescheduleTimer(Duration.ofMillis(300));
        });
    }

    @JRuleName("Reschedule Timer")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "reschedule")
    public void testRescheduleTimers() {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);
        stringItem.sendCommand("command");

        createTimer("TimerName", Duration.ofMillis(500), t -> {
            stringItem.sendCommand("timedCommand");
            t.rescheduleTimer(Duration.ofMillis(500));
        });
    }

    @JRuleName("Repeating Timers")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "timers-repeating")
    public void testRepeatingTimers() {
        JRuleStringItem repeatingItem = JRuleStringItem.forName(TARGET_ITEM_REPEATING);
        JRuleStringItem repeatingWithNameItem = JRuleStringItem.forName(TARGET_ITEM_REPEATING_WITH_NAME);
        JRuleStringItem repeatingWithNameReplacedItem = JRuleStringItem
                .forName(TARGET_ITEM_REPEATING_WITH_NAME_REPLACED);

        // with name
        final AtomicInteger repeatingWithNameCounter = new AtomicInteger(0);
        createRepeatingTimer("repeating-with-name", Duration.ofMillis(500), 2, t -> repeatingWithNameItem
                .sendCommand("repeating-with-name-" + repeatingWithNameCounter.incrementAndGet()));
        final AtomicInteger repeatingWithNameReplacedCounter = new AtomicInteger(0);
        createOrReplaceRepeatingTimer("repeating-with-name-replaced", Duration.ofMillis(200), 5,
                t -> repeatingWithNameReplacedItem.sendCommand(
                        "repeating-with-name-replaced-" + repeatingWithNameReplacedCounter.incrementAndGet()));

        // without name
        final AtomicInteger repeatingCounter = new AtomicInteger(0);
        createRepeatingTimer(Duration.ofMillis(100), 10,
                t -> repeatingItem.sendCommand("repeating-" + repeatingCounter.incrementAndGet()));
    }

    @JRuleName("Repeating Timers")
    @JRuleWhenItemReceivedCommand(item = TRIGGER_ITEM, command = "timers-repeating-complex")
    public void testRepeatingTimersComplex() {
        final AtomicInteger counter = new AtomicInteger(0);

        JRuleStringItem repeatingWithNameReplacedItem = JRuleStringItem
                .forName(TARGET_ITEM_REPEATING_WITH_NAME_REPLACED);

        final String TIMER_NAME = "repeating-with-name-replaced";
        createOrReplaceRepeatingTimer(TIMER_NAME, Duration.ofMillis(200), 5,
                t -> repeatingWithNameReplacedItem.sendCommand(TIMER_NAME + "-" + counter.incrementAndGet()));
    }

    @JRuleName("Rule name")
    @JRuleLogName("Rule log name")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "locks")
    public void testLocks() throws InterruptedException {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);

        boolean first = getTimeLock("MyLock", Duration.ofSeconds(1));
        stringItem.sendCommand("first: " + first);

        boolean second = getTimeLock("MyLock", Duration.ofSeconds(1));
        stringItem.sendCommand("second: " + second);

        Thread.sleep(1100);

        boolean third = getTimeLock("MyLock", Duration.ofSeconds(1));
        stringItem.sendCommand("third: " + third);
    }

    @JRuleDebounce(value = 1500, unit = ChronoUnit.MILLIS)
    @JRuleName("Rule name")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "debounce")
    public void testDebounce() throws InterruptedException {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);
        stringItem.sendCommand("no debounce");
    }

    @JRuleName("Rule name")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "isTimerRunning")
    public void testIsTimerRunning() throws InterruptedException {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);
        String timerUnknown = "unknown-timer";
        String timerKnown = "known-timer";

        stringItem.sendCommand("isTimerRunning (" + timerUnknown + "): " + isTimerRunning(timerUnknown));

        createTimer(timerKnown, Duration.ofSeconds(1), t -> {
            // do just nothing, just run...
        });
        stringItem.sendCommand("isTimerRunning (known-timer): " + isTimerRunning(timerKnown));
        Thread.sleep(1100);
        stringItem.sendCommand("isTimerRunning (known-timer): " + isTimerRunning(timerKnown));
    }

    @JRuleName("Rule name")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "long-lock")
    public void testLongLock() {
        // held long enough that the test can still find it, unlike the short-lived locks in testLocks
        getTimeLock(LONG_LOCK, Duration.ofHours(1));
    }

    @JRuleName("Rule name")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "invoke-by-name")
    public void testInvokeTimerByName() {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);
        // scheduled far out and deliberately not invoked here - the test looks it up and invokes it
        createTimer(TIMER_INVOKED_BY_NAME, Duration.ofHours(1), t -> stringItem.sendCommand("invoked by name"));
    }

    @JRuleName("Rule name")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "invoke-old-handle")
    public void testInvokeOldHandle() {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);
        JRuleTimerHandler.JRuleTimer oldTimer = createTimer(REPLACED_TIMER, Duration.ofHours(1),
                t -> stringItem.sendCommand("old handle invoked"));
        // cancels oldTimer and registers a successor under the same name
        createOrReplaceTimer(REPLACED_TIMER, Duration.ofHours(1), t -> {
        });
        // oldTimer is cancelled, so invoking it must neither run its function nor touch the successor
        oldTimer.invoke();
        stringItem.sendCommand("successor running: " + isTimerRunning(REPLACED_TIMER));
    }

    @JRuleName("Rule name")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "invoke-cancelled")
    public void testInvokeCancelledTimer() {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);
        JRuleTimerHandler.JRuleTimer timer = createTimer(CANCELLED_TIMER, Duration.ofHours(1),
                t -> stringItem.sendCommand("cancelled timer invoked"));
        timer.cancel();
        timer.invoke();
        stringItem.sendCommand("invoke on cancelled timer returned");
    }

    @JRuleName("Rule name")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "invoke-self")
    public void testSelfInvokingTimer() {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);
        // deliberately not invoked here - the test looks it up and invokes it
        createTimer(SELF_INVOKING_TIMER, Duration.ofHours(1), t -> {
            try {
                t.invoke();
                stringItem.sendCommand("self invoke returned");
            } catch (JRuleRuntimeException e) {
                stringItem.sendCommand("self invoke rejected");
            }
        });
    }

    @JRuleName("Rule name")
    @JRuleWhenItemChange(item = TRIGGER_ITEM, to = "invoke")
    public void testInvokeTimer() {
        JRuleStringItem stringItem = JRuleStringItem.forName(TARGET_ITEM);

        JRuleTimerHandler.JRuleTimer timer = createTimer("invoked-timer", Duration.ofHours(1),
                t -> stringItem.sendCommand("invoked"));
        stringItem.sendCommand("still running before invoke: " + timer.isRunning());
        timer.invoke();
        stringItem.sendCommand("still running after invoke: " + timer.isRunning());
        // the execution context has to survive invoke(), or everything after it in the rule breaks
        createTimer("after-invoke", Duration.ofHours(1), t -> {
        });
        stringItem.sendCommand("context survived");
    }
}
