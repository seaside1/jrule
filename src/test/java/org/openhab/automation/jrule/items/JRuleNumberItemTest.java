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
import org.openhab.automation.jrule.internal.items.JRuleInternalNumberItem;
import org.openhab.automation.jrule.rules.value.JRuleDecimalValue;
import org.openhab.automation.jrule.rules.value.JRuleValue;
import org.openhab.core.items.GenericItem;
import org.openhab.core.library.items.NumberItem;

/**
 * The {@link JRuleNumberItemTest}
 *
 * @author Robert Delbrück - Initial contribution
 */
class JRuleNumberItemTest extends JRuleItemTestBase {
    @Test
    public void testSendCommand(TestInfo testInfo) {
        JRuleNumberItem item = (JRuleNumberItem) getJRuleItem();
        item.sendCommand(17);

        // decimal
        Assertions.assertEquals(17, item.getStateAsDecimal().intValue());

        // send jrule-decimal
        item.sendCommand(new JRuleDecimalValue(22));
        Assertions.assertEquals(22, item.getStateAsDecimal().intValue());

        // verify event calls
        verifyEventTypes(testInfo, 0, 2);
    }

    @Test
    public void testPostUpdate(TestInfo testInfo) {
        JRuleNumberItem item = (JRuleNumberItem) getJRuleItem();
        item.postUpdate(17);

        // decimal
        Assertions.assertEquals(17, item.getStateAsDecimal().intValue());

        // send jrule-decimal
        item.postUpdate(new JRuleDecimalValue(22));
        Assertions.assertEquals(22, item.getStateAsDecimal().intValue());

        // verify event calls
        verifyEventTypes(testInfo, 2, 0);
    }

    @ParameterizedTest
    @EnumSource(IfDifferentMode.class)
    public void testIfDifferent(IfDifferentMode mode, TestInfo testInfo) {
        JRuleNumberItem item = (JRuleNumberItem) getJRuleItem();
        verifyIfDifferent(testInfo, mode, List.of( //
                sent(17, "state is NULL"), //
                skipped(17.0, "same value"), //
                skipped(new JRuleDecimalValue("17.000"), "same value, other scale"), //
                sent(17.00001, "small but real change"), //
                sent(1734789000, "differs"), //
                sent(1734789001, "large value, +1 is a real change"), //
                skipped(1734789001.0, "same value"), //
                sent(new JRuleDecimalValue("0.3"), "differs"), //
                skipped(0.1 + 0.2, "0.30000000000000004 is floating point noise"), //
                sent(0.00002, "small value, real change"), //
                sent(0.0001, "small value, real change")), (value, m) -> callIfDifferent(item, value, m));
        Assertions.assertEquals(0.0001, item.getStateAsDecimal().doubleValue());
    }

    private static void callIfDifferent(JRuleNumberItem item, Object value, IfDifferentMode mode) {
        boolean command = mode == IfDifferentMode.COMMAND;
        switch (value) {
            case Integer i when command -> item.sendCommandIfDifferent(i);
            case Integer i -> item.postUpdateIfDifferent(i);
            case Double d when command -> item.sendCommandIfDifferent(d);
            case Double d -> item.postUpdateIfDifferent(d);
            case JRuleDecimalValue v when command -> item.sendCommandIfDifferent(v);
            case JRuleDecimalValue v -> item.postUpdateIfDifferent(v);
            default -> throw new IllegalArgumentException("No IfDifferent method for " + value);
        }
    }

    @Override
    protected JRuleItem getJRuleItem() {
        return new JRuleInternalNumberItem(ITEM_NAME, "Label", "Type", "Id", mock, List.of("Lighting", "Inside"));
    }

    @Override
    protected JRuleValue getDefaultCommand() {
        return new JRuleDecimalValue(75);
    }

    @Override
    protected GenericItem getOhItem(String name) {
        return new NumberItem(name);
    }

    @Test
    public void testForName() {
        Assertions.assertNotNull(JRuleNumberItem.forName(ITEM_NAME));
        Assertions.assertThrows(JRuleItemNotFoundException.class, () -> JRuleNumberItem.forName(ITEM_NON_EXISTING));
        Assertions.assertTrue(JRuleNumberItem.forNameOptional(ITEM_NAME).isPresent());
        Assertions.assertFalse(JRuleNumberItem.forNameOptional(ITEM_NON_EXISTING).isPresent());
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> T groupForNameMethod(String name) {
        return (T) JRuleNumberGroupItem.forName(name);
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> Optional<T> groupForNameOptionalMethod(String name) {
        return (Optional<T>) JRuleNumberGroupItem.forNameOptional(name);
    }
}
