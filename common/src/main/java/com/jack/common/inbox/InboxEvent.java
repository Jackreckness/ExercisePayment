package com.jack.common.inbox;

import java.util.UUID;

/** A claimed inbox row. attempts includes the attempt that is about to run. */
public record InboxEvent(UUID eventId, String payload, int attempts) {
}
