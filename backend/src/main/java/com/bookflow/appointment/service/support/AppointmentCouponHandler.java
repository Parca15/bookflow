package com.bookflow.appointment.service.support;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.promotion.entity.DiscountType;
import com.bookflow.promotion.entity.Promotion;
import com.bookflow.promotion.entity.PromotionStatus;
import com.bookflow.promotion.service.PromotionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Aplica y quita cupones de una cita, llevando la cuenta de usos de la promoción.
 * No guarda la cita: eso lo hace quien lo llama.
 */
@Component
@RequiredArgsConstructor
public class AppointmentCouponHandler {

    private final PromotionService promotionService;

    public void apply(Appointment appointment, Long companyId, String code) {
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new IllegalArgumentException(
                "No se puede aplicar un cupón a una cita cancelada."
            );
        }

        Promotion promotion = promotionService.findEntityByCode(companyId, code);

        Promotion previous = appointment.getPromotion();
        if (
            previous != null
                && previous.getId() != null
                && previous.getId().equals(promotion.getId())
        ) {
            throw new IllegalArgumentException(
                "Este cupón ya está aplicado a la cita."
            );
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal subtotal = AppointmentResponseBuilder.calculateSubtotal(appointment);

        validatePromotion(promotion, now, subtotal);

        BigDecimal discount = calculateDiscountAmount(promotion, subtotal);

        if (previous != null) {
            promotionService.decrementUsedCount(previous);
        }

        appointment.setPromotion(promotion);
        appointment.setCouponDiscountAmount(discount);
        appointment.setCouponAppliedAt(now);

        promotionService.incrementUsedCount(promotion);
    }

    public void remove(Appointment appointment) {
        if (appointment.getPromotion() != null) {
            promotionService.decrementUsedCount(appointment.getPromotion());
        }

        appointment.setPromotion(null);
        appointment.setCouponDiscountAmount(null);
        appointment.setCouponAppliedAt(null);
    }

    private void validatePromotion(
        Promotion promotion,
        LocalDateTime now,
        BigDecimal subtotal
    ) {
        if (promotion.getStatus() != PromotionStatus.ACTIVE) {
            throw new IllegalArgumentException(
                "Este cupón no está activo."
            );
        }

        if (
            now.isBefore(promotion.getStartDate())
                || now.isAfter(promotion.getEndDate())
        ) {
            throw new IllegalArgumentException(
                "Este cupón no está vigente."
            );
        }

        if (
            promotion.getMaxUses() != null
                && promotion.getUsedCount() != null
                && promotion.getUsedCount() >= promotion.getMaxUses()
        ) {
            throw new IllegalArgumentException(
                "Este cupón ya alcanzó su límite de usos."
            );
        }

        if (
            promotion.getMinPurchase() != null
                && subtotal.compareTo(promotion.getMinPurchase()) < 0
        ) {
            throw new IllegalArgumentException(
                "La cita no alcanza el monto mínimo para aplicar el cupón."
            );
        }
    }

    /** Porcentaje sobre el subtotal, o valor fijo; nunca más que el subtotal. */
    public static BigDecimal calculateDiscountAmount(
        Promotion promotion,
        BigDecimal subtotal
    ) {
        if (promotion.getDiscountType() == DiscountType.PERCENTAGE) {
            return subtotal
                .multiply(promotion.getDiscountValue())
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                .min(subtotal.setScale(2, RoundingMode.HALF_UP));
        }

        return promotion
            .getDiscountValue()
            .min(subtotal)
            .setScale(2, RoundingMode.HALF_UP);
    }
}
