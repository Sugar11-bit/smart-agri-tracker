
package com.smat.backend.traceability.controller;

import com.smat.backend.traceability.service
        .TraceabilityPublicationService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.smat.backend.farminglog.media.FarmingLogReadService;
import com.smat.backend.traceability.service.PublicPhotoPreview;
import org.springframework.http.MediaType;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/public/trace")
public class PublicTraceabilityController {

    private final TraceabilityPublicationService service;

    private final FarmingLogReadService photos;

    public PublicTraceabilityController(
            TraceabilityPublicationService service, FarmingLogReadService photos
    ) {

        this.service = service;
        this.photos = photos;
    }

    @GetMapping("/{token}/photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable UUID token, @PathVariable long photoId) {
        var source = photos.readPublishedPhoto(token, photoId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_JPEG)
                .body(PublicPhotoPreview.create(source.resource()));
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
