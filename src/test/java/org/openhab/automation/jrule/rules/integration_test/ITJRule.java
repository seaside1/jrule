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
package org.openhab.automation.jrule.rules.integration_test;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import org.awaitility.Awaitility;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.junit.jupiter.api.Test;
import org.openhab.automation.jrule.items.JRuleSwitchItem;
import org.openhab.automation.jrule.rules.user.TestRules;

/**
 * The {@link ITJRule}
 *
 * @author Robert Delbrück - Initial contribution
 */
// Please do not reuse items for testing, create new ones, otherwise every change will hurt sometimes
public class ITJRule extends JRuleITBase {
    @Test
    public void switchItemReceiveCommand() throws IOException {
        sendCommand(TestRules.ITEM_RECEIVING_COMMAND_SWITCH, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_SWITCH_ITEM_RECEIVED_ANY_COMMAND);
        verifyRuleWasExecuted(TestRules.NAME_SWITCH_ITEM_RECEIVED_ANY_UPDATE);
        verifyRuleWasExecuted(TestRules.NAME_SWITCH_ITEM_CHANGED);
        verifyLogEntry("[%s/%s]".formatted(TestRules.NAME_SWITCH_ITEM_RECEIVED_ANY_COMMAND, TestRules.TAG_CUSTOM));
    }

    @Test
    public void switchItemReceiveOnCommand() throws IOException {
        sendCommand(TestRules.ITEM_RECEIVING_COMMAND_SWITCH, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_SWITCH_ITEM_RECEIVED_ON_COMMAND);
        verifyRuleWasExecuted(TestRules.NAME_SWITCH_ITEM_RECEIVED_ON_UPDATE);
        verifyRuleWasExecuted(TestRules.NAME_SWITCH_ITEM_CHANGED_TO_ON);
    }

    @Test
    public void invokeMqttAction() throws IOException {
        sendCommand(TestRules.ITEM_MQTT_ACTION_TRIGGER, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_INVOKE_MQTT_ACTION);
        verifyMqttMessageReceived("1313131");
    }

    @Test
    public void executeCommandLine() throws IOException, InterruptedException {
        sendCommand(TestRules.ITEM_COMMANDLINE_EXEC_TRIGGER, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_EXEC_COMMAND_LINE);
        verifyFileExist();
    }

    @Test
    public void mqttChannelTriggered() throws MqttException {
        publishMqttMessage("number/state", "123");
        verifyRuleWasExecuted(TestRules.NAME_MQTT_CHANNEL_TRIGGERED);
    }

    @Test
    public void preconditionExecution() throws IOException, InterruptedException {
        sendCommand(TestRules.ITEM_PRECONDITION_STRING, "will not match");
        sendCommand(TestRules.ITEM_PRECONDITIONED_SWITCH, JRuleSwitchItem.ON);
        verifyRuleWasNotExecuted(TestRules.NAME_PRECONDITION_EXECUTION);

        sendCommand(TestRules.ITEM_PRECONDITION_STRING, "that matches");
        Thread.sleep(500);
        sendCommand(TestRules.ITEM_PRECONDITIONED_SWITCH, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_PRECONDITION_EXECUTION);
    }

    @Test
    public void mqttThingChangedToOffline() {
        Awaitility.await().with().pollDelay(1, TimeUnit.SECONDS).timeout(20, TimeUnit.SECONDS)
                .pollInterval(200, TimeUnit.MILLISECONDS).await("thing online")
                .until(() -> getThingState("mqtt:topic:mqtt:generic"), s -> s.equals("ONLINE"));
        mqttProxy.setConnectionCut(true);
        Awaitility.await().with().pollDelay(1, TimeUnit.SECONDS).timeout(30, TimeUnit.SECONDS)
                .pollInterval(200, TimeUnit.MILLISECONDS).await("thing offline")
                .until(() -> getThingState("mqtt:topic:mqtt:generic"), s -> s.equals("OFFLINE"));
        verifyRuleWasExecuted(TestRules.NAME_MQTT_THING_CHANGED_TO_OFFLINE);
    }

