package com.smat.backend.pesticide.service;

import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class HarvestEligibilityService {

    public enum Status { PASS, FAIL, UNKNOWN }

    public record Result(Status status, LocalDate boundaryDate) {}

    public Result check(
            LocalDate applicationDate,
            Integer phiDays,
            LocalDate harvestDate,
            boolean referenceVerified
    ) {
        if (applicationDate == null || harvestDate == null
                || phiDays == null || phiDays < 0 || !referenceVerified) {
            return new Result(Status.UNKNOWN, null);
        }

        LocalDate boundaryDate = applicationDate.plusDays(phiDays);
        Status status = harvestDate.isBefore(boundaryDate) ? Status.FAIL : Status.PASS;
        return new Result(status, boundaryDate);
    }
}
