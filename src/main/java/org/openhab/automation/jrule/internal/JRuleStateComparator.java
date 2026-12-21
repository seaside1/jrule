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
package org.openhab.automation.jrule.internal;

import java.math.BigDecimal;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.automation.jrule.rules.value.JRuleDecimalValue;
import org.openhab.automation.jrule.rules.value.JRulePercentValue;
import org.openhab.automation.jrule.rules.value.JRuleQuantityValue;
import org.openhab.automation.jrule.rules.value.JRuleValue;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.QuantityType;

/**
 * The {@link JRuleStateComparator} decides whether an item state differs from a value that is about to be sent as a
 * command or update. Used by the <code>sendCommandIfDifferent</code>/<code>postUpdateIfDifferent</code> item methods.
 *
 * @author Arne Seime - Initial contribution
 */
@NonNullByDefault
public final class JRuleStateComparator {

    /**
     * Numeric values whose difference is at most this fraction of their magnitude are considered equal. Only meant to
     * absorb floating point noise from double arithmetic (a double holds 15-17 significant digits), not real changes:
     * values are compared exactly up to 14 significant digits, so e.g. a counter at 1.7e9 that goes up by 1 is still
     * a change.
     */
    public static final BigDecimal RELATIVE_TOLERANCE = new BigDecimal("1e-14");

    private JRuleStateComparator() {
    }

    /**
     * @param currentState the current item state, converted to the same type as value, or null if the item state is
     *            NULL/UNDEF or cannot be converted
     * @param value the value about to be sent
     * @return true if the value should be sent
     */
    public static boolean isDifferent(@Nullable JRuleValue currentState, JRuleValue value) {
        if (currentState == null) {
            return true;
        }
        if (currentState instanceof JRuleQuantityValue currentQuantity
                && value instanceof JRuleQuantityValue newQuantity) {
            QuantityType<?> current = (QuantityType<?>) currentQuantity.getOhType();
            QuantityType<?> converted = ((QuantityType<?>) newQuantity.getOhType()).toUnit(current.getUnit());
            return converted == null || numericDifferent(current.toBigDecimal(), converted.toBigDecimal());
        }
        if (currentState instanceof JRuleDecimalValue currentDecimal && value instanceof JRuleDecimalValue newDecimal) {
            return numericDifferent(currentDecimal.getValue(), newDecimal.getValue());
        }
        if (currentState instanceof JRulePercentValue currentPercent && value instanceof JRulePercentValue newPercent) {
            return numericDifferent(((DecimalType) currentPercent.toOhState()).toBigDecimal(),
                    ((DecimalType) newPercent.toOhState()).toBigDecimal());
        }
        return !currentState.equals(value);
    }

    private static boolean numericDifferent(BigDecimal current, BigDecimal value) {
        BigDecimal difference = current.subtract(value).abs();
        if (difference.signum() == 0) {
            return false;
        }
        return difference.compareTo(current.abs().max(value.abs()).multiply(RELATIVE_TOLERANCE)) > 0;
    }
}