    @Test
    public void mqttThingChangedFromOnline() throws MqttException {

        Awaitility.await().with().pollDelay(1, TimeUnit.SECONDS).timeout(20, TimeUnit.SECONDS)
                .pollInterval(200, TimeUnit.MILLISECONDS).await("thing online")
                .until(() -> getThingState("mqtt:topic:mqtt:fromonlinetest"), s -> s.equals("ONLINE"));
        publishMqttMessage("fromonlinetest/state", "1");
        Awaitility.await().with().pollDelay(100, TimeUnit.MILLISECONDS).timeout(5, TimeUnit.SECONDS)
                .pollInterval(100, TimeUnit.MILLISECONDS).await("item updated")
                .until(() -> getState(TestRules.ITEM_MQTT_TOPIC_FROM_ONLINE_TEST), s -> "1".equals(s));
        mqttProxy.setConnectionCut(true);
        Awaitility.await().with().pollDelay(1, TimeUnit.SECONDS).timeout(20, TimeUnit.SECONDS)
                .pollInterval(200, TimeUnit.MILLISECONDS).await("thing online")
                .until(() -> getThingState("mqtt:topic:mqtt:fromonlinetest"), s -> s.equals("OFFLINE"));
        Awaitility.await().with().pollDelay(1, TimeUnit.SECONDS).timeout(30, TimeUnit.SECONDS)
                .pollInterval(200, TimeUnit.MILLISECONDS).await("item undef")
                .until(() -> getState(TestRules.ITEM_MQTT_TOPIC_FROM_ONLINE_TEST), s -> "UNDEF".equals(s));

        verifyRuleWasExecuted(TestRules.NAME_MQTT_THING_CHANGED_FROM_ONLINE);
    }

    @Test
    public void memberOfGroupReceivedCommand() throws IOException {
        sendCommand(TestRules.ITEM_SWITCH_GROUP_MEMBER1, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_MEMBER_OF_GROUP_RECEIVED_COMMAND);
        clearLog();
        sendCommand(TestRules.ITEM_SWITCH_GROUP_MEMBER1, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_MEMBER_OF_GROUP_RECEIVED_COMMAND);
        clearLog();
        sendCommand(TestRules.ITEM_SWITCH_GROUP_MEMBER2, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_MEMBER_OF_GROUP_RECEIVED_COMMAND);
        clearLog();
        sendCommand(TestRules.ITEM_SWITCH_GROUP_MEMBER2, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_MEMBER_OF_GROUP_RECEIVED_COMMAND);
    }

    @Test
    public void sendCommandToGroupReachesMembersOnce() throws IOException {
        sendCommand(TestRules.ITEM_GROUP_COMMAND_TRIGGER, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_SEND_COMMAND_TO_GROUP);
        verifyLogEntryCount("Item 'Group_Command_Target' received command ON", 1);
        verifyLogEntryCount("Item 'Group_Command_SubGroup' received command ON", 1);
        verifyLogEntryCount("Item 'Group_Command_Member1' received command ON", 1);
        verifyLogEntryCount("Item 'Group_Command_Member2' received command ON", 1);
        verifyNoError();
    }

