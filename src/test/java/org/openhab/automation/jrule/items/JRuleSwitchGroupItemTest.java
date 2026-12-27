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
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.openhab.automation.jrule.internal.items.JRuleInternalSwitchGroupItem;
import org.openhab.automation.jrule.rules.value.JRuleOnOffValue;
import org.openhab.core.events.Event;
import org.openhab.core.items.events.ItemCommandEvent;
import org.openhab.core.items.events.ItemStateEvent;
import org.openhab.core.library.types.OnOffType;

/**
 * The {@link JRuleSwitchGroupItemTest}
 *
 * @author Robert Delbrück - Initial contribution
 */
class JRuleSwitchGroupItemTest extends JRuleSwitchItemTest {
    @Override
    protected JRuleItem getJRuleItem() {
        return new JRuleInternalSwitchGroupItem(GROUP_NAME, "Label", "Type", "Id", mock, List.of("Lighting", "Inside"));
    }

    @Test
    public void testMemberOfGeneric() {
        List<JRuleOnOffValue> set = JRuleSwitchGroupItem.forName(GROUP_NAME).memberItems().stream()
                .map(JRuleSwitchItem::getStateAsOnOff).toList();
        Assertions.assertEquals(3, set.size());
    }

    @Test
    public void testSendCommandOnlyToGroup() {
        // openHAB forwards a group command to the members itself, so only the group receives it from JRule
        JRuleSwitchGroupItem item = (JRuleSwitchGroupItem) getJRuleItem();
        item.sendCommand(JRuleOnOffValue.ON);
        item.sendCommand(false);
        item.sendUncheckedCommand(JRuleOnOffValue.ON);

        ArgumentCaptor<Event> captor = ArgumentCaptor.forClass(Event.class);
        Mockito.verify(eventPublisher, Mockito.times(3)).post(captor.capture());
        List<ItemCommandEvent> commands = captor.getAllValues().stream().map(ItemCommandEvent.class::cast).toList();
        Assertions.assertTrue(commands.stream().allMatch(e -> GROUP_NAME.equals(e.getItemName())));
        Assertions.assertEquals(List.of(OnOffType.ON, OnOffType.OFF, OnOffType.ON),
                commands.stream().map(ItemCommandEvent::getItemCommand).toList());
    }

    @Test
    public void testPostUpdateToGroupAndMembers() {
        // openHAB does not forward state updates to the members, so JRule updates the members itself
        JRuleSwitchGroupItem item = (JRuleSwitchGroupItem) getJRuleItem();
        item.postUpdate(JRuleOnOffValue.ON);

        ArgumentCaptor<ItemStateEvent> captor = ArgumentCaptor.forClass(ItemStateEvent.class);
        Mockito.verify(eventPublisher, Mockito.times(5)).post(captor.capture());
        Assertions.assertEquals(Set.of(GROUP_NAME, ITEM_NAME, ITEM_NAME_2, GROUP_NAME_2, SUB_ITEM_NAME),
                captor.getAllValues().stream().map(ItemStateEvent::getItemName).collect(Collectors.toSet()));
    }
}
