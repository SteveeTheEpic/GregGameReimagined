package de.stevee.API.Craft;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public final class CraftMultiplier {
    public static final long MAXIMUM = Long.MAX_VALUE;
    private static final Pattern INPUT = Pattern.compile("(?:[0-9]*(?:M(?:m)?|B(?:b)?)?)?");
    private static final Pattern VALUE = Pattern.compile("([0-9]+)(Mm|Bb)?");

    private CraftMultiplier() { }

    public static Pattern inputPattern() {
        return INPUT;
    }

    public static boolean acceptsInput(String value) {
        return value != null && INPUT.matcher(value).matches();
    }

    public static long parse(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Multiplier must be a whole number from 1 to " + MAXIMUM);
        }
        Matcher matcher = VALUE.matcher(value);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Multiplier must be a whole number from 1 to " + MAXIMUM);
        }
        try {
            long multiplier = Long.parseLong(matcher.group(1));
            String suffix = matcher.group(2);
            if ("Mm".equals(suffix)) multiplier = Math.multiplyExact(multiplier, 1_000_000);
            if ("Bb".equals(suffix)) multiplier = Math.multiplyExact(multiplier, 1_000_000_000);
            if (multiplier < 1) {
                throw new IllegalArgumentException("Multiplier must be from 1 to " + MAXIMUM);
            }
            return multiplier;
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new IllegalArgumentException("Multiplier must be from 1 to " + MAXIMUM, exception);
        }
    }

    public static long effective(long customMultiplier, boolean control, boolean alt) {
        if (customMultiplier < 1 || customMultiplier > MAXIMUM) {
            throw new IllegalArgumentException("Multiplier must be from 1 to " + MAXIMUM);
        }
        long result;
        try {
            result = Math.multiplyExact(customMultiplier, control ? 25 : 1);
            result = Math.multiplyExact(result, alt ? 8 : 1);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Combined multiplier exceeds " + MAXIMUM, exception);
        }
        if (result > MAXIMUM) {
            throw new IllegalArgumentException("Combined multiplier exceeds " + MAXIMUM);
        }
        return result;
    }

    public static String formatCompact(long multiplier) {
        if (multiplier < 1) throw new IllegalArgumentException("Multiplier must be positive");
        if (multiplier >= 1_000_000_000_000L) {
            BigDecimal value = BigDecimal.valueOf(multiplier)
                    .round(new MathContext(4, RoundingMode.DOWN))
                    .stripTrailingZeros();
            return value.toString().replace("E+", "e").replace("E", "e");
        }
        long divisor;
        String suffix;
        if (multiplier >= 1_000_000_000L) {
            divisor = 1_000_000_000L;
            suffix = "Bb";
        } else if (multiplier >= 1_000_000L) {
            divisor = 1_000_000L;
            suffix = "Mm";
        } else if (multiplier >= 1_000L) {
            divisor = 1_000L;
            suffix = "k";
        } else {
            return Long.toString(multiplier);
        }
        BigDecimal value = BigDecimal.valueOf(multiplier)
                .divide(BigDecimal.valueOf(divisor), 3, RoundingMode.DOWN)
                .stripTrailingZeros();
        return value.toPlainString() + suffix;
    }
}