    @Test
    public void postUpdateToGroupReachesMembers() throws IOException {
        postUpdate(TestRules.ITEM_GROUP_COMMAND_MEMBER1, JRuleSwitchItem.OFF);
        postUpdate(TestRules.ITEM_GROUP_COMMAND_MEMBER2, JRuleSwitchItem.OFF);
        Awaitility.await("members OFF").atMost(10, TimeUnit.SECONDS).pollInterval(200, TimeUnit.MILLISECONDS)
                .until(() -> JRuleSwitchItem.OFF.equals(getState(TestRules.ITEM_GROUP_COMMAND_MEMBER1))
                        && JRuleSwitchItem.OFF.equals(getState(TestRules.ITEM_GROUP_COMMAND_MEMBER2)));

        // openHAB does not forward state updates to the members, JRule does
        sendCommand(TestRules.ITEM_GROUP_UPDATE_TRIGGER, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_POST_UPDATE_TO_GROUP);
        Awaitility.await("members ON").atMost(10, TimeUnit.SECONDS).pollInterval(200, TimeUnit.MILLISECONDS)
                .until(() -> JRuleSwitchItem.ON.equals(getState(TestRules.ITEM_GROUP_COMMAND_MEMBER1))
                        && JRuleSwitchItem.ON.equals(getState(TestRules.ITEM_GROUP_COMMAND_MEMBER2)));
        verifyNoLogEntry("Item 'Group_Command_Member1' received command");
        verifyNoError();
    }

    @Test
    public void triggerJustItems() throws IOException {
        sendCommand(TestRules.ITEM_STRING_GROUP_MEMBER_1, "123");
        verifyRuleWasExecuted(TestRules.NAME_TRIGGER_JUST_ITEMS);
        verifyRuleWasNotExecuted(TestRules.NAME_TRIGGER_JUST_GROUPS);
    }

    @Test
    public void triggerJustGroups() throws IOException {
        sendCommand(TestRules.ITEM_STRING_GROUP_MEMBER, "234");
        verifyRuleWasExecuted(TestRules.NAME_TRIGGER_JUST_GROUPS);
        verifyRuleWasNotExecuted(TestRules.NAME_TRIGGER_JUST_ITEMS);
    }

    @Test
    public void memberOfGroupReceivedUpdate() throws IOException {
        postUpdate(TestRules.ITEM_SWITCH_GROUP_MEMBER1, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_MEMBER_OF_GROUP_RECEIVED_UPDATE);
        clearLog();
        postUpdate(TestRules.ITEM_SWITCH_GROUP_MEMBER1, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_MEMBER_OF_GROUP_RECEIVED_UPDATE);
        clearLog();
        postUpdate(TestRules.ITEM_SWITCH_GROUP_MEMBER2, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_MEMBER_OF_GROUP_RECEIVED_UPDATE);
        clearLog();
        postUpdate(TestRules.ITEM_SWITCH_GROUP_MEMBER2, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_MEMBER_OF_GROUP_RECEIVED_UPDATE);
    }

    @Test
    public void memberOfGroupChanged() throws IOException {
        postUpdate(TestRules.ITEM_SWITCH_GROUP_MEMBER1, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_MEMBER_OF_GROUP_CHANGED);
        clearLog();
        postUpdate(TestRules.ITEM_SWITCH_GROUP_MEMBER2, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_MEMBER_OF_GROUP_CHANGED);
    }

    @Test
    public void conditionLteAndGteForNumber() throws IOException {
        sendCommand(TestRules.ITEM_NUMBER_CONDITION, "21");
        verifyRuleWasNotExecuted(TestRules.NAME_PRECONDITION_LTE_AND_GTE_FOR_NUMBER);
        clearLog();
        sendCommand(TestRules.ITEM_NUMBER_CONDITION, "17");
        verifyRuleWasNotExecuted(TestRules.NAME_PRECONDITION_LTE_AND_GTE_FOR_NUMBER);
        clearLog();
        sendCommand(TestRules.ITEM_NUMBER_CONDITION, "20");
        verifyRuleWasExecuted(TestRules.NAME_PRECONDITION_LTE_AND_GTE_FOR_NUMBER);
        sendCommand(TestRules.ITEM_NUMBER_CONDITION, "18");
        verifyRuleWasExecuted(TestRules.NAME_PRECONDITION_LTE_AND_GTE_FOR_NUMBER);
    }

