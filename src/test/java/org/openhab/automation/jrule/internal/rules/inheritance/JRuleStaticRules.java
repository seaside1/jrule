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

import java.util.concurrent.atomic.AtomicInteger;

import org.openhab.automation.jrule.rules.JRule;
import org.openhab.automation.jrule.rules.JRuleName;
import org.openhab.automation.jrule.rules.JRuleWhenItemChange;

/**
 * The {@link JRuleStaticRules} declares a static rule method
 *
 * @author Arne Seime - Initial contribution
 */
public class JRuleStaticRules extends JRule {

    public static final String ITEM_STATIC = "item_static";
    public static final AtomicInteger STATIC_RULE_CALLS = new AtomicInteger();

    @JRuleName("Static rule")
    @JRuleWhenItemChange(item = ITEM_STATIC)
    public static void staticRule() {
        STATIC_RULE_CALLS.incrementAndGet();
    }
}
