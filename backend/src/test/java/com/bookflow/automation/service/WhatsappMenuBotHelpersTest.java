package com.bookflow.automation.service;

import com.bookflow.automation.dto.IntegrationDtos.Slot;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WhatsappMenuBotHelpersTest {

    @Test
    void resolvesButtonsNumbersAndYesNo() {
        WhatsappMenuBotService.Draft draft = new WhatsappMenuBotService.Draft();
        draft.setOptions(List.of("svc:2", "svc:1", "no"));

        assertThat(WhatsappMenuBotService.resolveChoice("emp:3", "Ana", draft)).isEqualTo("emp:3");
        assertThat(WhatsappMenuBotService.resolveChoice(null, "2", draft)).isEqualTo("svc:1");
        assertThat(WhatsappMenuBotService.resolveChoice(null, " 1 ", draft)).isEqualTo("svc:2");
        assertThat(WhatsappMenuBotService.resolveChoice(null, "9", draft)).isNull();
        assertThat(WhatsappMenuBotService.resolveChoice(null, "Sí", draft)).isEqualTo("ok");
        assertThat(WhatsappMenuBotService.resolveChoice(null, "no", draft)).isEqualTo("no");
        assertThat(WhatsappMenuBotService.resolveChoice(null, "quiero un corte", draft)).isNull();
    }

    @Test
    void showsEachTimeOnceKeepingFirstEmployee() {
        List<Slot> slots = List.of(
            new Slot(2L, "Ana", LocalTime.of(8, 0), LocalTime.of(8, 30)),
            new Slot(1L, "Carlos", LocalTime.of(8, 0), LocalTime.of(8, 30)),
            new Slot(1L, "Carlos", LocalTime.of(8, 30), LocalTime.of(9, 0))
        );
        assertThat(WhatsappMenuBotService.distinctTimes(slots))
            .extracting(Slot::employeeName)
            .containsExactly("Ana", "Carlos");
    }

    @Test
    void formatsHoursAndTruncates() {
        assertThat(WhatsappMenuBotService.hour(LocalTime.of(0, 5))).isEqualTo("12:05 a. m.");
        assertThat(WhatsappMenuBotService.hour(LocalTime.of(14, 0))).isEqualTo("2:00 p. m.");
        assertThat(WhatsappMenuBotService.truncate("Corte y barba premium deluxe", 24)).hasSize(24).endsWith("…");
        assertThat(WhatsappMenuBotService.normalize("¡Menú!")).isEqualTo("menú");
    }
}
