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
import org.openhab.automation.jrule.internal.items.JRuleInternalStringItem;
import org.openhab.automation.jrule.rules.value.JRuleStringValue;
import org.openhab.automation.jrule.rules.value.JRuleValue;
import org.openhab.core.items.GenericItem;
import org.openhab.core.library.items.StringItem;

/**
 * The {@link JRuleStringItemTest}
 *
 * @author Robert Delbrück - Initial contribution
 */
class JRuleStringItemTest extends JRuleItemTestBase {
    @Test
    public void testSendCommand(TestInfo testInfo) {
        JRuleStringItem item = (JRuleStringItem) getJRuleItem();
        item.sendCommand("abc");

        // JRuleStringValue
        Assertions.assertEquals("abc", item.getStateAsString());

        // send cde
        item.sendCommand(new JRuleStringValue("cde"));
        Assertions.assertEquals("cde", item.getStateAsString());

        // verify event calls
        verifyEventTypes(testInfo, 0, 2);
    }

    @Test
    public void testPostUpdate(TestInfo testInfo) {
        JRuleStringItem item = (JRuleStringItem) getJRuleItem();
        item.postUpdate("abc");

        // JRuleStringValue
        Assertions.assertEquals("abc", item.getStateAsString());

        // send cde
        item.postUpdate(new JRuleStringValue("cde"));
        Assertions.assertEquals("cde", item.getStateAsString());

        // verify event calls
        verifyEventTypes(testInfo, 2, 0);
    }

    @ParameterizedTest
    @EnumSource(IfDifferentMode.class)
    public void testIfDifferent(IfDifferentMode mode, TestInfo testInfo) {
        JRuleStringItem item = (JRuleStringItem) getJRuleItem();
        verifyIfDifferent(testInfo, mode, List.of( //
                sent("HEAT", "state is NULL"), //
                skipped("HEAT", "same value"), //
                skipped(new JRuleStringValue("HEAT"), "same value"), //
                sent("COOL", "differs")), (value, m) -> callIfDifferent(item, value, m));
        Assertions.assertEquals("COOL", item.getStateAsString());
    }

    private static void callIfDifferent(JRuleStringItem item, Object value, IfDifferentMode mode) {
        boolean command = mode == IfDifferentMode.COMMAND;
        switch (value) {
            case String s when command -> item.sendCommandIfDifferent(s);
            case String s -> item.postUpdateIfDifferent(s);
            case JRuleStringValue v when command -> item.sendCommandIfDifferent(v);
            case JRuleStringValue v -> item.postUpdateIfDifferent(v);
            default -> throw new IllegalArgumentException("No IfDifferent method for " + value);
        }
    }

    @Override
    protected JRuleItem getJRuleItem() {
        return new JRuleInternalStringItem(ITEM_NAME, "Label", "Type", "Id", mock, List.of("Lighting", "Inside"));
    }

    @Override
    protected JRuleValue getDefaultCommand() {
        return new JRuleStringValue("abc");
    }

    @Override
    protected GenericItem getOhItem(String name) {
        return new StringItem(name);
    }

    @Test
    public void testForName() {
        Assertions.assertNotNull(JRuleStringItem.forName(ITEM_NAME));
        Assertions.assertThrows(JRuleItemNotFoundException.class, () -> JRuleStringItem.forName(ITEM_NON_EXISTING));
        Assertions.assertTrue(JRuleStringItem.forNameOptional(ITEM_NAME).isPresent());
        Assertions.assertFalse(JRuleStringItem.forNameOptional(ITEM_NON_EXISTING).isPresent());
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> T groupForNameMethod(String name) {
        return (T) JRuleStringGroupItem.forName(name);
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> Optional<T> groupForNameOptionalMethod(String name) {
        return (Optional<T>) JRuleStringGroupItem.forNameOptional(name);
    }
}
