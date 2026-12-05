package com.jack.fraudscreening.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jack.common.exception.NonRetryableException;
import com.jack.fraudscreening.enums.FraudDecision;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ScreeningResponseParserTest {

    private final ScreeningResponseParser parser = new ScreeningResponseParser();

    @Test
    @DisplayName("Parse the vendor's sample response returns the decision")
    void Parse_VendorSample_ReturnsDecision() {
        FraudDecision decision = parser.parse("""
                <?xml version="1.0" encoding="UTF-8"?>
                <fs:ScreeningResponse xmlns:fs="urn:vendor:fraudscreen:v2">
                  <fs:Header>
                    <fs:RequestRef>PAY-7f3a9c</fs:RequestRef>
                    <fs:Timestamp>2026-11-12T09:15:22+13:00</fs:Timestamp>
                  </fs:Header>
                  <fs:Result>
                    <fs:Decision>REVIEW</fs:Decision> <!-- ACCEPT | REVIEW | DECLINE -->
                    <fs:RiskScore>72.50</fs:RiskScore>
                    <fs:Reasons>
                      <fs:Reason code="R104">New payee</fs:Reason>
                      <fs:Reason code="R221">Amount above customer average</fs:Reason>
                    </fs:Reasons>
                  </fs:Result>
                </fs:ScreeningResponse>
                """);

        assertThat(decision).isEqualTo(FraudDecision.REVIEW);
    }

    @Test
    @DisplayName("Parse with unknown elements and attributes ignores them")
    void Parse_UnknownElements_IgnoresThem() {
        FraudDecision decision = parser.parse("""
                <fs:ScreeningResponse xmlns:fs="urn:vendor:fraudscreen:v2" schemaVersion="2.3">
                  <fs:Header>
                    <fs:RequestRef>PAY-7f3a9c</fs:RequestRef>
                    <fs:Region>APAC</fs:Region>
                  </fs:Header>
                  <fs:Result>
                    <fs:Decision>ACCEPT</fs:Decision>
                    <fs:ModelVersion>2027.1</fs:ModelVersion>
                    <fs:RiskScore>3.10</fs:RiskScore>
                    <fs:Signals><fs:Signal weight="0.4">device-known</fs:Signal></fs:Signals>
                  </fs:Result>
                  <fs:Billing><fs:Units>1</fs:Units></fs:Billing>
                </fs:ScreeningResponse>
                """);

        assertThat(decision).isEqualTo(FraudDecision.ACCEPT);
    }

    @Test
    @DisplayName("Parse with the decision field renamed throws a retryable exception")
    void Parse_DecisionFieldRenamed_ThrowsUnavailable() {
        assertThatThrownBy(() -> parser.parse("""
                <fs:ScreeningResponse xmlns:fs="urn:vendor:fraudscreen:v2">
                  <fs:Result><fs:Outcome>ACCEPT</fs:Outcome><fs:RiskScore>3.10</fs:RiskScore></fs:Result>
                </fs:ScreeningResponse>
                """)).isExactlyInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("Parse a non-retryable error throws a final exception")
    void Parse_NonRetryableError_ThrowsRejected() {
        assertThatThrownBy(() -> parser.parse(error("REQ-422", "Unsupported currency", "false")))
                .isInstanceOf(NonRetryableException.class)
                .hasMessageContaining("REQ-422");
    }

    @Test
    @DisplayName("Parse an unknown decision throws a final exception")
    void Parse_UnknownDecision_ThrowsRejected() {
        assertThatThrownBy(() -> parser.parse("""
                <fs:ScreeningResponse xmlns:fs="urn:vendor:fraudscreen:v2">
                  <fs:Result><fs:Decision>ESCALATE</fs:Decision><fs:RiskScore>50.00</fs:RiskScore></fs:Result>
                </fs:ScreeningResponse>
                """)).isInstanceOf(NonRetryableException.class)
                .hasMessageContaining("ESCALATE");
    }

    @Test
    @DisplayName("Parse with a DOCTYPE refuses external entities")
    void Parse_Doctype_RefusesExternalEntities() {
        String xxe = """
                <?xml version="1.0"?>
                <!DOCTYPE r [<!ENTITY secret SYSTEM "file:///etc/passwd">]>
                <fs:ScreeningResponse xmlns:fs="urn:vendor:fraudscreen:v2">
                  <fs:Result>
                    <fs:Decision>ACCEPT</fs:Decision>
                    <fs:RiskScore>1.00</fs:RiskScore>
                    <fs:Reasons><fs:Reason code="R1">&secret;</fs:Reason></fs:Reasons>
                  </fs:Result>
                </fs:ScreeningResponse>
                """;

        assertThatThrownBy(() -> parser.parse(xxe)).isExactlyInstanceOf(RuntimeException.class);
    }

    private static String error(String code, String message, String retryable) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <fs:ScreeningResponse xmlns:fs="urn:vendor:fraudscreen:v2">
                  <fs:Error>
                    <fs:Code>%s</fs:Code>
                    <fs:Message>%s</fs:Message>
                    <fs:Retryable>%s</fs:Retryable>
                  </fs:Error>
                </fs:ScreeningResponse>
                """.formatted(code, message, retryable);
    }
}
