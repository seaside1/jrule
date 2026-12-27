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
package org.openhab.automation.jrule.internal.rules.inheritance;

import org.openhab.automation.jrule.rules.JRule;
import org.openhab.automation.jrule.rules.JRuleName;
import org.openhab.automation.jrule.rules.JRuleWhenItemChange;
import org.openhab.automation.jrule.rules.event.JRuleEvent;

/**
 * The {@link JRuleGenericBaseRules} is an abstract rule class with a type parameter, so subclasses that override its
 * rule methods with a concrete event type get compiler-generated bridge methods
 *
 * @author Arne Seime - Initial contribution
 */
public abstract class JRuleGenericBaseRules<E extends JRuleEvent> extends JRule {

    public static final String ITEM_GENERIC_BASE = "item_generic_base";
    public static final String ITEM_GENERIC_OVERRIDDEN = "item_generic_overridden";
    public static final String ITEM_GENERIC_REMOVED = "item_generic_removed";

    @JRuleName("Generic base rule")
    @JRuleWhenItemChange(item = ITEM_GENERIC_BASE)
    public void genericBaseRule(E event) {
    }

    @JRuleName("Generic overridden rule")
    @JRuleWhenItemChange(item = ITEM_GENERIC_OVERRIDDEN)
    public void genericOverriddenRule(E event) {
    }

    @JRuleName("Generic removed rule")
    @JRuleWhenItemChange(item = ITEM_GENERIC_REMOVED)
    public void genericRemovedRule(E event) {
    }
}
