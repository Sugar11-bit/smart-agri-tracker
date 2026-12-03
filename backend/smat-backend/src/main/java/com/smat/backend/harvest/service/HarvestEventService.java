
package com.smat.backend.harvest.service;

import com.smat.backend.harvest.dto.*;
import com.smat.backend.harvest.repository
        .HarvestEventRepository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

@Service
public class HarvestEventService {

    private final HarvestEventRepository repository;
    private final JdbcTemplate jdbc;

    public HarvestEventService(
            HarvestEventRepository repository,
            JdbcTemplate jdbc
    ) {
        this.repository = repository;
        this.jdbc = jdbc;
    }

    public record CreateResult(HarvestEventResponse event, boolean created) {}

    private record CycleInfo(
            LocalDate startDate,
            LocalDate endDate,
            String status
    ) {}

    private Long userId(Jwt jwt) {

        if (jwt == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED
            );
        }

        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED
            );
        }
    }

    private CycleInfo requireAssignedCycle(
            Long userId,
            Long cycleId
    ) {

        String sql = """
            SELECT
                c.start_date,
                c.end_date,
                c.status
            FROM production_cycles c

            JOIN plantings pl
                ON pl.id = c.planting_id
               AND pl.organization_id =
                   c.organization_id

            JOIN plots p
                ON p.id = pl.plot_id
               AND p.organization_id =
                   pl.organization_id

            JOIN organizations o
                ON o.id = p.organization_id

            WHERE c.id = ?
              AND p.status = 'ACTIVE'
              AND o.status = 'ACTIVE'

              AND EXISTS (
                  SELECT 1
                  FROM plot_assignments pa

                  JOIN organization_memberships m
                    ON m.id = pa.membership_id
                   AND m.organization_id =
                       pa.organization_id

                  JOIN users u
                    ON u.id = m.user_id

                  WHERE pa.plot_id = p.id
                    AND pa.organization_id =
                        p.organization_id
                    AND u.id = ?
                    AND u.is_active = TRUE
                    AND m.is_active = TRUE
                    AND m.role = 'FARMER'
                    AND pa.ended_at IS NULL
              )
            """;

        var rows = jdbc.query(
                sql,
                (rs, n) -> new CycleInfo(
                        rs.getObject(
                                "start_date",
                                LocalDate.class
                        ),
                        rs.getObject(
                                "end_date",
                                LocalDate.class
                        ),
                        rs.getString("status")
                ),
                cycleId,
                userId
        );

        if (rows.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Production cycle is not assigned"
            );
        }

        return rows.get(0);
    }
    public Long requireFarmerCycleAccess(
            Jwt jwt,
            Long cycleId
    ) {

        Long farmerId = userId(jwt);

        requireAssignedCycle(
                farmerId,
                cycleId
        );

        return farmerId;
    }

    @Transactional
    public CreateResult create(
            Jwt jwt,
            CreateHarvestEventRequest request
    ) {

        Long farmerId = userId(jwt);

        CycleInfo cycle = requireAssignedCycle(
                farmerId,
                request.productionCycleId()
        );

        var existing = repository.findByClientId(
                request.clientHarvestId()
        );

        if (existing.isPresent()) {

            return new CreateResult(
                    verifySame(
                            existing.get(),
                            farmerId,
                            request
                    ),
                    false
            );
        }

        if (!"ACTIVE".equals(cycle.status())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Production cycle is not active"
            );
        }

        LocalDate date = request.harvestDate();

        if (date.isBefore(cycle.startDate())
                || (cycle.endDate() != null
                && date.isAfter(cycle.endDate()))) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Harvest date is outside cycle"
            );
        }

        var inserted = repository.insert(
                farmerId,
                request
        );

        if (inserted.isPresent()) {

            return new CreateResult(
                    inserted.get(),
                    true
            );
        }

        var saved = repository.findByClientId(
                request.clientHarvestId()
        ).orElseThrow(() ->
                new ResponseStatusException(
                        HttpStatus.CONFLICT
                )
        );

        return new CreateResult(
                verifySame(saved, farmerId, request),
                false
        );
    }

    private HarvestEventResponse verifySame(
            HarvestEventResponse saved,
            Long farmerId,
            CreateHarvestEventRequest request
    ) {

        if (!Objects.equals(
                saved.farmerUserId(), farmerId)

                || !Objects.equals(
                saved.productionCycleId(),
                request.productionCycleId())

                || !Objects.equals(
                saved.harvestDate(),
                request.harvestDate())

                || saved.quantityKg().compareTo(
                request.quantityKg()) != 0

                || !Objects.equals(
                saved.productForm(),
                request.productForm())

                || !Objects.equals(
                saved.notes(),
                request.notes())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Harvest payload conflict"
            );
        }

        return saved;
    }

    @Transactional(readOnly = true)
    public List<HarvestEventResponse> getEvents(
            Jwt jwt,
            Long cycleId
    ) {

        Long farmerId = userId(jwt);

        requireAssignedCycle(farmerId, cycleId);

        return repository.findByCycle(
                cycleId,
                farmerId
        );
    }
}
