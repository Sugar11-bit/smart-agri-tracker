
package com.smat.backend.traceability.controller;

import com.smat.backend.traceability.dto.*;

import com.smat.backend.traceability.service
        .TraceabilityPublicationService;

import com.smat.backend.harvest.dto
        .BatchVersionRequest;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation
        .AuthenticationPrincipal;

import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/qc/harvest-batches")
public class TraceabilityPublicationController {

    private final TraceabilityPublicationService service;

    public TraceabilityPublicationController(
            TraceabilityPublicationService service
    ) {

        this.service = service;
    }

    @PostMapping("/{batchId}/publish")
    public ResponseEntity<PublicationResponse>
    publish(

            @AuthenticationPrincipal Jwt jwt,

            @PathVariable Long batchId,

            @Valid @RequestBody
            PublishRequest request

    ) {

        var result = service.publish(
                jwt,
                batchId,
                request.version(),
                Boolean.TRUE.equals(request.includeApprovedPhotos())
        );

        return ResponseEntity

                .status(
                        result.created() ? 201 : 200
                )

                .body(result.publication());
    }

    @GetMapping("/{batchId}/publication")
    public PublicationResponse getPublication(

            @AuthenticationPrincipal Jwt jwt,

            @PathVariable Long batchId

    ) {

        return service.getPublication(
                jwt, batchId
        );
    }

    @PostMapping("/{batchId}/revoke")
    public PublicationResponse revoke(

            @AuthenticationPrincipal Jwt jwt,

            @PathVariable Long batchId,

            @Valid @RequestBody
            RevokeRequest request

    ) {

        return service.revoke(
                jwt,
                batchId,
                request
        );
    }

    @PostMapping("/{batchId}/reinspect")
    public ResponseEntity<Void> reinspect(

            @AuthenticationPrincipal Jwt jwt,

            @PathVariable Long batchId,

            @Valid @RequestBody
            BatchVersionRequest request

    ) {

        service.requestReinspection(
                jwt,
                batchId,
                request.version()
        );

        return ResponseEntity.noContent().build();
    }
}
