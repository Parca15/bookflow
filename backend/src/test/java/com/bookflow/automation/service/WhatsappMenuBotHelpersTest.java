package com.bookflow.automation.service;

import com.bookflow.automation.dto.IntegrationDtos.ContextResponse;
import com.bookflow.automation.dto.IntegrationDtos.EmployeeItem;
import com.bookflow.automation.dto.IntegrationDtos.ServiceItem;
import com.bookflow.automation.dto.IntegrationDtos.Slot;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
    void employeeWithoutServicesOffersEverything() {
        EmployeeItem all = new EmployeeItem(1L, "Ana", "Estilista", List.of());
        EmployeeItem nails = new EmployeeItem(2L, "Carlos", "Manicurista", List.of(7L, 8L));

        assertThat(all.offers(5L)).isTrue();
        assertThat(nails.offers(7L)).isTrue();
        assertThat(nails.offers(5L)).isFalse();
    }

    @Test
    void formatsHoursAndTruncates() {
        assertThat(WhatsappMenuBotService.hour(LocalTime.of(0, 5))).isEqualTo("12:05 a. m.");
        assertThat(WhatsappMenuBotService.hour(LocalTime.of(14, 0))).isEqualTo("2:00 p. m.");
        assertThat(WhatsappMenuBotService.truncate("Corte y barba premium deluxe", 24)).hasSize(24).endsWith("…");
        assertThat(WhatsappMenuBotService.normalize("¡Menú!")).isEqualTo("menú");
    }

    private static ContextResponse context(String instructions) {
        return new ContextResponse(1L, "Barbería", "3001234567", "America/Bogota",
            null, null, List.of(), List.of(), instructions, null, null, null);
    }

    @Test
    void depositMessageIncludesAmountAndPaymentInstructions() {
        LocalDate today = LocalDate.of(2026, 12, 10);
        String msg = WhatsappMenuBotService.depositMessage(
            new BigDecimal("20000"), context("Nequi 300 111 2222"), today.atTime(16, 30), today);

        assertThat(msg).contains("20.000").contains("Nequi 300 111 2222").contains("comprobante")
            .contains("antes de hoy a las 4:30 p. m.").contains("se cancela");
    }

    @Test
    void depositMessageWithoutInstructionsPointsToBusinessPhone() {
        String msg = WhatsappMenuBotService.depositMessage(
            new BigDecimal("20000"), context(" "), null, LocalDate.of(2026, 12, 10));

        assertThat(msg).contains("3001234567").doesNotContain("se cancela");
    }

    @Test
    void detectsServicesThatRequireDeposit() {
        assertThat(WhatsappMenuBotService.hasDeposit(
            new ServiceItem(1L, "Tinte", new BigDecimal("80000"), 90, new BigDecimal("30000")))).isTrue();
        assertThat(WhatsappMenuBotService.hasDeposit(
            new ServiceItem(2L, "Corte", new BigDecimal("20000"), 30, null))).isFalse();
    }

    @Test
    void detectsRequestsForAPerson() {
        assertThat(WhatsappMenuBotService.asksForHuman("Quiero hablar con un asesor")).isTrue();
        assertThat(WhatsappMenuBotService.asksForHuman("ASESORA por favor")).isTrue();
        assertThat(WhatsappMenuBotService.asksForHuman("me pasas con una persona?")).isTrue();
        assertThat(WhatsappMenuBotService.asksForHuman("puedo hablar con alguien")).isTrue();
        assertThat(WhatsappMenuBotService.asksForHuman("hola")).isFalse();
        assertThat(WhatsappMenuBotService.asksForHuman("personalizado")).isFalse();
        assertThat(WhatsappMenuBotService.asksForHuman("")).isFalse();
    }

    @Test
    void infoShowsAddressHoursContactAndPrices() {
        ContextResponse ctx = new ContextResponse(1L, "Barbería Sol", "3001234567", "America/Bogota",
            null, null,
            List.of(new com.bookflow.automation.dto.IntegrationDtos.ServiceItem(
                1L, "Corte", new java.math.BigDecimal("25000"), 30, null)),
            List.of(), null, "Calle 1 #2-3", "Lunes a sábado 8 a. m. – 7 p. m.", "3109998877");

        String info = WhatsappMenuBotService.infoText(ctx);

        assertThat(info).contains("*Barbería Sol*").contains("📍 Calle 1 #2-3")
            .contains("🕒 Lunes a sábado").contains("📞 3109998877")
            .contains("• Corte · $").contains("25.000").contains("30 min");
    }

    @Test
    void readsRatingsFromNumbersAndStars() {
        assertThat(WhatsappMenuBotService.ratingFrom("5")).isEqualTo(5);
        assertThat(WhatsappMenuBotService.ratingFrom(" 4 estrellas")).isEqualTo(4);
        assertThat(WhatsappMenuBotService.ratingFrom("3/5")).isEqualTo(3);
        assertThat(WhatsappMenuBotService.ratingFrom("⭐⭐⭐⭐")).isEqualTo(4);
        assertThat(WhatsappMenuBotService.ratingFrom("⭐️⭐️")).isEqualTo(2);
        assertThat(WhatsappMenuBotService.ratingFrom("6")).isNull();
        assertThat(WhatsappMenuBotService.ratingFrom("hola")).isNull();
        assertThat(WhatsappMenuBotService.ratingFrom("10")).isNull();
    }

    @Test
    void afterHoursTextSaysWhenTheyOpen() {
        LocalDate today = LocalDate.of(2026, 12, 10);
        assertThat(WhatsappMenuBotService.afterHoursText(LocalDateTime.of(2026, 12, 11, 8, 0), today))
            .contains("fuera del horario").contains("mañana a las 8:00 a. m. Igual")
            .doesNotContain("..");
        assertThat(WhatsappMenuBotService.whenOpen(LocalDateTime.of(2026, 12, 14, 9, 30), today))
            .isEqualTo("el lunes 14 de diciembre a las 9:30 a. m.");
    }
}
