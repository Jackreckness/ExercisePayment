package com.jack.fraudscreening.dto;

import com.jack.common.event.PaymentSubmittedEvent;

public record ScreeningRequest(
        String requestRef,
        String sourceAccount,
        String destinationAccount,
        String destinationName,
        String amount,
        String currency) {

    public static ScreeningRequest from(PaymentSubmittedEvent event) {
        return new ScreeningRequest(
                "PAY-" + event.paymentId(),
                event.sourceAccount(),
                event.destinationAccount(),
                event.destinationName(),
                event.amount().toPlainString(),
                event.currency());
    }
}
