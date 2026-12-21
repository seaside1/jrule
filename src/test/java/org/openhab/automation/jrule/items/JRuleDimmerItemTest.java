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
import org.openhab.automation.jrule.internal.items.JRuleInternalDimmerItem;
import org.openhab.automation.jrule.rules.value.JRuleOnOffValue;
import org.openhab.automation.jrule.rules.value.JRulePercentValue;
import org.openhab.automation.jrule.rules.value.JRuleValue;
import org.openhab.core.items.GenericItem;
import org.openhab.core.library.items.DimmerItem;

/**
 * The {@link JRuleDimmerItemTest}
 *
 * @author Robert Delbrück - Initial contribution
 */
class JRuleDimmerItemTest extends JRuleItemTestBase {
    @Test
    public void testSendCommand(TestInfo testInfo) {
        JRuleDimmerItem item = (JRuleDimmerItem) getJRuleItem();
        item.sendCommand(17);

        // percent
        Assertions.assertEquals(17, item.getStateAsPercent().intValue());

        // on/off
        Assertions.assertEquals(JRuleOnOffValue.ON, item.getStateAs(JRuleOnOffValue.class));

        // send off
        item.sendCommand(false);
        Assertions.assertEquals(0, item.getStateAsPercent().intValue());
        Assertions.assertEquals(JRuleOnOffValue.OFF, item.getStateAs(JRuleOnOffValue.class));

        // send percent
        item.sendCommand(new JRulePercentValue(22));
        Assertions.assertEquals(22, item.getStateAsPercent().intValue());
        Assertions.assertEquals(JRuleOnOffValue.ON, item.getStateAs(JRuleOnOffValue.class));

        // verify event calls
        verifyEventTypes(testInfo, 0, 3);
    }

    @Test
    public void testPostUpdate(TestInfo testInfo) {
        JRuleDimmerItem item = (JRuleDimmerItem) getJRuleItem();
        item.postUpdate(17);

        // percent
        Assertions.assertEquals(17, item.getStateAsPercent().intValue());

        // on/off
        Assertions.assertEquals(JRuleOnOffValue.ON, item.getStateAs(JRuleOnOffValue.class));

        // send off
        item.postUpdate(false);
        Assertions.assertEquals(0, item.getStateAsPercent().intValue());
        Assertions.assertEquals(JRuleOnOffValue.OFF, item.getStateAs(JRuleOnOffValue.class));

        // send percent
        item.postUpdate(new JRulePercentValue(22));
        Assertions.assertEquals(22, item.getStateAsPercent().intValue());
        Assertions.assertEquals(JRuleOnOffValue.ON, item.getStateAs(JRuleOnOffValue.class));

        // verify event calls
        verifyEventTypes(testInfo, 3, 0);
    }

    @ParameterizedTest
    @EnumSource(IfDifferentMode.class)
    public void testIfDifferent(IfDifferentMode mode, TestInfo testInfo) {
        JRuleDimmerItem item = (JRuleDimmerItem) getJRuleItem();
        verifyIfDifferent(testInfo, mode, List.of( //
                sent(50, "state is NULL"), //
                skipped(50, "already 50%"), //
                skipped(new JRulePercentValue(50), "already 50%"), //
                skipped(JRuleOnOffValue.ON, "50% is ON"), //
                sent(70, "differs")), (value, m) -> callIfDifferent(item, value, m));
        Assertions.assertEquals(70, item.getStateAsPercent().intValue());
    }

    private static void callIfDifferent(JRuleDimmerItem item, Object value, IfDifferentMode mode) {
        boolean command = mode == IfDifferentMode.COMMAND;
        switch (value) {
            case Integer i when command -> item.sendCommandIfDifferent(i);
            case Integer i -> item.postUpdateIfDifferent(i);
            case JRulePercentValue v when command -> item.sendCommandIfDifferent(v);
            case JRulePercentValue v -> item.postUpdateIfDifferent(v);
            case JRuleOnOffValue v when command -> item.sendCommandIfDifferent(v);
            case JRuleOnOffValue v -> item.postUpdateIfDifferent(v);
            default -> throw new IllegalArgumentException("No IfDifferent method for " + value);
        }
    }

    @Override
    protected JRuleItem getJRuleItem() {
        return new JRuleInternalDimmerItem(ITEM_NAME, "Label", "Type", "Id", mock, List.of("Lighting", "Inside"));
    }

    @Override
    protected JRuleValue getDefaultCommand() {
        return new JRulePercentValue(75);
    }

    @Override
    protected GenericItem getOhItem(String name) {
        return new DimmerItem(name);
    }

    @Test
    public void testForName() {
        Assertions.assertNotNull(JRuleDimmerItem.forName(ITEM_NAME));
        Assertions.assertThrows(JRuleItemNotFoundException.class, () -> JRuleDimmerItem.forName(ITEM_NON_EXISTING));
        Assertions.assertTrue(JRuleDimmerItem.forNameOptional(ITEM_NAME).isPresent());
        Assertions.assertFalse(JRuleDimmerItem.forNameOptional(ITEM_NON_EXISTING).isPresent());
    }

    @Test
    public void testForNameAsSwitch() {
        Assertions.assertNotNull(JRuleSwitchItem.forName(ITEM_NAME));
        Assertions.assertThrows(JRuleItemNotFoundException.class, () -> JRuleSwitchItem.forName(ITEM_NON_EXISTING));
        Assertions.assertTrue(JRuleSwitchItem.forNameOptional(ITEM_NAME).isPresent());
        Assertions.assertFalse(JRuleSwitchItem.forNameOptional(ITEM_NON_EXISTING).isPresent());

        JRuleSwitchItem item = JRuleSwitchItem.forName(ITEM_NAME);
        item.sendCommand(false);
        Assertions.assertEquals(JRuleOnOffValue.OFF, item.getStateAsOnOff());
        item.sendCommand(true);
        Assertions.assertEquals(JRuleOnOffValue.ON, item.getStateAsOnOff());
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> T groupForNameMethod(String name) {
        return (T) JRuleDimmerGroupItem.forName(name);
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> Optional<T> groupForNameOptionalMethod(String name) {
        return (Optional<T>) JRuleDimmerGroupItem.forNameOptional(name);
    }
}
