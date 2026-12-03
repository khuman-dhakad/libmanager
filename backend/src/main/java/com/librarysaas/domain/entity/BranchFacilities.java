package com.librarysaas.domain.entity;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Branch facility metadata persisted as JSONB in {@code branches.facilities}.
 */
public record BranchFacilities(
        boolean wifi,
        boolean ac,
        @JsonProperty("water_cooler") boolean waterCooler,
        boolean cctv,
        boolean library,
        boolean washroom
) {
    public static BranchFacilities defaults() {
        return new BranchFacilities(false, false, false, false, false, false);
    }
}
