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

import java.util.*;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.openhab.automation.jrule.exception.JRuleItemNotFoundException;
import org.openhab.automation.jrule.internal.JRuleStateComparator;
import org.openhab.automation.jrule.internal.JRuleUtil;
import org.openhab.automation.jrule.internal.handler.JRuleEventHandler;
import org.openhab.automation.jrule.items.metadata.JRuleItemMetadata;
import org.openhab.automation.jrule.persistence.JRulePersistence;
import org.openhab.automation.jrule.rules.value.JRuleRefreshValue;
import org.openhab.automation.jrule.rules.value.JRuleValue;

/**
 * The {@link JRuleItem} JRule Item
 *
 * @author Robert Delbrück - Initial contribution
 */
public interface JRuleItem extends JRulePersistence {
    static JRuleItem forName(String itemName) throws JRuleItemNotFoundException {
        return JRuleItemRegistry.get(itemName);
    }

    static Optional<JRuleItem> forNameOptional(String itemName) {
        return Optional.ofNullable(JRuleUtil.forNameWrapExceptionAsNull(() -> forName(itemName)));
    }

    String getName();

    String getLabel();

    String getType();

    String getId();

    @NonNullByDefault
    Map<String, JRuleItemMetadata> getMetadata();

    void addMetadata(String namespace, JRuleItemMetadata metadata, boolean override);

    @NonNullByDefault
    List<String> getTags();

    /**
     * Returns all GroupItems, which this item belongs to -> this item is a member of the returning result
     * 
     * @return GroupItems which this items belongs to
     */
    default Set<JRuleGroupItem<? extends JRuleItem>> getGroupItems() {
        return getGroupItems(false);
    }

    /**
     * Returns all GroupItems, which this item belongs to -> this item is a member of the returning result
     *
     * @param recursive recursively up to the root or not
     * @return (recursively) all GroupItems which this items belongs to
     */
    default Set<JRuleGroupItem<? extends JRuleItem>> getGroupItems(boolean recursive) {
        return new HashSet<>(JRuleEventHandler.get().getGroupItems(getName(), recursive));
    }

    default String getStateAsString() {
        return getState().toString();
    }

    default JRuleValue getState() {
        return JRuleEventHandler.get().getValue(getName());
    }

    default <TD extends JRuleValue> TD getStateAs(Class<TD> type) {
        return JRuleEventHandler.get().getValue(getName(), type);
    }

    /**
     * Checks whether the current state of this item differs from the given value. The current state is first
     * converted to the type of the value (for example a dimmer at 50% is ON when compared to an on/off value).
     * Numeric values are compared with a small relative tolerance that only absorbs floating point noise,
     * quantities after conversion to the unit of the current state. A NULL/UNDEF state, or a state that cannot be
     * converted, is always considered different.
     *
     * @param value value to compare the current state with
     * @return true if the state differs from the value
     */
    default boolean isStateDifferentFrom(JRuleValue value) {
        JRuleValue currentState;
        try {
            currentState = getStateAs(value.getClass());
        } catch (RuntimeException e) {
            // The current state cannot be represented as the type of the new value
            return true;
        }
        return JRuleStateComparator.isDifferent(currentState, value);
    }

    default void sendUncheckedCommand(JRuleValue command) {
        JRuleEventHandler.get().sendCommand(getName(), command);
    }

    default void postUncheckedUpdate(JRuleValue state) {
        JRuleEventHandler.get().postUpdate(getName(), state);
    }

    default void postUpdate(JRuleRefreshValue state) {
        postUncheckedUpdate(state);
    }

    default void postNullUpdate() {
        JRuleEventHandler.get().postNull(getName());
    }

    default void postUndefUpdate() {
        JRuleEventHandler.get().postUndef(getName());
    }

    default boolean isGroup() {
        return false;
    }
}
