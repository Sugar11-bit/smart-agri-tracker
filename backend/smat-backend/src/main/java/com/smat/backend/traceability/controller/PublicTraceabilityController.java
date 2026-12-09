
package com.smat.backend.traceability.controller;

import com.smat.backend.traceability.service
        .TraceabilityPublicationService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/public/trace")
public class PublicTraceabilityController {

    private final TraceabilityPublicationService service;

    public PublicTraceabilityController(
            TraceabilityPublicationService service
    ) {

        this.service = service;
    }

    @GetMapping("/{token}")
    public ResponseEntity<Map<String, Object>>
    getTrace(

            @PathVariable UUID token

    ) {

        return ResponseEntity.ok()

                .cacheControl(
                        CacheControl.noStore()
                )

                .body(
                        service.getPublicTrace(token)
                );
    }
}
