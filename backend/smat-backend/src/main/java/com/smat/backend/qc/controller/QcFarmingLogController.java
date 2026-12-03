
package com.smat.backend.qc.controller;

import com.smat.backend.farminglog.media.FarmingLogReadService;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.smat.backend.qc.dto.QcFarmingLogItemResponse;
import com.smat.backend.qc.service.QcFarmingLogService;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/qc/farming-logs")
public class QcFarmingLogController {

    private final QcFarmingLogService service;
    private final FarmingLogReadService readService;

    public QcFarmingLogController(
            QcFarmingLogService service,
            FarmingLogReadService readService
    ) {
        this.service = service;
        this.readService = readService;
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

    @GetMapping("/{logId}")
    public FarmingLogReadService.QcDetailResponse getDetail(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long logId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate harvestDate,
            @RequestParam(defaultValue = "false") boolean referencesVerified
    ) {
        return readService.getQcDetail(jwt, logId, harvestDate, referencesVerified);
    }

    @GetMapping("/{logId}/photos/{photoId}")
    public ResponseEntity<Resource> getPhoto(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long logId,
            @PathVariable Long photoId
    ) {
        var photo = readService.readQcPhoto(jwt, logId, photoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.resource());
    }
}
