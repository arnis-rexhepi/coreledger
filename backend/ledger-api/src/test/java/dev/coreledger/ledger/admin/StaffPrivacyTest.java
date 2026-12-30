package dev.coreledger.ledger.admin;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StaffPrivacyTest {

    @Test
    void masksEmailsSoTheyCannotBeReadBack() {
        assertThat(StaffPrivacy.maskEmail("maria.k@gmail.com")).isEqualTo("m•••@g•••.com");
        assertThat(StaffPrivacy.maskEmail("tom@family-name.co.uk")).isEqualTo("t•••@f•••.uk");
    }

    @Test
    void handlesOddInputWithoutLeakingIt() {
        assertThat(StaffPrivacy.maskEmail("not-an-email")).isEqualTo("•••");
        assertThat(StaffPrivacy.maskEmail("x@localhost")).isEqualTo("x•••@•••");
        assertThat(StaffPrivacy.maskEmail(null)).isNull();
    }
}
