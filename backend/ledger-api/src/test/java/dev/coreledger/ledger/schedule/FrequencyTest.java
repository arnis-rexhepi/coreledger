package dev.coreledger.ledger.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FrequencyTest {

    @Test
    void monthlyRunsStayOnTheOriginalDayWhenTheMonthAllowsIt() {
        LocalDate start = LocalDate.of(2026, 1, 31);
        assertThat(Frequency.MONTHLY.occurrence(start, 1)).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(Frequency.MONTHLY.occurrence(start, 2)).isEqualTo(LocalDate.of(2026, 3, 31));
        assertThat(Frequency.MONTHLY.occurrence(start, 3)).isEqualTo(LocalDate.of(2026, 4, 30));
    }

    @Test
    void weeklyAndDailyStepFromTheStart() {
        LocalDate start = LocalDate.of(2026, 12, 28);
        assertThat(Frequency.WEEKLY.occurrence(start, 1)).isEqualTo(LocalDate.of(2027, 1, 4));
        assertThat(Frequency.DAILY.occurrence(start, 5)).isEqualTo(LocalDate.of(2027, 1, 2));
    }
}
