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
import org.openhab.automation.jrule.rules.event.JRuleItemEvent;

/**
 * The {@link JRuleGenericSubclassRules} binds the type parameter of {@link JRuleGenericBaseRules}, redefines one
 * inherited rule and removes another
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleGenericSubclassRules extends JRuleGenericBaseRules<JRuleItemEvent> {

    public static final String ITEM_GENERIC_OVERRIDING = "item_generic_overriding";

    @Override
    @JRuleName("Generic overriding rule")
    @JRuleWhenItemChange(item = ITEM_GENERIC_OVERRIDING)
    public void genericOverriddenRule(JRuleItemEvent event) {
    }

    // Overridden without rule annotations: the rule is not active in this subclass
    @Override
    public void genericRemovedRule(JRuleItemEvent event) {
    }
}
