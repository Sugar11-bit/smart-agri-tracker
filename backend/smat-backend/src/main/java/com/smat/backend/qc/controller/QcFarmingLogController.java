
package com.smat.backend.qc.controller;

import com.smat.backend.qc.dto.QcFarmingLogItemResponse;
import com.smat.backend.qc.service.QcFarmingLogService;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/qc/farming-logs")
public class QcFarmingLogController {

    private final QcFarmingLogService service;

    public QcFarmingLogController(
            QcFarmingLogService service
    ) {
        this.service = service;
    }

    @GetMapping
    public List<QcFarmingLogItemResponse> getLogs(

            @AuthenticationPrincipal Jwt jwt,

            @RequestParam Long organizationId,

            @RequestParam Long plotId

    ) {

        return service.getLogs(
                jwt,
                organizationId,
                plotId
        );
    }
}
