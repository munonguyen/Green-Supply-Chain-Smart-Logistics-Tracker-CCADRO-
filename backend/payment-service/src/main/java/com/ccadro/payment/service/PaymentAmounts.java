package com.ccadro.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** VND is an integer; decimal rates are rounded once, explicitly, without floating-point sums. */
public final class PaymentAmounts {
    private PaymentAmounts() {}

    public static long portion(long amount, double rate) {
        if (amount < 0 || !Double.isFinite(rate) || rate < 0 || rate > 1)
            throw new IllegalArgumentException("Invalid payment amount or rate");
        return BigDecimal.valueOf(amount)
                .multiply(BigDecimal.valueOf(rate))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }
}
