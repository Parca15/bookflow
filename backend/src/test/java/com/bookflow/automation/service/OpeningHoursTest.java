package com.bookflow.automation.service;

import com.bookflow.schedule.entity.Schedule;
import com.bookflow.schedule.entity.ScheduleDay;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OpeningHoursTest {

    private static Schedule schedule(ScheduleDay day, int from, int to) {
        Schedule s = new Schedule();
        s.setDayOfWeek(day);
        s.setStartTime(LocalTime.of(from, 0));
        s.setEndTime(LocalTime.of(to, 0));
        return s;
    }

    // 10 de diciembre de 2026 es jueves.
    private final List<Schedule> weekdays = List.of(
        schedule(ScheduleDay.MONDAY, 8, 19), schedule(ScheduleDay.THURSDAY, 8, 19),
        schedule(ScheduleDay.FRIDAY, 8, 19)
    );

    @Test
    void openDuringScheduleHours() {
        assertThat(IntegrationApiService.nextOpening(weekdays, LocalDateTime.of(2026, 12, 10, 10, 0))).isEmpty();
    }

    @Test
    void closedAtNightOpensNextMorning() {
        assertThat(IntegrationApiService.nextOpening(weekdays, LocalDateTime.of(2026, 12, 10, 21, 0)))
            .contains(LocalDateTime.of(2026, 12, 11, 8, 0));
        assertThat(IntegrationApiService.nextOpening(weekdays, LocalDateTime.of(2026, 12, 10, 6, 30)))
            .contains(LocalDateTime.of(2026, 12, 10, 8, 0));
    }

    @Test
    void closedOnWeekendOpensMonday() {
        assertThat(IntegrationApiService.nextOpening(weekdays, LocalDateTime.of(2026, 12, 12, 11, 0)))
            .contains(LocalDateTime.of(2026, 12, 14, 8, 0));
    }

    @Test
    void withoutSchedulesNoNotice() {
        assertThat(IntegrationApiService.nextOpening(List.of(), LocalDateTime.of(2026, 12, 12, 11, 0))).isEmpty();
    }
}
