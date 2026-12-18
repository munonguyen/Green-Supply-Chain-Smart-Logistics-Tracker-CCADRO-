package com.ccadro.payment.observability;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface FinancialOperation {
    String value();
}
