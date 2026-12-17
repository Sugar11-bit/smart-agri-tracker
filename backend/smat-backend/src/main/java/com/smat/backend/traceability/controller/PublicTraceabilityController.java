
package com.smat.backend.traceability.controller;

import com.smat.backend.traceability.service
        .TraceabilityPublicationService;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.smat.backend.farminglog.media.FarmingLogReadService;
import com.smat.backend.traceability.service.PublicPhotoPreview;
import org.springframework.http.MediaType;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/public/trace")
public class PublicTraceabilityController {

    private final TraceabilityPublicationService service;

    private final FarmingLogReadService photos;
    private final Semaphore photoSlots = new Semaphore(2, true);

    public PublicTraceabilityController(
            TraceabilityPublicationService service, FarmingLogReadService photos
    ) {

        this.service = service;
        this.photos = photos;
    }

    @GetMapping("/{token}/photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable UUID token, @PathVariable long photoId) {
        try {
            if (!photoSlots.tryAcquire(15, TimeUnit.SECONDS)) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Photo preview is busy");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Photo preview interrupted", ex);
        }

        try {
            var source = photos.readPublishedPhoto(token, photoId);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .contentType(MediaType.IMAGE_JPEG)
                    .body(PublicPhotoPreview.create(source.resource()));
        } finally {
            photoSlots.release();
        }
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
