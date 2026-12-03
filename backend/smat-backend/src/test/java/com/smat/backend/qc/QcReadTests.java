package com.smat.backend.qc;

import com.smat.backend.farminglog.entity.FarmingLog;
import com.smat.backend.farminglog.media.FarmingLogMediaAccessService;
import com.smat.backend.farminglog.media.FarmingLogReadService;
import com.smat.backend.farminglog.repository.FarmingLogRepository;
import com.smat.backend.pesticide.dto.PesticideApplicationResponse;
import com.smat.backend.pesticide.service.PesticideApplicationService;
import com.smat.backend.qc.dto.QcPhiAssessment.Status;
import com.smat.backend.qc.service.QcAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QcReadTests {
    @TempDir Path storage;
    private JdbcTemplate jdbc;
    private FarmingLogRepository logs;
    private FarmingLogMediaAccessService farmerAccess;
    private FarmingLogReadService service;
    private PesticideApplicationService pesticides;
    private Jwt jwt;

    @BeforeEach
    void setUp() throws Exception {
        // Keep one connection alive for the lifetime of this isolated test database.
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("CREATE TABLE users(id BIGINT PRIMARY KEY, is_active BOOLEAN)");
        jdbc.execute("CREATE TABLE organizations(id BIGINT PRIMARY KEY, status VARCHAR)");
        jdbc.execute("CREATE TABLE plots(id BIGINT PRIMARY KEY, organization_id BIGINT, status VARCHAR)");
        jdbc.execute("CREATE TABLE organization_memberships(id BIGINT PRIMARY KEY, user_id BIGINT, organization_id BIGINT, role VARCHAR, is_active BOOLEAN)");
        jdbc.execute("CREATE TABLE plot_assignments(membership_id BIGINT, organization_id BIGINT, plot_id BIGINT, assigned_at TIMESTAMP WITH TIME ZONE, ended_at TIMESTAMP WITH TIME ZONE)");
        jdbc.execute("CREATE TABLE farming_logs(id BIGINT PRIMARY KEY, organization_id BIGINT, plot_id BIGINT)");
        jdbc.execute("CREATE TABLE farming_log_photos(id BIGINT PRIMARY KEY, farming_log_id BIGINT, client_photo_id UUID, content_type VARCHAR, file_size BIGINT, file_name VARCHAR)");
        jdbc.execute("CREATE TABLE farming_log_locations(farming_log_id BIGINT, latitude DOUBLE, longitude DOUBLE, accuracy_meters DOUBLE, captured_at TIMESTAMP WITH TIME ZONE)");
        jdbc.update("INSERT INTO users VALUES(1, TRUE)");
        jdbc.update("INSERT INTO organizations VALUES(2, 'ACTIVE')");
        jdbc.update("INSERT INTO plots VALUES(3,2,'ACTIVE')");
        jdbc.update("INSERT INTO organization_memberships VALUES(4,1,2,'QC',TRUE)");
        jdbc.update("INSERT INTO plot_assignments VALUES(4,2,3,?,NULL)", OffsetDateTime.now().minusDays(1));
        jdbc.update("INSERT INTO farming_logs VALUES(5,2,3),(6,2,99)");
        jdbc.update("INSERT INTO farming_log_photos VALUES(7,5,?,'image/png',3,'photo.png')", UUID.randomUUID());
        jdbc.update("INSERT INTO farming_log_locations VALUES(5,10,106,4,?)", OffsetDateTime.now());
        Files.write(storage.resolve("photo.png"), new byte[]{1,2,3});
        logs = mock(FarmingLogRepository.class);
        farmerAccess = mock(FarmingLogMediaAccessService.class);
        var log = new FarmingLog(UUID.randomUUID(),2L,8L,3L,9L,10L,
                "WATERING",LocalDate.now(), "notes", OffsetDateTime.now());
        when(logs.findById(5L)).thenReturn(Optional.of(log));
        pesticides = mock(PesticideApplicationService.class);
        service = new FarmingLogReadService(jdbc, farmerAccess, storage.toString(),
                new QcAccessService(jdbc), logs, pesticides);
        jwt = Jwt.withTokenValue("test-only").header("alg","HS256").subject("1").build();
    }

    @Test void assignedQcReadsDetailGpsAndQcPhotoPath() {
        var detail = service.getQcDetail(jwt,5L,null,false);
        assertEquals(8L, detail.log().farmerUserId());
        assertEquals("/api/v1/qc/farming-logs/5/photos/7", detail.photos().get(0).downloadPath());
        assertEquals(10, detail.location().latitude());
        verifyNoInteractions(farmerAccess);
    }

    @Test void assignedQcReadsPhoto() throws Exception {
        assertArrayEquals(new byte[]{1,2,3},
                service.readQcPhoto(jwt,5L,7L).resource().getContentAsByteArray());
    }

    @Test void revokedAssignmentDeniesDetailAndPhoto() {
        jdbc.update("UPDATE plot_assignments SET ended_at=CURRENT_TIMESTAMP");
        forbidden(() -> service.getQcDetail(jwt,5L,null,false));
        forbidden(() -> service.readQcPhoto(jwt,5L,7L));
        verifyNoInteractions(logs);
    }

    @Test void otherPlotAndRoleAreDenied() {
        forbidden(() -> service.getQcDetail(jwt,6L,null,false));
        jdbc.update("UPDATE organization_memberships SET role='FARMER'");
        forbidden(() -> service.getQcDetail(jwt,5L,null,false));
    }

    @Test void otherOrganizationAndFutureAssignmentAreDenied() {
        jdbc.update("UPDATE organization_memberships SET organization_id=20");
        forbidden(() -> service.readQcPhoto(jwt,5L,7L));
        jdbc.update("UPDATE organization_memberships SET organization_id=2");
        jdbc.update("UPDATE plot_assignments SET assigned_at=?", OffsetDateTime.now().plusDays(1));
        forbidden(() -> service.getQcDetail(jwt,5L,null,false));
    }

    @Test void inactiveMembershipAndUserAreDenied() {
        jdbc.update("UPDATE organization_memberships SET is_active=FALSE");
        forbidden(() -> service.getQcDetail(jwt,5L,null,false));
        jdbc.update("UPDATE organization_memberships SET is_active=TRUE");
        jdbc.update("UPDATE users SET is_active=FALSE");
        forbidden(() -> service.readQcPhoto(jwt,5L,7L));
    }

    @Test void photoMustBelongToRequestedLogAndStayInStorage() {
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.readQcPhoto(jwt,5L,99L)).getStatusCode().value());
        jdbc.update("UPDATE farming_log_photos SET file_name='../outside.png'");
        forbidden(() -> service.readQcPhoto(jwt,5L,7L));
    }

    @Test void farmerEntryStillRequiresFarmerAccess() {
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN))
                .when(farmerAccess).requireWritableLog(jwt,5L);
        forbidden(() -> service.getDetail(jwt,5L));
        forbidden(() -> service.readPhoto(jwt,5L,7L));
    }

    @Test void qcChecksLongestDeclaredPhiAndRequiresVerifiedSources() {
        var sprayed = LocalDate.of(2026, 11, 25);
        var log = new FarmingLog(UUID.randomUUID(), 2L, 8L, 3L, 9L, 10L,
                "SPRAYING", sprayed, null, OffsetDateTime.now());
        when(logs.findById(5L)).thenReturn(Optional.of(log));
        var first = application(1L, 0, "Nhãn thuốc");
        var second = application(2L, 7, "Nhãn thuốc");
        when(pesticides.findByLogId(5L)).thenReturn(java.util.List.of(first, second));

        var detail = service.getQcDetail(jwt, 5L, sprayed.plusDays(7), true);
        assertEquals(2, detail.pesticideApplications().size());
        assertEquals(sprayed.plusDays(7), detail.phiAssessment().earliestHarvestDate());
        assertEquals(Status.PASS, detail.phiAssessment().status());
        assertEquals(Status.FAIL,
                service.getQcDetail(jwt, 5L, sprayed.plusDays(6), true).phiAssessment().status());
        assertEquals(Status.UNKNOWN,
                service.getQcDetail(jwt, 5L, sprayed.plusDays(8), false).phiAssessment().status());

        when(pesticides.findByLogId(5L)).thenReturn(java.util.List.of(first, application(3L, null, null)));
        assertEquals(Status.UNKNOWN,
                service.getQcDetail(jwt, 5L, sprayed.plusDays(8), true).phiAssessment().status());
    }

    private PesticideApplicationResponse application(long id, Integer days, String source) {
        return new PesticideApplicationResponse(id, 5L, UUID.randomUUID(), "Test product",
                null, null, null, days, source, null);
    }

    private void forbidden(Runnable action) {
        assertEquals(403, assertThrows(ResponseStatusException.class,action::run)
                .getStatusCode().value());
    }
}
