package com.jack.fraudscreening.service;

import com.jack.common.event.PaymentSubmittedEvent;
import com.jack.common.inbox.EventHandler;
import com.jack.fraudscreening.client.FraudScreeningClient;
import com.jack.fraudscreening.client.PaymentServiceClient;
import com.jack.fraudscreening.dto.ScreeningRequest;
import com.jack.fraudscreening.enums.FraudDecision;
import com.jack.fraudscreening.repository.ScreeningRepository;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ScreeningService implements EventHandler {

    private static final Logger log = LoggerFactory.getLogger(ScreeningService.class);

    private final FraudScreeningClient provider;
    private final ScreeningRepository store;
    private final PaymentServiceClient paymentService;

    public ScreeningService(FraudScreeningClient provider, ScreeningRepository store,
                            PaymentServiceClient paymentService) {
        this.provider = provider;
        this.store = store;
        this.paymentService = paymentService;
    }

    /**
     * Two steps, each safe to repeat. The decision is stored before it is sent on, so if
     * the payment service cannot be reached, the next attempt sends the stored decision
     * instead of asking (and possibly paying) the provider again. The same holds for a
     * second event about the same payment.
     */
    @Override
    public void handle(PaymentSubmittedEvent event) {
        Optional<FraudDecision> stored = store.find(event.paymentId());
        FraudDecision decision = stored.orElseGet(() -> screen(event));
        paymentService.recordDecision(event.paymentId(), decision);
    }

    @Override
    public void gaveUp(PaymentSubmittedEvent event) {
        paymentService.recordFailure(event.paymentId());
    }

    private FraudDecision screen(PaymentSubmittedEvent event) {
        FraudDecision decision = provider.check(ScreeningRequest.from(event));
        store.save(event.paymentId(), decision);
        log.info("Payment {} screened: {}", event.paymentId(), decision);
        return decision;
    }
}
