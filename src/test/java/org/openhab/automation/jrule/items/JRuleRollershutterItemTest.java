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
package org.openhab.automation.jrule.items;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.openhab.automation.jrule.exception.JRuleItemNotFoundException;
import org.openhab.automation.jrule.exception.JRuleRuntimeException;
import org.openhab.automation.jrule.internal.items.JRuleInternalRollershutterItem;
import org.openhab.automation.jrule.rules.value.JRuleOnOffValue;
import org.openhab.automation.jrule.rules.value.JRulePercentValue;
import org.openhab.automation.jrule.rules.value.JRuleUpDownValue;
import org.openhab.automation.jrule.rules.value.JRuleValue;
import org.openhab.core.items.GenericItem;
import org.openhab.core.library.items.RollershutterItem;

/**
 * The {@link JRuleRollershutterItemTest}
 *
 * @author Robert Delbrück - Initial contribution
 */
class JRuleRollershutterItemTest extends JRuleItemTestBase {
    @Test
    public void testSendCommand(TestInfo testInfo) {
        JRuleRollershutterItem item = (JRuleRollershutterItem) getJRuleItem();
        item.sendCommand(0);

        // percent
        Assertions.assertEquals(0, item.getStateAsPercent().intValue());

        // up/down
        Assertions.assertEquals(JRuleUpDownValue.UP, item.getStateAs(JRuleUpDownValue.class));

        // send down
        item.sendCommand(JRuleUpDownValue.DOWN);
        Assertions.assertEquals(100, item.getStateAsPercent().intValue());
        Assertions.assertEquals(JRuleUpDownValue.DOWN, item.getStateAs(JRuleUpDownValue.class));

        // send percent
        item.sendCommand(new JRulePercentValue(22));
        Assertions.assertEquals(22, item.getStateAsPercent().intValue());
        Assertions.assertThrows(JRuleRuntimeException.class, () -> item.getStateAs(JRuleUpDownValue.class));

        // verify event calls
        verifyEventTypes(testInfo, 0, 3);
    }

    @Test
    public void testPostUpdate(TestInfo testInfo) {
        JRuleRollershutterItem item = (JRuleRollershutterItem) getJRuleItem();
        item.postUpdate(17);

        // percent
        Assertions.assertEquals(17, item.getStateAsPercent().intValue());

        // on/off
        Assertions.assertEquals(JRuleOnOffValue.ON, item.getStateAs(JRuleOnOffValue.class));

        // send down
        item.postUpdate(JRuleUpDownValue.DOWN);
        Assertions.assertEquals(100, item.getStateAsPercent().intValue());

        // send percent
        item.postUpdate(new JRulePercentValue(22));
        Assertions.assertEquals(22, item.getStateAsPercent().intValue());

        // verify event calls
        verifyEventTypes(testInfo, 3, 0);
    }

    @ParameterizedTest
    @EnumSource(IfDifferentMode.class)
    public void testIfDifferent(IfDifferentMode mode, TestInfo testInfo) {
        JRuleRollershutterItem item = (JRuleRollershutterItem) getJRuleItem();
        verifyIfDifferent(testInfo, mode, List.of( //
                sent(40, "state is NULL"), //
                skipped(40, "already at 40%"), //
                skipped(new JRulePercentValue(40), "already at 40%"), //
                sent(JRuleUpDownValue.UP, "40% is neither up nor down"), //
                skipped(JRuleUpDownValue.UP, "already up"), //
                skipped(0, "up is 0%"), //
                sent(100, "differs"), //
                skipped(JRuleUpDownValue.DOWN, "100% is down")), (value, m) -> callIfDifferent(item, value, m));
        Assertions.assertEquals(100, item.getStateAsPercent().intValue());
    }

    private static void callIfDifferent(JRuleRollershutterItem item, Object value, IfDifferentMode mode) {
        boolean command = mode == IfDifferentMode.COMMAND;
        switch (value) {
            case Integer i when command -> item.sendCommandIfDifferent(i);
            case Integer i -> item.postUpdateIfDifferent(i);
            case JRulePercentValue v when command -> item.sendCommandIfDifferent(v);
            case JRulePercentValue v -> item.postUpdateIfDifferent(v);
            case JRuleUpDownValue v when command -> item.sendCommandIfDifferent(v);
            case JRuleUpDownValue v -> item.postUpdateIfDifferent(v);
            default -> throw new IllegalArgumentException("No IfDifferent method for " + value);
        }
    }

    @Override
    protected JRuleItem getJRuleItem() {
        return new JRuleInternalRollershutterItem(ITEM_NAME, "Label", "Type", "Id", mock,
                List.of("Lighting", "Inside"));
    }

    @Override
    protected JRuleValue getDefaultCommand() {
        return new JRulePercentValue(75);
    }

    @Override
    protected GenericItem getOhItem(String name) {
        return new RollershutterItem(name);
    }

    @Test
    public void testForName() {
        Assertions.assertNotNull(JRuleRollershutterItem.forName(ITEM_NAME));
        Assertions.assertThrows(JRuleItemNotFoundException.class,
                () -> JRuleRollershutterItem.forName(ITEM_NON_EXISTING));
        Assertions.assertTrue(JRuleRollershutterItem.forNameOptional(ITEM_NAME).isPresent());
        Assertions.assertFalse(JRuleRollershutterItem.forNameOptional(ITEM_NON_EXISTING).isPresent());
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> T groupForNameMethod(String name) {
        return (T) JRuleRollershutterGroupItem.forName(name);
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> Optional<T> groupForNameOptionalMethod(String name) {
        return (Optional<T>) JRuleRollershutterGroupItem.forNameOptional(name);
    }
}