    @Test
    public void getGroups() throws IOException {
        sendCommand(TestRules.ITEM_TRIGGER_RULE, TestRules.COMMAND_GROUPS);
        verifyRuleWasExecuted(TestRules.NAME_GET_GROUPS);
        verifyNoError();
    }

    @Test
    public void membersOfGroup() throws IOException {
        sendCommand(TestRules.ITEM_GET_MEMBERS_OF_GROUP_SWITCH, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_GET_MEMBERS_OF_GROUP);
        verifyNoError();
    }

    @Test
    public void membersOfNumberGroup() throws IOException {
        sendCommand(TestRules.ITEM_GET_MEMBERS_OF_GROUP_SWITCH, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_GET_MEMBERS_OF_NUMBER_GROUP);
        verifyNoError();
    }

    @Test
    public void cronEvery5Sec() {
        verifyRuleWasExecuted(TestRules.NAME_CRON_EVERY_5_SEC);
    }

    @Test
    public void delayed() throws IOException {
        sendCommand(TestRules.ITEM_TRIGGER_RULE, TestRules.COMMAND_DELAYED);
        verifyRuleWasExecuted(TestRules.NAME_DELAYED);
    }

    @Test
    public void castAllTypes() throws IOException {
        sendCommand(TestRules.ITEM_CAST_ALL_TYPES_SWITCH, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_CAST_ALL_TYPES);

        verifyStateChangeEventFor(TestRules.ITEM_SWITCH_TO_CAST);
        verifyCommandEventFor(TestRules.ITEM_SWITCH_TO_CAST);

        verifyStateChangeEventFor(TestRules.ITEM_NUMBER_TO_CAST);
        verifyCommandEventFor(TestRules.ITEM_NUMBER_TO_CAST);

        verifyStateChangeEventFor(TestRules.ITEM_QUANTITY_TO_CAST);
        verifyCommandEventFor(TestRules.ITEM_QUANTITY_TO_CAST);

        verifyStateChangeEventFor(TestRules.ITEM_DIMMER_TO_CAST);
        verifyCommandEventFor(TestRules.ITEM_DIMMER_TO_CAST);

        verifyStateChangeEventFor(TestRules.ITEM_COLOR_TO_CAST);
        verifyCommandEventFor(TestRules.ITEM_COLOR_TO_CAST);

        verifyStateChangeEventFor(TestRules.ITEM_STRING_TO_CAST);
        verifyCommandEventFor(TestRules.ITEM_STRING_TO_CAST);

        verifyStateChangeEventFor(TestRules.ITEM_DATETIME_TO_CAST);
        verifyCommandEventFor(TestRules.ITEM_DATETIME_TO_CAST);

        verifyStateChangeEventFor(TestRules.ITEM_PLAYER_TO_CAST);
        verifyCommandEventFor(TestRules.ITEM_PLAYER_TO_CAST);

        verifyStateChangeEventFor(TestRules.ITEM_CONTACT_TO_CAST);

        verifyStateChangeEventFor(TestRules.ITEM_ROLLERSHUTTER_TO_CAST);
        verifyCommandEventFor(TestRules.ITEM_ROLLERSHUTTER_TO_CAST);

        verifyStateChangeEventFor(TestRules.ITEM_LOCATION_TO_CAST);
        verifyCommandEventFor(TestRules.ITEM_LOCATION_TO_CAST);

        verifyNoError();
    }

    @Test
    public void triggerRuleFromRule() throws IOException {
        sendCommand(TestRules.ITEM_RULE_FROM_RULE, JRuleSwitchItem.ON);
        verifyRuleWasExecuted(TestRules.NAME_TRIGGER_RULE_FROM_RULE);
        verifyRuleWasExecuted(TestRules.NAME_TRIGGER_ANOTHER_RULE);
        verifyNoError();
    }

    @Test
    public void nullTesting() throws IOException {
        sendCommand(TestRules.ITEM_TRIGGER_RULE, TestRules.COMMAND_NULL_TESTING);
        verifyRuleWasExecuted(TestRules.NAME_NULL_TESTING);
        verifyNoError();
    }

