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

import java.util.Optional;

import org.openhab.automation.jrule.exception.JRuleItemNotFoundException;
import org.openhab.automation.jrule.internal.JRuleUtil;
import org.openhab.automation.jrule.internal.handler.JRuleEventHandler;
import org.openhab.automation.jrule.internal.items.JRuleInternalRollershutterItem;
import org.openhab.automation.jrule.rules.value.*;

/**
 * The {@link JRuleRollershutterItem} JRule Item
 *
 * @author Robert Delbrück - Initial contribution
 */
public interface JRuleRollershutterItem extends JRuleItem {
    String STOP = "STOP";
    String MOVE = "MOVE";
    String UP = "UP";
    String DOWN = "DOWN";

    static JRuleRollershutterItem forName(String itemName) throws JRuleItemNotFoundException {
        return JRuleItemRegistry.get(itemName, JRuleInternalRollershutterItem.class);
    }

    static Optional<JRuleRollershutterItem> forNameOptional(String itemName) {
        return Optional.ofNullable(JRuleUtil.forNameWrapExceptionAsNull(() -> forName(itemName)));
    }

    /**
     * Sends a percent command
     * 
     * @param command command to send.
     */
    default void sendCommand(JRulePercentValue command) {
        sendUncheckedCommand(command);
    }

    /**
     * Sends a percent command only if current state is different
     *
     * @param command command to send
     */
    default void sendCommandIfDifferent(JRulePercentValue command) {
        if (isStateDifferentFrom(command)) {
            sendUncheckedCommand(command);
        }
    }

    /**
     * Sends a percent update
     * 
     * @param state update to send
     */
    default void postUpdate(JRulePercentValue state) {
        postUncheckedUpdate(state);
    }

    /**
     * Sends a percent update only if current state is different
     *
     * @param state update to send
     */
    default void postUpdateIfDifferent(JRulePercentValue state) {
        if (isStateDifferentFrom(state)) {
            postUncheckedUpdate(state);
        }
    }

    /**
     * Sends a percent command.
     * 
     * @param command as number via JRulePercentValue will be send.
     */
    default void sendCommand(int command) {
        sendUncheckedCommand(new JRulePercentValue(command));
    }

    /**
     * Sends a percent command only if current state is different
     *
     * @param command command to send
     */
    default void sendCommandIfDifferent(int command) {
        sendCommandIfDifferent(new JRulePercentValue(command));
    }

    /**
     * Sends a up/down command.
     *
     * @param command command to send.
     */
    default void sendCommand(JRuleUpDownValue command) {
        sendUncheckedCommand(command);
    }

    /**
     * Sends an up/down command only if current state is different
     *
     * @param command command to send
     */
    default void sendCommandIfDifferent(JRuleUpDownValue command) {
        if (isStateDifferentFrom(command)) {
            sendUncheckedCommand(command);
        }
    }

    /**
     * Sends a up/down update.
     *
     * @param state state to send.
     */
    default void postUpdate(JRuleUpDownValue state) {
        postUncheckedUpdate(state);
    }

    /**
     * Sends an up/down update only if current state is different
     *
     * @param state update to send
     */
    default void postUpdateIfDifferent(JRuleUpDownValue state) {
        if (isStateDifferentFrom(state)) {
            postUncheckedUpdate(state);
        }
    }

    /**
     * Sends a stop/move command.
     *
     * @param command command to send.
     */
    default void sendCommand(JRuleStopMoveValue command) {
        sendUncheckedCommand(command);
    }

    /**
     * Sends a percent update.
     * 
     * @param state as number via JRulePercentValue will be send.
     */
    default void postUpdate(int state) {
        postUncheckedUpdate(new JRulePercentValue(state));
    }

    /**
     * Sends a percent update only if current state is different
     *
     * @param state update to send
     */
    default void postUpdateIfDifferent(int state) {
        postUpdateIfDifferent(new JRulePercentValue(state));
    }

    default JRulePercentValue getStateAsPercent() {
        return JRuleEventHandler.get().getValue(getName(), JRulePercentValue.class);
    }
}
