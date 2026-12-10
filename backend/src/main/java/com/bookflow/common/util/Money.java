package com.bookflow.common.util;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/** Formato de pesos colombianos para mensajes al usuario: "$ 20.000". */
public final class Money {

    private static final Locale ES_CO = Locale.forLanguageTag("es-CO");

    private Money() {
    }

    public static String format(BigDecimal value) {
        NumberFormat format = NumberFormat.getCurrencyInstance(ES_CO);
        format.setMaximumFractionDigits(0);
        return format.format(value == null ? BigDecimal.ZERO : value);
    }
}
