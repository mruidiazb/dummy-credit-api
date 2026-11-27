package com.org1129.dummycredit.requests.domain;

public enum CreditRequestStatus {
    CREATED,
    DOCUMENT_VALIDATION,
    RISK_ANALYSIS,
    APPROVAL,
    APPROVED,
    DISBURSED,
    REJECTED;

    public String conditionValue() {
        return name().toLowerCase();
    }
}