    @Test
    public void timers() throws IOException {
        sendCommand(TestRules.ITEM_TRIGGER_RULE, TestRules.COMMAND_TIMERS);
        verifyRuleWasExecuted(TestRules.NAME_TIMERS);
        verifyLogEntry("TIMER: '1'");
        verifyLogEntry("TIMER-REPEATING: '2'");
        verifyLogEntry("REPLACED TIMER: '1'");
        verifyLogEntry("REPLACED REPEATING TIMER: '1'");
        verifyNoError();
    }

    @Test
    public void debounce() throws IOException {
        sendCommand(TestRules.ITEM_TRIGGER_RULE, TestRules.COMMAND_DEBOUNCE);
        sendCommand(TestRules.ITEM_TRIGGER_RULE, TestRules.COMMAND_DEBOUNCE);
        sendCommand(TestRules.ITEM_TRIGGER_RULE, TestRules.COMMAND_DEBOUNCE);
        verifyRuleWasExecuted(TestRules.NAME_DEBOUNCE);
        verifyLogEntry("Counted debounces: '0'");
        verifyNoLogEntry("Counted debounces: '1'");
        verifyNoLogEntry("Counted debounces: '2'");
        verifyNoError();
    }

    @Test
    public void tagsAndMetadata() throws IOException {
        sendCommand(TestRules.ITEM_TRIGGER_RULE, TestRules.COMMAND_TAGS_AND_METADATA);
        verifyRuleWasExecuted(TestRules.NAME_TAGS_AND_METADATA);
        verifyLogEntry("Tags: '[Control, Light]'");
        verifyLogEntry(
                "Metadata: '{Speech=SetLightState, configuration={location=Livingroom}, semantics=Point_Control, configuration={relatesTo=Property_Light}}'");
        verifyNoError();
    }

    @Test
    public void triggerOnGroupStateChange() throws IOException {
        sendCommand(TestRules.ITEM_SWITCH_GROUP_MEMBER1, JRuleSwitchItem.ON);
        sendCommand(TestRules.ITEM_SWITCH_GROUP_MEMBER1, JRuleSwitchItem.OFF);
        verifyRuleWasExecuted(TestRules.NAME_TRIGGER_ON_GROUP_STATE_CHANGE);
        verifyLogEntry("rule trigger for change: ON");
        verifyLogEntry("rule trigger for change: OFF");
        verifyNoError();
    }

    @Test
    public void switchItemReceiveCommandSource() throws IOException {
        sendCommand(TestRules.ITEM_COMMAND_SOURCE_POST, "1");
        verifyRuleWasExecuted(TestRules.EVENT_COMMAND_SOURCE_POST);
        verifyRuleWasExecuted(TestRules.EVENT_COMMAND_SOURCE_INTERMEDIATE);
        verifyRuleWasExecuted(TestRules.EVENT_COMMAND_SOURCE_FINAL);
        verifyRuleWasExecuted(TestRules.EVENT_UPDATE_SOURCE);
        verifyRuleWasExecuted(TestRules.EVENT_CHANGED_SOURCE);
        verifyLogEntry("First rule received command. Source: org.openhab.core.io.rest");
        verifyLogEntry(
                "Intermediate rule received command. Source: org.openhab.automation.jrule.rules.user.TestRules$itemReceivedCommandSourcePost");
        verifyLogEntry(
                "Final rule received command. Source: org.openhab.automation.jrule.rules.user.TestRules$itemReceivedCommandSourceIntermediate");
        verifyLogEntry(
                "Rule received update. Source: org.openhab.automation.jrule.rules.user.TestRules$itemReceivedCommandSourceFinal");
        verifyLogEntry(
                "Item changed. Source: org.openhab.automation.jrule.rules.user.TestRules$itemReceivedCommandSourceFinal");
    }
}
