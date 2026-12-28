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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.openhab.automation.jrule.exception.JRuleItemNotFoundException;
import org.openhab.automation.jrule.internal.handler.JRuleEventHandler;
import org.openhab.automation.jrule.items.metadata.JRuleItemMetadata;
import org.openhab.automation.jrule.items.metadata.JRuleMetadataRegistry;
import org.openhab.automation.jrule.rules.value.JRuleValue;
import org.openhab.core.events.Event;
import org.openhab.core.events.EventPublisher;
import org.openhab.core.items.GenericItem;
import org.openhab.core.items.GroupItem;
import org.openhab.core.items.ItemNotFoundException;
import org.openhab.core.items.ItemRegistry;
import org.openhab.core.items.MetadataRegistry;
import org.openhab.core.items.events.ItemCommandEvent;
import org.openhab.core.items.events.ItemStateEvent;
import org.openhab.core.types.State;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@link JRuleItemTestBase} base class for item testing
 *
 * @author Robert Delbrück - Initial contribution
 */
public abstract class JRuleItemTestBase {
    private static final Logger LOG = LoggerFactory.getLogger(JRuleItemTestBase.class);
    public static final String ITEM_NON_EXISTING = "NonExisting";
    public static final String ITEM_NAME = "Name";
    public static final String GROUP_NAME = "Group";
    public static final String ITEM_NAME_2 = "Name2";
    public static final String GROUP_NAME_2 = "Group2";
    public static final String SUB_ITEM_NAME = "NameSub";
    public static final String METADATA_WHAT_S_THE_TIME = "what's the time";
    public static final String METADATA_VOICE_SYSTEM = "voiceSystem";

    protected EventPublisher eventPublisher;
    protected ItemRegistry itemRegistry;
    protected GenericItem ohItem;
    protected GenericItem ohItem2;
    protected GenericItem ohItem3;
    protected GroupItem ohGroupItem;

    protected final JRuleMetadataRegistry mock = Mockito.mock(JRuleMetadataRegistry.class);

    @BeforeEach
    public void init() throws ItemNotFoundException {
        JRuleItemRegistry.clear();

        itemRegistry = Mockito.mock(ItemRegistry.class);
        ohItem = getOhItem(ITEM_NAME);
        ohItem2 = getOhItem(ITEM_NAME_2);
        ohGroupItem = new GroupItem(GROUP_NAME, getOhItem(null));
        ohGroupItem.addMember(ohItem);
        ohGroupItem.addMember(ohItem2);
        GroupItem ohSubGroupItem = new GroupItem(GROUP_NAME_2, getOhItem(null));
        ohItem3 = getOhItem(SUB_ITEM_NAME);
        ohSubGroupItem.addMember(ohItem3);
        ohGroupItem.addMember(ohSubGroupItem);
        Mockito.when(itemRegistry.getItem(ITEM_NAME)).thenReturn(ohItem);
        Mockito.when(itemRegistry.getItem(ITEM_NAME_2)).thenReturn(ohItem2);
        Mockito.when(itemRegistry.getItem(SUB_ITEM_NAME)).thenReturn(ohItem3);
        Mockito.when(itemRegistry.getItem(GROUP_NAME)).thenReturn(ohGroupItem);
        Mockito.when(itemRegistry.getItem(GROUP_NAME_2)).thenReturn(ohSubGroupItem);
        Mockito.when(itemRegistry.getItem(ITEM_NON_EXISTING)).thenThrow(JRuleItemNotFoundException.class);
        JRuleEventHandler.get().setItemRegistry(itemRegistry);

        eventPublisher = Mockito.mock(EventPublisher.class);
        Mockito.doAnswer(invocationOnMock -> {
            Event event = invocationOnMock.getArgument(0);
            if (event instanceof ItemStateEvent) {
                State state = ((ItemStateEvent) event).getItemState();
                setStateOnAll(state, ohItem, ohItem2, ohItem3, ohGroupItem, ohSubGroupItem);
            } else if (event instanceof ItemCommandEvent) {
                if (((ItemCommandEvent) event).getItemCommand() instanceof State state) {
                    setStateOnAll(state, ohItem, ohItem2, ohItem3, ohGroupItem, ohSubGroupItem);
                } else {
                    LOG.warn("do nothing with commands which are not changing the state: "
                            + ((ItemCommandEvent) event).getItemCommand());
                }
            }
            return null;
        }).when(eventPublisher).post(Mockito.any());
        JRuleEventHandler.get().setEventPublisher(eventPublisher);

        MetadataRegistry metadataRegistry = Mockito.mock(MetadataRegistry.class);
        JRuleItemRegistry.setMetadataRegistry(metadataRegistry);

        Mockito.when(mock.getAllMetadata(Mockito.anyString()))
                .thenReturn(Map.of("Speech", new JRuleItemMetadata("SetLightState", Map.of("location", "Livingroom")),
                        METADATA_VOICE_SYSTEM, new JRuleItemMetadata(METADATA_WHAT_S_THE_TIME)));
    }

