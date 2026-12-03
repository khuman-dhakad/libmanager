package com.librarysaas.security;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Normalizes Indian mobile phone numbers into strict E.164 format ({@code +91XXXXXXXXXX}).
 */
public final class PhoneNumberNormalizer {

    private static final Pattern INDIAN_10_DIGIT = Pattern.compile("^[6-9]\\d{9}$");

    private PhoneNumberNormalizer() {
    }

    public static String normalizeIndianMobile(String rawPhone) {
        Objects.requireNonNull(rawPhone, "Phone number must not be null");
        String stripped = rawPhone.replaceAll("[\\s\\-()]", "");
        if (stripped.startsWith("+91")) {
            stripped = stripped.substring(3);
        } else if (stripped.startsWith("91") && stripped.length() == 12) {
            stripped = stripped.substring(2);
        } else if (stripped.startsWith("0") && stripped.length() == 11) {
            stripped = stripped.substring(1);
        }

        if (!INDIAN_10_DIGIT.matcher(stripped).matches()) {
            throw new IllegalArgumentException("Invalid Indian mobile number format");
        }
        return "+91" + stripped;
    }

    public static String maskPhone(String normalizedPhone) {
        if (normalizedPhone == null || normalizedPhone.length() < 6) {
            return "****";
        }
        return normalizedPhone.substring(0, 3) + "******" + normalizedPhone.substring(normalizedPhone.length() - 4);
    }
}
