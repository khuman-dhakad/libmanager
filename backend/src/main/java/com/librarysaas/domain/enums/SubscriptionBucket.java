package com.librarysaas.domain.enums;

public enum SubscriptionBucket {
    ACTIVE,
    EXPIRING_1_TO_3_DAYS,
    EXPIRING_4_TO_5_DAYS,
    BUFFER_DAYS,
    EXPIRED;

    public StudentStatus toStudentStatus() {
        return switch (this) {
            case ACTIVE -> StudentStatus.ACTIVE;
            case EXPIRING_1_TO_3_DAYS, EXPIRING_4_TO_5_DAYS -> StudentStatus.EXPIRING_SOON;
            case BUFFER_DAYS -> StudentStatus.BUFFER;
            case EXPIRED -> StudentStatus.EXPIRED;
        };
    }
}
