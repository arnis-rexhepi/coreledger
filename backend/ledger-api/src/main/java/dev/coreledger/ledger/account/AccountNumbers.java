package dev.coreledger.ledger.account;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.Optional;

/**
 * IBAN-style account numbers: "CL", two check digits and 16 digits, e.g. CL68 4402 1937 5520 8814.
 * The check digits use the same mod-97 rule as real IBANs, so a mistyped digit is caught
 * before any money is sent to the wrong account.
 */
public final class AccountNumbers {

    private static final String COUNTRY = "CL";
    private static final BigInteger NINETY_SEVEN = BigInteger.valueOf(97);
    private static final SecureRandom RANDOM = new SecureRandom();

    private AccountNumbers() {}

    /** Creates a new random account number with valid check digits. */
    public static String generate() {
        StringBuilder digits = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            digits.append(RANDOM.nextInt(10));
        }
        String bban = digits.toString();
        int check = 98 - mod97(bban + lettersToDigits(COUNTRY) + "00");
        return COUNTRY + "%02d".formatted(check) + bban;
    }

    /**
     * Cleans up user input (spaces, lower case) and checks the format and check digits.
     * Returns empty if the number can't be valid.
     */
    public static Optional<String> normalize(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String compact = input.replaceAll("\\s", "").toUpperCase();
        if (!compact.matches("CL\\d{18}")) {
            return Optional.empty();
        }
        String rearranged = compact.substring(4) + lettersToDigits(compact.substring(0, 2)) + compact.substring(2, 4);
        return mod97(rearranged) == 1 ? Optional.of(compact) : Optional.empty();
    }

    /** Adds a space every four characters for display: CL68 4402 1937 5520 8814. */
    public static String format(String accountNumber) {
        return accountNumber.replaceAll("(.{4})(?!$)", "$1 ");
    }

    private static int mod97(String digits) {
        return new BigInteger(digits).mod(NINETY_SEVEN).intValue();
    }

    // IBAN rule: A=10, B=11, ... Z=35.
    private static String lettersToDigits(String letters) {
        StringBuilder result = new StringBuilder();
        for (char c : letters.toCharArray()) {
            result.append(c - 'A' + 10);
        }
        return result.toString();
    }
}
