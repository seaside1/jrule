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
 * The {@link JRulePackagePrivateBaseRules} is a package-private abstract rule class
 *
 * @author Arne Seime - Initial contribution
 */
abstract class JRulePackagePrivateBaseRules extends JRule {

    public static final String ITEM_PACKAGE_PRIVATE_BASE = "item_package_private_base";

    @JRuleName("Rule in package-private base class")
    @JRuleWhenItemChange(item = ITEM_PACKAGE_PRIVATE_BASE)
    public void packagePrivateBaseRule(JRuleEvent event) {
    }
}
