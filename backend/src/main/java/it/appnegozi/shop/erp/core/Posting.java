/*
 * Tradotto da ERPNext (erpnext/utilities/transaction_base.py: validate_posting_time;
 * erpnext/controllers/stock_controller.py: set_posting_datetime).
 * Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
 * Licenza GNU GPL v3, vedi backend/LICENSE. Modificato: traduzione in Java.
 */
package it.appnegozi.shop.erp.core;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/**
 * Data e ora di registrazione di un documento. Se il commerciante non le
 * sceglie ({@code setPostingTime} falso) valgono adesso, come in ERPNext; se
 * le sceglie può anche retrodatare, e il registro ricalcola da quel momento.
 */
public record Posting(LocalDate date, LocalTime time) {

    public static Posting of(boolean setPostingTime, LocalDate date, LocalTime time, Clock clock) {
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
        if (!setPostingTime) {
            return new Posting(now.toLocalDate(), now.toLocalTime());
        }
        if (date == null) {
            throw new ValidationError("La data di registrazione è obbligatoria");
        }
        LocalTime t = time != null ? time.truncatedTo(ChronoUnit.SECONDS) : LocalTime.MIDNIGHT;
        if (LocalDateTime.of(date, t).isAfter(now)) {
            throw new ValidationError("La data di registrazione non può essere nel futuro");
        }
        return new Posting(date, t);
    }

    public LocalDateTime datetime() {
        return LocalDateTime.of(date, time);
    }
}
