package dev.coreledger.ledger.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class AccountNumbersTest {

    @RepeatedTest(50)
    void generatedNumbersPassTheirOwnCheck() {
        String number = AccountNumbers.generate();
        assertThat(number).matches("CL\\d{18}");
        assertThat(AccountNumbers.normalize(number)).contains(number);
    }

    @Test
    void acceptsSpacesAndLowerCase() {
        String number = AccountNumbers.generate();
        String typed = AccountNumbers.format(number).toLowerCase();
        assertThat(AccountNumbers.normalize(typed)).contains(number);
    }

    @Test
    void catchesASingleMistypedDigit() {
        String number = AccountNumbers.generate();
        char last = number.charAt(number.length() - 1);
        char wrong = last == '9' ? '0' : (char) (last + 1);
        String typo = number.substring(0, number.length() - 1) + wrong;
        assertThat(AccountNumbers.normalize(typo)).isEmpty();
    }

    @Test
    void catchesTwoSwappedDigits() {
        String valid;
        do {
            valid = AccountNumbers.generate();
        } while (valid.charAt(6) == valid.charAt(7));
        String swapped = valid.substring(0, 6) + valid.charAt(7) + valid.charAt(6) + valid.substring(8);
        assertThat(AccountNumbers.normalize(swapped)).isEmpty();
    }

    @Test
    void formatsInGroupsOfFour() {
        assertThat(AccountNumbers.format("CL68440219375520881412")).isEqualTo("CL68 4402 1937 5520 8814 12");
    }

    @Test
    void shortensHolderNamesForLookups() {
        assertThat(AccountService.shortenName("Ana Lopez Garcia")).isEqualTo("Ana L. G.");
        assertThat(AccountService.shortenName("Ben")).isEqualTo("Ben");
    }
}
