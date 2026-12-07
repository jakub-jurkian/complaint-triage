package com.complainttriage.order;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Facts about an order, computed relative to the application clock.
 *
 * @param orderValue            sum of the order payments in BRL
 * @param delivered             the delivery date exists and is not after today
 * @param estimatedDeliveryDate the estimated delivery date
 * @param delayDays             delivery date (or today, if not delivered) minus the estimated date; negative means days left
 * @param earlierComplaints     earlier tickets of the same customer
 */
public record OrderFacts(
        BigDecimal orderValue,
        boolean delivered,
        LocalDate estimatedDeliveryDate,
        int delayDays,
        int earlierComplaints) {
}
