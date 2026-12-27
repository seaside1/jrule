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

import org.openhab.automation.jrule.rules.JRuleName;
import org.openhab.automation.jrule.rules.JRuleWhenItemChange;
import org.openhab.automation.jrule.rules.event.JRuleEvent;

/**
 * The {@link JRuleSubclassRules} extends {@link JRuleAbstractBaseRules}, adds a rule, redefines one inherited rule
 * and removes another
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleSubclassRules extends JRuleAbstractBaseRules {

    public static final String ITEM_SUBCLASS = "item_subclass";
    public static final String ITEM_OVERRIDING = "item_overriding";

    @JRuleName("Subclass rule")
    @JRuleWhenItemChange(item = ITEM_SUBCLASS)
    public void subclassRule(JRuleEvent event) {
    }

    @Override
    @JRuleName("Overriding rule")
    @JRuleWhenItemChange(item = ITEM_OVERRIDING)
    public void overriddenRule(JRuleEvent event) {
    }

    // Overridden without rule annotations: the rule is not active in this subclass
    @Override
    public void removedRule(JRuleEvent event) {
    }
}
