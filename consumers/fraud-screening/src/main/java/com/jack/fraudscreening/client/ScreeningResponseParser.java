package com.jack.fraudscreening.client;

import com.jack.common.exception.NonRetryableException;
import com.jack.fraudscreening.client.xml.ScreeningResponseXml;
import com.jack.fraudscreening.enums.FraudDecision;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import java.io.StringReader;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.springframework.stereotype.Component;

/**
 * Turns the vendor's XML into a decision or an exception. The HTTP status is not
 * consulted here because the vendor reports errors with 200 as well as 500; the body
 * is the only reliable signal.
 */
@Component
public class ScreeningResponseParser {

    private final JAXBContext context;

    public ScreeningResponseParser() {
        try {
            this.context = JAXBContext.newInstance(ScreeningResponseXml.class);
        } catch (JAXBException e) {
            throw new IllegalStateException("Cannot set up the fraud response binding", e);
        }
    }

    public FraudDecision parse(String xml) {
        ScreeningResponseXml response = unmarshal(xml);

        if (response.error != null) {
            String detail = "fraud provider error %s: %s".formatted(response.error.code, response.error.message);
            // If the vendor does not say, assume it is worth another try.
            if (Boolean.FALSE.equals(response.error.retryable)) {
                throw new NonRetryableException(detail);
            }
            throw new RuntimeException(detail);
        }
        if (response.result == null || response.result.decision == null) {
            throw new RuntimeException("fraud provider response has neither a decision nor an error");
        }

        try {
            return FraudDecision.valueOf(response.result.decision.trim());
        } catch (IllegalArgumentException e) {
            // A decision we do not know must not be guessed at. Park it for a person to look at.
            throw new NonRetryableException("unknown fraud decision '%s'".formatted(response.result.decision));
        }
    }

    private ScreeningResponseXml unmarshal(String xml) {
        if (xml == null || xml.isBlank()) {
            throw new RuntimeException("fraud provider returned an empty body");
        }
        try {
            XMLStreamReader reader = hardenedFactory().createXMLStreamReader(new StringReader(xml));
            try {
                return (ScreeningResponseXml) context.createUnmarshaller().unmarshal(reader);
            } finally {
                reader.close();
            }
        } catch (JAXBException | XMLStreamException | ClassCastException e) {
            throw new RuntimeException("fraud provider returned XML that could not be read", e);
        }
    }

    /** This is third-party input: no DTDs and no external entities (XXE). */
    private static XMLInputFactory hardenedFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return factory;
    }
}
