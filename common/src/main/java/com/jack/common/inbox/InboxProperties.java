package com.jack.common.inbox;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param maxAttempts  how many times an event is tried before it is marked FAILED
 * @param retryDelay   wait between attempts. It must be longer than one attempt can
 *                     take, because a claimed event is released again after this long.
 * @param pollInterval how often the inbox is checked for due events
 */
@ConfigurationProperties("inbox")
public record InboxProperties(
        @DefaultValue("5") int maxAttempts,
        @DefaultValue("10s") Duration retryDelay,
        @DefaultValue("1s") Duration pollInterval) {
}
