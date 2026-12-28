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
import org.openhab.automation.jrule.internal.items.JRuleInternalSwitchItem;
import org.openhab.automation.jrule.rules.value.JRuleOnOffValue;
import org.openhab.automation.jrule.rules.value.JRuleValue;
import org.openhab.core.items.GenericItem;
import org.openhab.core.library.items.SwitchItem;

/**
 * The {@link JRuleSwitchItemTest}
 *
 * @author Robert Delbrück - Initial contribution
 */
class JRuleSwitchItemTest extends JRuleItemTestBase {
    @Test
    public void testSendCommand(TestInfo testInfo) {
        JRuleSwitchItem item = (JRuleSwitchItem) getJRuleItem();
        item.sendCommand(true);

        // on/off
        Assertions.assertEquals(JRuleOnOffValue.ON, item.getStateAs(JRuleOnOffValue.class));
        Assertions.assertEquals(JRuleOnOffValue.ON, item.getState());

        // send off
        item.sendCommand(JRuleOnOffValue.OFF);
        Assertions.assertEquals(JRuleOnOffValue.OFF, item.getStateAs(JRuleOnOffValue.class));

        // verify event calls
        verifyEventTypes(testInfo, 0, 2);
    }

    @Test
    public void testPostUpdate(TestInfo testInfo) {
        JRuleSwitchItem item = (JRuleSwitchItem) getJRuleItem();
        item.postUpdate(true);

        // on/off
        Assertions.assertEquals(JRuleOnOffValue.ON, item.getStateAs(JRuleOnOffValue.class));
        Assertions.assertEquals(JRuleOnOffValue.ON, item.getState());

        // send off
        item.postUpdate(JRuleOnOffValue.OFF);
        Assertions.assertEquals(JRuleOnOffValue.OFF, item.getStateAs(JRuleOnOffValue.class));

        // verify event calls
        verifyEventTypes(testInfo, 2, 0);
    }

    @ParameterizedTest
    @EnumSource(IfDifferentMode.class)
    public void testIfDifferent(IfDifferentMode mode, TestInfo testInfo) {
        JRuleSwitchItem item = (JRuleSwitchItem) getJRuleItem();
        verifyIfDifferent(testInfo, mode, List.of( //
                sent(true, "state is NULL"), //
                skipped(JRuleOnOffValue.ON, "already ON"), //
                skipped(true, "already ON"), //
                sent(JRuleOnOffValue.OFF, "differs"), //
                skipped(false, "already OFF")), (value, m) -> callIfDifferent(item, value, m));
        Assertions.assertEquals(JRuleOnOffValue.OFF, item.getStateAs(JRuleOnOffValue.class));
    }

    private static void callIfDifferent(JRuleSwitchItem item, Object value, IfDifferentMode mode) {
        boolean command = mode == IfDifferentMode.COMMAND;
        switch (value) {
            case Boolean b when command -> item.sendCommandIfDifferent(b);
            case Boolean b -> item.postUpdateIfDifferent(b);
            case JRuleOnOffValue v when command -> item.sendCommandIfDifferent(v);
            case JRuleOnOffValue v -> item.postUpdateIfDifferent(v);
            default -> throw new IllegalArgumentException("No IfDifferent method for " + value);
        }
    }

    @Override
    protected JRuleItem getJRuleItem() {
        return new JRuleInternalSwitchItem(ITEM_NAME, "Label", "Type", "Id", mock, List.of("Lighting", "Inside"));
    }

    @Override
    protected JRuleValue getDefaultCommand() {
        return JRuleOnOffValue.ON;
    }

    @Override
    protected GenericItem getOhItem(String name) {
        return new SwitchItem(name);
    }

    @Test
    public void testForName() {
        Assertions.assertNotNull(JRuleSwitchItem.forName(ITEM_NAME));
        Assertions.assertThrows(JRuleItemNotFoundException.class, () -> JRuleSwitchItem.forName(ITEM_NON_EXISTING));
        Assertions.assertTrue(JRuleSwitchItem.forNameOptional(ITEM_NAME).isPresent());
        Assertions.assertFalse(JRuleSwitchItem.forNameOptional(ITEM_NON_EXISTING).isPresent());
    }

    @Test
    public void testForNameOptional() {
        JRuleSwitchItem.forNameOptional(ITEM_NAME).ifPresent(item -> item.sendCommand(true));
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> T groupForNameMethod(String name) {
        return (T) JRuleSwitchGroupItem.forName(name);
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> Optional<T> groupForNameOptionalMethod(String name) {
        return (Optional<T>) JRuleSwitchGroupItem.forNameOptional(name);
    }
}
