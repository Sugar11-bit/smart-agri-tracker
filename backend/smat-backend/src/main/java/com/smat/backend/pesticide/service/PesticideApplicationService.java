
package com.smat.backend.pesticide.service;

import com.smat.backend.pesticide.dto
        .PesticideApplicationRequest;

import com.smat.backend.pesticide.dto
        .PesticideApplicationResponse;

import com.smat.backend.pesticide.repository
        .PesticideApplicationRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.math.BigDecimal;

@Service
public class PesticideApplicationService {

    private final PesticideApplicationRepository repository;

    public PesticideApplicationService(
            PesticideApplicationRepository repository
    ) {
        this.repository = repository;
    }

    public List<PesticideApplicationRequest> validate(
            String activityType,
            List<PesticideApplicationRequest> requests
    ) {

        var items = requests == null
                ? List.<PesticideApplicationRequest>of()
                : requests;

        if (!"SPRAYING".equals(activityType)
                && !items.isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Pesticide data requires SPRAYING activity"
            );
        }

        var ids = new HashSet<UUID>();

        for (var item : items) {

            if (!ids.add(item.clientApplicationId())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Duplicate application UUID"
                );
            }

            boolean hasDose =
                    item.appliedDose() != null;

            boolean hasUnit =
                    item.doseUnit() != null
                            && !item.doseUnit().isBlank();

            if (hasDose != hasUnit
                    || (!hasDose && item.doseUnit() != null)) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Dose and unit must be provided together"
                );
            }

            if (item.phiDays() != null
                    && (
                    item.sourceReference() == null
                            || item.sourceReference().isBlank()
            )) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "PHI requires a source reference"
                );
            }
        }

        return items;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void saveNewApplications(
            Long logId,
            List<PesticideApplicationRequest> items
    ) {

        for (var item : items) {
            repository.insert(logId, item);
        }
    }

    public List<PesticideApplicationResponse>
    findByLogId(Long logId) {

        return repository.findByFarmingLogId(logId);
    }

    public void verifyRetry(
            Long logId,
            List<PesticideApplicationRequest> requests
    ) {

        var stored = repository.findByFarmingLogId(logId);

        if (stored.size() != requests.size()) {
            throw conflict();
        }

        var existing = new HashMap<
                UUID, PesticideApplicationResponse>();

        for (var item : stored) {
            existing.put(
                    item.clientApplicationId(),
                    item
            );
        }

        for (var request : requests) {

            var saved = existing.get(
                    request.clientApplicationId()
            );

            if (saved == null
                    || !Objects.equals(
                    saved.productName(),
                    request.productName()
            )
                    || !Objects.equals(
                    saved.activeIngredient(),
                    request.activeIngredient()
            )
                    || !sameDecimal(
                    saved.appliedDose(),
                    request.appliedDose()
            )
                    || !Objects.equals(
                    saved.doseUnit(),
                    request.doseUnit()
            )
                    || !Objects.equals(
                    saved.phiDays(),
                    request.phiDays()
            )
                    || !Objects.equals(
                    saved.sourceReference(),
                    request.sourceReference()
            )
                    || !Objects.equals(
                    saved.notes(),
                    request.notes()
            )) {

                throw conflict();
            }
        }
    }

    private boolean sameDecimal(
            BigDecimal a,
            BigDecimal b
    ) {
        if (a == null || b == null) {
            return a == b;
        }

        return a.compareTo(b) == 0;
    }

    private ResponseStatusException conflict() {
        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Pesticide application payload conflict"
        );
    }
}
