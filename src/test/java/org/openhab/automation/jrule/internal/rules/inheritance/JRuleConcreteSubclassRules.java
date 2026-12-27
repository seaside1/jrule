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
 * The {@link JRuleConcreteSubclassRules} extends the concrete {@link JRuleConcreteBaseRules}
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleConcreteSubclassRules extends JRuleConcreteBaseRules {

    public static final String ITEM_CONCRETE_SUBCLASS = "item_concrete_subclass";

    @JRuleName("Concrete subclass rule")
    @JRuleWhenItemChange(item = ITEM_CONCRETE_SUBCLASS)
    public void concreteSubclassRule(JRuleEvent event) {
    }
}
