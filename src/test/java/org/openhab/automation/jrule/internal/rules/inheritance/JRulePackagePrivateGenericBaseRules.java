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
 * The {@link JRulePackagePrivateGenericBaseRules} is a package-private generic rule class. Public subclasses get
 * visibility bridges for its public methods, which must not hide its rules
 *
 * @author Arne Seime - Initial contribution
 */
abstract class JRulePackagePrivateGenericBaseRules<E extends JRuleEvent> extends JRule {

    public static final String ITEM_PACKAGE_PRIVATE_GENERIC_BASE = "item_package_private_generic_base";

    @JRuleName("Package-private generic base rule")
    @JRuleWhenItemChange(item = ITEM_PACKAGE_PRIVATE_GENERIC_BASE)
    public void packagePrivateGenericBaseRule(E event) {
    }
}