    private static void setStateOnAll(State state, GenericItem... items) {
        for (GenericItem item : items) {
            item.setState(state);
        }
    }

    protected abstract JRuleItem getJRuleItem();

    @Test
    public void testGetTags() {
        JRuleItem item = getJRuleItem();
        Assertions.assertEquals(2, item.getTags().size());
    }

    @Test
    public void testGetGroupItems() {
        JRuleItem item = getJRuleItem();
        if (item.isGroup()) {
            Assertions.assertEquals(0, item.getGroupItems().size());
        } else {
            Assertions.assertEquals(1, item.getGroupItems().size());
            Assertions.assertEquals(GROUP_NAME, new ArrayList<>(item.getGroupItems()).get(0).getName());
        }
    }

    @Test
    public void testGetMetadata() {
        JRuleItem item = getJRuleItem();
        Assertions.assertEquals(2, item.getMetadata().size());
        Assertions.assertEquals("SetLightState", item.getMetadata().get("Speech").getValue());
        Assertions.assertEquals(1, item.getMetadata().get("Speech").getConfiguration().size());
        Assertions.assertEquals("Livingroom", item.getMetadata().get("Speech").getConfiguration().get("location"));
    }

    @Test
    public void testAddMetadata() {
        JRuleItem item = getJRuleItem();
        item.addMetadata(METADATA_VOICE_SYSTEM, new JRuleItemMetadata(METADATA_WHAT_S_THE_TIME), false);
        Assertions.assertEquals(METADATA_WHAT_S_THE_TIME, item.getMetadata().get(METADATA_VOICE_SYSTEM).getValue());

        item.addMetadata(METADATA_VOICE_SYSTEM, new JRuleItemMetadata("something else"), false);
        Assertions.assertEquals(METADATA_WHAT_S_THE_TIME, item.getMetadata().get(METADATA_VOICE_SYSTEM).getValue());

        // not handled by the mock, therefor it's ok here
        item.addMetadata(METADATA_VOICE_SYSTEM, new JRuleItemMetadata("something else"), true);
        Assertions.assertEquals(METADATA_WHAT_S_THE_TIME, item.getMetadata().get(METADATA_VOICE_SYSTEM).getValue());
    }

    @Test
    public void testPostNull() {
        JRuleItem item = getJRuleItem();
        JRuleValue command = getDefaultCommand();
        item.postUncheckedUpdate(command);
        Assertions.assertNotNull(item.getState());
        item.postNullUpdate();
        Assertions.assertNull(item.getState());
        Assertions.assertNull(item.getStateAsString());
    }

    @Test
    public void testEquals() {
        Assertions.assertEquals(getJRuleItem(), getJRuleItem());
    }

    protected abstract JRuleValue getDefaultCommand();

    protected abstract GenericItem getOhItem(String name);

    /**
     * Whether an IfDifferent test calls sendCommandIfDifferent or postUpdateIfDifferent.
     */
    protected enum IfDifferentMode {
        COMMAND,
        UPDATE
    }

    /**
     * One call of sendCommandIfDifferent or postUpdateIfDifferent: the value passed, and whether it must be sent.
     */
    protected record IfDifferentStep(Object value, boolean sent, String reason) {
    }

    /**
     * Calls the IfDifferent method overload of the tested item that matches the type of the value.
     */
    @FunctionalInterface
    protected interface IfDifferentCall {
        void apply(Object value, IfDifferentMode mode);
    }

    protected static IfDifferentStep sent(Object value, String reason) {
        return new IfDifferentStep(value, true, reason);
    }

    protected static IfDifferentStep skipped(Object value, String reason) {
        return new IfDifferentStep(value, false, reason);
    }

