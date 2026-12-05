package com.jack.fraudscreening.client.xml;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

/**
 * Only the elements this service reads are mapped. JAXB skips anything it does not
 * recognise, so the vendor can add elements without breaking us. RiskScore and Reasons
 * are not read: only the decision is recorded.
 */
@XmlRootElement(name = "ScreeningResponse")
@XmlAccessorType(XmlAccessType.FIELD)
public class ScreeningResponseXml {

    @XmlElement(name = "Result")
    public Result result;

    @XmlElement(name = "Error")
    public Error error;

    @XmlAccessorType(XmlAccessType.FIELD)
    public static class Result {

        @XmlElement(name = "Decision")
        public String decision;
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    public static class Error {

        @XmlElement(name = "Code")
        public String code;

        @XmlElement(name = "Message")
        public String message;

        @XmlElement(name = "Retryable")
        public Boolean retryable;
    }
}
