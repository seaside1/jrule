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
import org.openhab.automation.jrule.internal.items.JRuleInternalQuantityItem;
import org.openhab.automation.jrule.rules.value.JRuleQuantityValue;
import org.openhab.automation.jrule.rules.value.JRuleValue;
import org.openhab.automation.jrule.test_utils.JRuleItemTestUtils;
import org.openhab.core.items.GenericItem;
import org.openhab.core.library.items.NumberItem;

/**
 * The {@link JRuleQuantityItemTest}
 *
 * @author Robert Delbrück - Initial contribution
 */
class JRuleQuantityItemTest extends JRuleItemTestBase {
    @Test
    public void testSendCommand(TestInfo testInfo) {
        JRuleQuantityItem item = (JRuleQuantityItem) getJRuleItem();
        item.sendCommand(17, "V");

        // decimal
        Assertions.assertEquals(17, item.getStateAsDecimal().intValue());
        Assertions.assertEquals(17, item.getStateAsQuantity().intValue());
        Assertions.assertEquals("V", item.getStateAsQuantity().unit());

        // send quantity
        item.sendCommand(new JRuleQuantityValue("12mV"));
        Assertions.assertEquals(0.012, item.getStateAsDecimal().doubleValue());
        Assertions.assertEquals("V", item.getStateAsQuantity().unit());

        // verify event calls
        verifyEventTypes(testInfo, 0, 2);
    }

    @Test
    public void testPostUpdate(TestInfo testInfo) {
        JRuleQuantityItem item = (JRuleQuantityItem) getJRuleItem();
        item.postUpdate(17, "V");

        // decimal
        Assertions.assertEquals(17, item.getStateAsDecimal().intValue());
        Assertions.assertEquals(17, item.getStateAsQuantity().intValue());
        Assertions.assertEquals("V", item.getStateAsQuantity().unit());

        // send quantity
        item.postUpdate(new JRuleQuantityValue("12mV"));
        Assertions.assertEquals(0.012, item.getStateAsDecimal().doubleValue());
        Assertions.assertEquals("V", item.getStateAsQuantity().unit());

        // verify event calls
        verifyEventTypes(testInfo, 2, 0);
    }

    @ParameterizedTest
    @EnumSource(IfDifferentMode.class)
    public void testIfDifferent(IfDifferentMode mode, TestInfo testInfo) {
        JRuleQuantityItem item = (JRuleQuantityItem) getJRuleItem();
        verifyIfDifferent(testInfo, mode, List.of( //
                sent(new WithUnit(17, "V"), "state is NULL"), //
                skipped(new JRuleQuantityValue("17000 mV"), "same value in other unit"), //
                skipped(17, "same value in the unit of the state"), //
                skipped(17.0, "same value in the unit of the state"), //
                skipped(new WithUnit(17.0, "V"), "same value"), //
                sent(new WithUnit(18, "V"), "differs")), (value, m) -> callIfDifferent(item, value, m));
        Assertions.assertEquals(18, item.getStateAsQuantity().intValue());
    }

    private static void callIfDifferent(JRuleQuantityItem item, Object value, IfDifferentMode mode) {
        boolean command = mode == IfDifferentMode.COMMAND;
        switch (value) {
            case Integer i when command -> item.sendCommandIfDifferent(i);
            case Integer i -> item.postUpdateIfDifferent(i);
            case Double d when command -> item.sendCommandIfDifferent(d);
            case Double d -> item.postUpdateIfDifferent(d);
            case JRuleQuantityValue v when command -> item.sendCommandIfDifferent(v);
            case JRuleQuantityValue v -> item.postUpdateIfDifferent(v);
            case WithUnit(Integer i, String unit) when command -> item.sendCommandIfDifferent(i, unit);
            case WithUnit(Integer i, String unit) -> item.postUpdateIfDifferent(i, unit);
            case WithUnit(Double d, String unit) when command -> item.sendCommandIfDifferent(d, unit);
            case WithUnit(Double d, String unit) -> item.postUpdateIfDifferent(d, unit);
            default -> throw new IllegalArgumentException("No IfDifferent method for " + value);
        }
    }

    private record WithUnit(Number value, String unit) {
    }

    @Override
    protected JRuleItem getJRuleItem() {
        return new JRuleInternalQuantityItem(ITEM_NAME, "Label", "Type", "Id", mock, List.of("Lighting", "Inside"));
    }

    @Override
    protected JRuleValue getDefaultCommand() {
        return new JRuleQuantityValue(10, "V");
    }

    @Override
    protected GenericItem getOhItem(String name) {
        return new NumberItem("Number:ElectricPotential", name, JRuleItemTestUtils.getI18nProvider());
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> T groupForNameMethod(String name) {
        return (T) JRuleQuantityGroupItem.forName(name);
    }

    protected <T extends JRuleGroupItem<? extends JRuleItem>> Optional<T> groupForNameOptionalMethod(String name) {
        return (Optional<T>) JRuleQuantityGroupItem.forNameOptional(name);
    }
}
