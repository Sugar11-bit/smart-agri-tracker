
package com.smat.backend.harvest.controller;

import com.smat.backend.harvest.dto.*;
import com.smat.backend.harvest.service
        .HarvestEventService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation
        .AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/me/harvest-events")
public class HarvestEventController {

    private final HarvestEventService service;

    public HarvestEventController(
            HarvestEventService service
    ) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<HarvestEventResponse>
    create(
            @AuthenticationPrincipal Jwt jwt,

            @Valid @RequestBody
            CreateHarvestEventRequest request
    ) {

        var result = service.create(jwt, request);

        return ResponseEntity
                .status(result.created() ? 201 : 200)
                .body(result.event());
    }

    @GetMapping
    public List<HarvestEventResponse> getEvents(

            @AuthenticationPrincipal Jwt jwt,

            @RequestParam Long productionCycleId

    ) {

        return service.getEvents(
                jwt,
                productionCycleId
        );
    }
}
