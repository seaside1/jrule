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
 * The {@link JRuleAbstractBaseRules} is an abstract rule class whose rules are inherited by subclasses
 *
 * @author Arne Seime - Initial contribution
 */
public abstract class JRuleAbstractBaseRules extends JRule {

    public static final String ITEM_BASE = "item_base";
    public static final String ITEM_OVERRIDDEN = "item_overridden";
    public static final String ITEM_REMOVED = "item_removed";

    @JRuleName("Base rule")
    @JRuleWhenItemChange(item = ITEM_BASE)
    public void baseRule(JRuleEvent event) {
    }

    @JRuleName("Overridden rule")
    @JRuleWhenItemChange(item = ITEM_OVERRIDDEN)
    public void overriddenRule(JRuleEvent event) {
    }

    @JRuleName("Removed rule")
    @JRuleWhenItemChange(item = ITEM_REMOVED)
    public void removedRule(JRuleEvent event) {
    }
}
