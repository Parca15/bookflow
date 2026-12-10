package com.bookflow.automation.service;

import com.bookflow.automation.dto.IntegrationDtos.AgendaItem;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WhatsappMenuBotAgendaTest {

    private static AgendaItem item(int day, int hour, String client) {
        return new AgendaItem(1L, LocalDate.of(2026, 12, day), LocalTime.of(hour, 0), LocalTime.of(hour, 45),
            client, "3001112233", List.of("Corte", "Barba"));
    }

    @Test
    void agendaForOneDayListsEachAppointment() {
        String text = WhatsappMenuBotService.agendaText(
            List.of(item(10, 9, "Laura Gómez"), item(10, 16, "Pedro Díaz")), true, "hoy");

        assertThat(text).startsWith("📋 Tus citas de hoy (jueves 10 de diciembre): 2 citas")
            .contains("• 9:00 a. m. a 9:45 a. m. · Laura Gómez (3001112233)")
            .contains("• 4:00 p. m. a 4:45 p. m. · Pedro Díaz")
            .contains("✂️ Corte, Barba");
    }

    @Test
    void agendaForSeveralDaysIsGroupedByDay() {
        String text = WhatsappMenuBotService.agendaText(
            List.of(item(10, 9, "Laura Gómez"), item(12, 10, "Pedro Díaz")), false, "los próximos 7 días");

        assertThat(text).startsWith("📋 Tus citas de los próximos 7 días: 2 citas")
            .contains("*Jueves 10 de diciembre*")
            .contains("*Sábado 12 de diciembre*");
        assertThat(text.indexOf("Laura")).isLessThan(text.indexOf("Sábado"));
    }
}