    /**
     * Runs the steps in order and checks after each one that an event was posted only if the step expects it.
     */
    protected void verifyIfDifferent(TestInfo testInfo, IfDifferentMode mode, List<IfDifferentStep> steps,
            IfDifferentCall call) {
        Class<? extends Event> sentType = mode == IfDifferentMode.COMMAND ? ItemCommandEvent.class
                : ItemStateEvent.class;
        Class<? extends Event> otherType = mode == IfDifferentMode.COMMAND ? ItemStateEvent.class
                : ItemCommandEvent.class;
        // A group posts updates to itself and its 4 members, commands only to itself (openHAB forwards them)
        int eventsPerSend = isGroupTest(testInfo) && mode == IfDifferentMode.UPDATE ? 5 : 1;
        int sentSteps = 0;
        for (IfDifferentStep step : steps) {
            call.apply(step.value(), mode);
            if (step.sent()) {
                sentSteps++;
            }
            Assertions.assertEquals(sentSteps * eventsPerSend, countPostedEvents(sentType),
                    () -> String.format("%s %s (%s): expected %s", mode, step.value(), step.reason(),
                            step.sent() ? "sent" : "skipped"));
        }
        Assertions.assertEquals(0, countPostedEvents(otherType));
    }

    private long countPostedEvents(Class<? extends Event> eventType) {
        return Mockito.mockingDetails(eventPublisher).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("post"))
                .filter(invocation -> eventType.isInstance(invocation.getArgument(0))).count();
    }

    private static boolean isGroupTest(TestInfo testInfo) {
        return testInfo.getTestClass().orElseThrow().getSimpleName().contains("GroupItem");
    }

    /**
     * Verifies that all commands were posted to the group only. openHAB forwards a group command to the members
     * itself, so JRule must not send it to them as well.
     *
     * @param expectedCommands number of commands expected on the group
     */
    protected void verifyCommandsSentOnlyToGroup(int expectedCommands) {
        ArgumentCaptor<Event> captor = ArgumentCaptor.forClass(Event.class);
        Mockito.verify(eventPublisher, Mockito.atLeast(0)).post(captor.capture());
        List<ItemCommandEvent> commands = captor.getAllValues().stream().filter(ItemCommandEvent.class::isInstance)
                .map(ItemCommandEvent.class::cast).toList();
        Assertions.assertEquals(expectedCommands, commands.size(), "commands: " + commands);
        Assertions.assertTrue(commands.stream().allMatch(e -> GROUP_NAME.equals(e.getItemName())),
                "commands sent to other items than the group: " + commands);
    }

    protected void verifyEventTypes(TestInfo testInfo, int wantedStateCalls, int wantedCommandCalls) {
        if (isGroupTest(testInfo)) {
            // State updates go to the group and to every (sub)group and member: group, 2 items, subgroup, sub item.
            // Commands only go to the group, openHAB forwards them to the members.
            Mockito.verify(eventPublisher, Mockito.times(wantedStateCalls * 5)).post(Mockito.any(ItemStateEvent.class));
            Mockito.verify(eventPublisher, Mockito.times(wantedCommandCalls)).post(Mockito.any(ItemCommandEvent.class));
        } else {
            Mockito.verify(eventPublisher, Mockito.times(wantedStateCalls)).post(Mockito.any(ItemStateEvent.class));
            Mockito.verify(eventPublisher, Mockito.times(wantedCommandCalls)).post(Mockito.any(ItemCommandEvent.class));
        }
    }

    @Test
    public void testForName(TestInfo testInfo) {
        Assumptions.assumeTrue(testInfo.getTestClass().orElseThrow().getSimpleName().contains("GroupItem"),
                "not a GroupItem test");
        Assertions.assertNotNull(groupForNameMethod(GROUP_NAME));
        Assertions.assertThrows(JRuleItemNotFoundException.class, () -> groupForNameMethod(ITEM_NON_EXISTING));
        Assertions.assertTrue(groupForNameOptionalMethod(GROUP_NAME).isPresent());
        Assertions.assertFalse(groupForNameOptionalMethod(ITEM_NON_EXISTING).isPresent());
    }

    protected abstract <T extends JRuleGroupItem<? extends JRuleItem>> Optional<T> groupForNameOptionalMethod(
            String name);

    protected abstract <T extends JRuleGroupItem<? extends JRuleItem>> T groupForNameMethod(String name);

    @Test
    public void testMemberItems(TestInfo testInfo) {
        Assumptions.assumeTrue(testInfo.getTestClass().orElseThrow().getSimpleName().contains("GroupItem"),
                "not a GroupItem test");
        Assertions.assertEquals(3, groupForNameMethod(GROUP_NAME).memberItems().size());
        Assertions.assertEquals(3, groupForNameMethod(GROUP_NAME).memberItems(false).size());
        Assertions.assertEquals(4, groupForNameMethod(GROUP_NAME).memberItems(true).size());
    }
}
