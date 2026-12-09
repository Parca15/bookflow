package com.bookflow.automation.service;

/**
 * Normaliza teléfonos al formato que usa WhatsApp: solo dígitos, con indicativo
 * de país y sin "+" (por ejemplo 573001234567).
 */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    public static String toWhatsapp(String phone, String defaultCountryCode) {
        if (phone == null) {
            return null;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.isEmpty()) {
            return null;
        }
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        }
        if (digits.length() == 10 && defaultCountryCode != null && !defaultCountryCode.isBlank()) {
            return defaultCountryCode + digits;
        }
        return digits;
    }

    /** Dos teléfonos son el mismo si coinciden una vez normalizados. */
    public static boolean sameNumber(String a, String b, String defaultCountryCode) {
        String na = toWhatsapp(a, defaultCountryCode);
        String nb = toWhatsapp(b, defaultCountryCode);
        return na != null && na.equals(nb);
    }
}
