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

import java.util.Set;
import java.util.stream.Collectors;

import org.openhab.automation.jrule.internal.handler.JRuleEventHandler;
import org.openhab.automation.jrule.rules.value.JRuleRefreshValue;
import org.openhab.automation.jrule.rules.value.JRuleValue;

/**
 * The {@link JRuleGroupItem} JRule Item
 *
 * @author Robert Delbrück - Initial contribution
 */
public interface JRuleGroupItem<I extends JRuleItem> extends JRuleItem {
    @Deprecated
    default Set<String> members() {
        return JRuleEventHandler.get().getGroupMemberNames(getName(), false);
    }

    default Set<? extends JRuleItem> memberItems() {
        return memberItems(false);
    }

    default Set<? extends JRuleItem> memberItems(boolean recursive) {
        return JRuleEventHandler.get().getGroupMemberItems(getName(), recursive).stream().collect(Collectors.toSet());
    }

    /**
     * A group is considered different if any of its (recursive, non-group) members differs from the value. The
     * state of the group itself is not used, since it is either an aggregation that can hide differing members, or
     * not set at all for groups without an aggregation function. A group without members falls back to its own
     * state.
     *
     * @param value value to compare the member states with
     * @return true if the state of any member differs from the value
     */
    @Override
    default boolean isStateDifferentFrom(JRuleValue value) {
        // Not memberItems(true): typed groups cast every member to their own item type, which fails for members of
        // other types and for untyped subgroups
        // Members whose type cannot take the value (e.g. a String item in a Switch group) are ignored: their state can
        // never match, so they would make every call send
        Set<JRuleItem> members = JRuleEventHandler.get().getGroupMemberItems(getName(), true).stream()
                .filter(item -> !item.isGroup())
                .filter(item -> JRuleEventHandler.get().acceptsValue(item.getName(), value))
                .collect(Collectors.toSet());
        if (members.isEmpty()) {
            return JRuleItem.super.isStateDifferentFrom(value);
        }
        return members.stream().anyMatch(item -> item.isStateDifferentFrom(value));
    }

    /**
     * Sends the command to the group only. openHAB forwards a group command to every member itself (recursively
     * through subgroups), so sending it to the members here as well would deliver it more than once. State updates
     * are different: openHAB does not forward them, which is why the postUpdate methods update the members too.
     *
     * @param command command to send to the group
     */
    default void sendUncheckedCommand(JRuleValue command) {
        JRuleEventHandler.get().sendCommand(getName(), command);
    }

    default void postUncheckedUpdate(JRuleValue state) {
        JRuleEventHandler.get().postUpdate(getName(), state);
        JRuleEventHandler.get().getGroupMemberItems(getName(), false).forEach(i -> i.postUncheckedUpdate(state));
    }

    default void postUpdate(JRuleRefreshValue state) {
        JRuleEventHandler.get().postUpdate(getName(), state);
        JRuleEventHandler.get().getGroupMemberItems(getName(), false).forEach(i -> i.postUncheckedUpdate(state));
    }

    default void postNullUpdate() {
        JRuleEventHandler.get().postUpdate(getName(), null);
        JRuleEventHandler.get().getGroupMemberItems(getName(), false).forEach(JRuleItem::postNullUpdate);
    }

    @Override
    default boolean isGroup() {
        return true;
    }
}
