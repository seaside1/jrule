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
 * The {@link JRuleConcreteBaseRules} is a concrete rule class that is also extended: it registers its rules itself,
 * so subclasses must not register them again
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleConcreteBaseRules extends JRule {

    public static final String ITEM_CONCRETE_BASE = "item_concrete_base";

    @JRuleName("Concrete base rule")
    @JRuleWhenItemChange(item = ITEM_CONCRETE_BASE)
    public void concreteBaseRule(JRuleEvent event) {
    }
}
