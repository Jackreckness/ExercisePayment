package com.jack.payment.enums;

public enum ScreeningStatus {
    /** No decision recorded yet. */
    PENDING,
    /** The provider returned a decision. */
    COMPLETED,
    /** The fraud-screening application gave up on this payment. It needs manual follow-up. */
    FAILED
}
