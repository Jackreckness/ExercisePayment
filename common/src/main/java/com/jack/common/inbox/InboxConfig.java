package com.jack.common.inbox;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import tools.jackson.databind.json.JsonMapper;

/**
 * Switches itself on in any application that defines an {@link EventHandler} bean: each
 * consumer defines exactly one. The payment service has none, so it gets no inbox.
 */
@AutoConfiguration
@ConditionalOnClass(name = "org.springframework.jdbc.core.simple.JdbcClient")
@ConditionalOnBean(EventHandler.class)
@EnableScheduling
@EnableConfigurationProperties(InboxProperties.class)
public class InboxConfig {

    @Bean
    public InboxStore inboxStore(JdbcClient jdbc) {
        return new InboxStore(jdbc);
    }

    @Bean
    public InboxProcessor inboxProcessor(InboxStore inbox, JsonMapper jsonMapper, EventHandler handler,
                                         InboxProperties properties) {
        return new InboxProcessor(inbox, jsonMapper, handler, properties);
    }
}
