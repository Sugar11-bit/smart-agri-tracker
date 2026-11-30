
package com.smat.backend.farminglog.media;

import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me/farming-logs")
public class FarmingLogReadController {

    private final FarmingLogReadService service;

    public FarmingLogReadController(
            FarmingLogReadService service
    ) {
        this.service = service;
    }

    @GetMapping("/{logId}")
    public FarmingLogReadService.DetailResponse
    getDetail(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long logId
    ) {
        return service.getDetail(jwt, logId);
    }

    @GetMapping("/{logId}/photos/{photoId}")
    public ResponseEntity<Resource> getPhoto(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long logId,
            @PathVariable Long photoId
    ) {
        var photo = service.readPhoto(
                jwt, logId, photoId
        );

        return ResponseEntity.ok()
                .contentType(
                        MediaType.parseMediaType(
                                photo.contentType()
                        )
                )
                .cacheControl(
                        CacheControl.noStore()
                )
                .header(
                        "X-Content-Type-Options",
                        "nosniff"
                )
                .body(photo.resource());
    }
}
