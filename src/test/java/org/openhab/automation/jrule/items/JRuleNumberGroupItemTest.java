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

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.openhab.automation.jrule.internal.items.JRuleInternalNumberGroupItem;
import org.openhab.automation.jrule.rules.value.JRuleDecimalValue;

/**
 * The {@link JRuleNumberGroupItemTest}
 *
 * @author Robert Delbrück - Initial contribution
 */
class JRuleNumberGroupItemTest extends JRuleNumberItemTest {
    @Override
    protected JRuleItem getJRuleItem() {
        return new JRuleInternalNumberGroupItem(GROUP_NAME, "Label", "Type", "Id", mock, List.of("Lighting", "Inside"));
    }

    @Test
    public void testMemberOfGeneric() {
        List<JRuleDecimalValue> set = JRuleNumberGroupItem.forName(GROUP_NAME).memberItems().stream()
                .map(JRuleNumberItem::getStateAsDecimal).toList();
        Assertions.assertEquals(3, set.size());
    }

    @Test
    public void testSendCommandOverloadsOnlyToGroup() {
        JRuleNumberGroupItem item = (JRuleNumberGroupItem) getJRuleItem();
        item.sendCommand(new JRuleDecimalValue(1));
        item.sendCommand(2.5);
        item.sendCommand(3);
        verifyCommandsSentOnlyToGroup(3);
    }
}
