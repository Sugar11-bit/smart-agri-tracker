package com.smat.backend.organization.controller;

import com.smat.backend.security.service.OrganizationAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/catalog")
public class AdminCatalogController {
    private final JdbcTemplate jdbc;
    private final OrganizationAccessService access;

    public AdminCatalogController(JdbcTemplate jdbc, OrganizationAccessService access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    private long userId(Jwt jwt) {
        if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        try { return Long.parseLong(jwt.getSubject()); }
        catch (NumberFormatException ex) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED); }
    }

    private void requireMembership(Jwt jwt, Long organizationId) {
        Integer count = jdbc.queryForObject("""
            SELECT COUNT(*) FROM organization_memberships m
            JOIN users u ON u.id = m.user_id
            WHERE m.organization_id = ? AND m.user_id = ?
              AND m.role = 'ADMIN' AND m.is_active = TRUE AND u.is_active = TRUE
            """, Integer.class, organizationId, userId(jwt));
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private void requireExistingAdmin(Jwt jwt) {
        Integer count = jdbc.queryForObject("""
            SELECT COUNT(*) FROM organization_memberships m
            JOIN users u ON u.id = m.user_id
            JOIN organizations o ON o.id = m.organization_id
            WHERE m.user_id = ? AND m.role = 'ADMIN'
              AND m.is_active = TRUE AND u.is_active = TRUE AND o.status = 'ACTIVE'
            """, Integer.class, userId(jwt));
        if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private String text(Map<String, Object> body, String key, int max) {
        Object value = body.get(key);
        String result = value == null ? "" : value.toString().trim();
        if (result.isEmpty() || result.length() > max) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + key);
        return result;
    }

    private Long positive(Map<String, Object> body, String key) {
        try {
            long value = Long.parseLong(String.valueOf(body.get(key)));
            if (value > 0) return value;
        } catch (NumberFormatException ignored) {}
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + key);
    }

    private BigDecimal area(Map<String, Object> body) {
        try {
            BigDecimal value = new BigDecimal(String.valueOf(body.get("areaHectares")));
            if (value.signum() > 0 && value.scale() <= 4 && value.precision() <= 12) return value;
        } catch (NumberFormatException ignored) {}
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid areaHectares");
    }

    private LocalDate date(Map<String, Object> body, String key, boolean required) {
        Object raw = body.get(key);
        if (raw == null || raw.toString().isBlank()) {
            if (!required) return null;
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + key);
        }
        try { return LocalDate.parse(raw.toString()); }
        catch (RuntimeException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + key); }
    }

    private Integer year(Map<String, Object> body) {
        Object raw = body.get("cycleYear");
        if (raw == null || raw.toString().isBlank()) return null;
        try {
            int value = Integer.parseInt(raw.toString());
            if (value >= 1900 && value <= 2200) return value;
        } catch (NumberFormatException ignored) {}
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cycleYear");
    }

    private String table(String kind) {
        return switch (kind) {
            case "farms", "plots", "plantings", "production-cycles" ->
                    kind.equals("production-cycles") ? "production_cycles" : kind;
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
    }

    private Map<String, Object> row(String table, Long orgId, Long id) {
        return jdbc.query("SELECT * FROM " + table + " WHERE organization_id = ? AND id = ?",
                (rs, n) -> {
                    var md = rs.getMetaData();
                    java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
                    for (int i = 1; i <= md.getColumnCount(); i++) result.put(md.getColumnLabel(i), rs.getObject(i));
                    return result;
                }, orgId, id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/organizations")
    public List<Map<String, Object>> organizations(@AuthenticationPrincipal Jwt jwt) {
        return jdbc.queryForList("""
            SELECT o.id, o.org_code, o.org_name, o.status
            FROM organizations o JOIN organization_memberships m ON m.organization_id = o.id
            JOIN users u ON u.id = m.user_id
            WHERE m.user_id = ? AND m.role = 'ADMIN' AND m.is_active = TRUE AND u.is_active = TRUE
            ORDER BY o.id
            """, userId(jwt));
    }

    @PostMapping("/organizations")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> createOrganization(@AuthenticationPrincipal Jwt jwt,
            @RequestBody Map<String, Object> body) {
        requireExistingAdmin(jwt);
        Long id = jdbc.queryForObject("INSERT INTO organizations(org_code, org_name) VALUES (?, ?) RETURNING id",
                Long.class, text(body, "orgCode", 40), text(body, "orgName", 150));
        jdbc.update("INSERT INTO organization_memberships(organization_id, user_id, role) VALUES (?, ?, 'ADMIN')",
                id, userId(jwt));
        return jdbc.queryForMap("SELECT id, org_code, org_name, status FROM organizations WHERE id = ?", id);
    }

    @PutMapping("/organizations/{id}")
    @Transactional
    public Map<String, Object> updateOrganization(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        requireMembership(jwt, id);
        jdbc.update("UPDATE organizations SET org_name = ? WHERE id = ?", text(body, "orgName", 150), id);
        return jdbc.queryForMap("SELECT id, org_code, org_name, status FROM organizations WHERE id = ?", id);
    }

    @DeleteMapping("/organizations/{id}")
    @Transactional
    public Map<String, Object> suspendOrganization(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        requireMembership(jwt, id);
        jdbc.update("UPDATE organizations SET status = 'SUSPENDED' WHERE id = ?", id);
        return jdbc.queryForMap("SELECT id, org_code, org_name, status FROM organizations WHERE id = ?", id);
    }

    @PostMapping("/organizations/{id}/activate")
    @Transactional
    public Map<String, Object> activateOrganization(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        requireMembership(jwt, id);
        jdbc.update("UPDATE organizations SET status = 'ACTIVE' WHERE id = ?", id);
        return jdbc.queryForMap("SELECT id, org_code, org_name, status FROM organizations WHERE id = ?", id);
    }

    @GetMapping("/crop-types")
    public List<Map<String, Object>> cropTypes(@AuthenticationPrincipal Jwt jwt) {
        requireExistingAdmin(jwt);
        return jdbc.queryForList("SELECT id, crop_code, crop_name, life_cycle FROM crop_types ORDER BY crop_name");
    }

    @PostMapping("/crop-types")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> createCropType(@AuthenticationPrincipal Jwt jwt,
            @RequestBody Map<String, Object> body) {
        requireExistingAdmin(jwt);
        String lifeCycle = text(body, "lifeCycle", 20);
        if (!List.of("PERENNIAL", "ANNUAL", "OTHER").contains(lifeCycle))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid lifeCycle");
        Long id = jdbc.queryForObject("""
            INSERT INTO crop_types(crop_code, crop_name, life_cycle)
            VALUES (?, ?, ?) RETURNING id
            """, Long.class, text(body, "cropCode", 40), text(body, "cropName", 100), lifeCycle);
        return jdbc.queryForMap("SELECT id, crop_code, crop_name, life_cycle FROM crop_types WHERE id = ?", id);
    }

    @GetMapping("/crop-varieties")
    public List<Map<String, Object>> cropVarieties(@AuthenticationPrincipal Jwt jwt) {
        requireExistingAdmin(jwt);
        return jdbc.queryForList("SELECT id, crop_type_id, variety_name FROM crop_varieties ORDER BY variety_name");
    }

    @PostMapping("/crop-varieties")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> createCropVariety(@AuthenticationPrincipal Jwt jwt,
            @RequestBody Map<String, Object> body) {
        requireExistingAdmin(jwt);
        Long id = jdbc.queryForObject("""
            INSERT INTO crop_varieties(crop_type_id, variety_name) VALUES (?, ?) RETURNING id
            """, Long.class, positive(body, "cropTypeId"), text(body, "varietyName", 120));
        return jdbc.queryForMap("SELECT id, crop_type_id, variety_name FROM crop_varieties WHERE id = ?", id);
    }
    @PutMapping("/crop-types/{id}")
    @Transactional
    public Map<String, Object> updateCropType(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        requireExistingAdmin(jwt);
        if (jdbc.update("UPDATE crop_types SET crop_name = ? WHERE id = ?",
                text(body, "cropName", 100), id) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return jdbc.queryForMap("SELECT id, crop_code, crop_name, life_cycle FROM crop_types WHERE id = ?", id);
    }

    @DeleteMapping("/crop-types/{id}")
    @Transactional
    public void deleteCropType(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        requireExistingAdmin(jwt);
        if (jdbc.update("DELETE FROM crop_types WHERE id = ?", id) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @PutMapping("/crop-varieties/{id}")
    @Transactional
    public Map<String, Object> updateCropVariety(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        requireExistingAdmin(jwt);
        if (jdbc.update("UPDATE crop_varieties SET variety_name = ? WHERE id = ?",
                text(body, "varietyName", 120), id) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return jdbc.queryForMap("SELECT id, crop_type_id, variety_name FROM crop_varieties WHERE id = ?", id);
    }

    @DeleteMapping("/crop-varieties/{id}")
    @Transactional
    public void deleteCropVariety(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        requireExistingAdmin(jwt);
        if (jdbc.update("DELETE FROM crop_varieties WHERE id = ?", id) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @GetMapping("/members")
    public List<Map<String, Object>> members(@AuthenticationPrincipal Jwt jwt,
            @RequestParam Long organizationId) {
        access.requireAdmin(jwt, organizationId);
        return jdbc.queryForList("""
            SELECT m.id AS membership_id, m.user_id, u.username, u.full_name,
                   m.role, m.is_active
            FROM organization_memberships m JOIN users u ON u.id = m.user_id
            WHERE m.organization_id = ? ORDER BY m.id
            """, organizationId);
    }

    @PutMapping("/members/{id}")
    @Transactional
    public Map<String, Object> updateMember(@AuthenticationPrincipal Jwt jwt,
            @RequestParam Long organizationId, @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        access.requireAdmin(jwt, organizationId);
        if (jdbc.update("""
                UPDATE users SET full_name = ? WHERE id = (
                    SELECT user_id FROM organization_memberships
                    WHERE id = ? AND organization_id = ?
                )
                """, text(body, "fullName", 150), id, organizationId) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return members(jwt, organizationId).stream()
                .filter(m -> ((Number) m.get("membership_id")).longValue() == id)
                .findFirst().orElseThrow();
    }

    @PatchMapping("/members/{id}/active")
    @Transactional
    public Map<String, Object> memberActive(@AuthenticationPrincipal Jwt jwt,
            @RequestParam Long organizationId, @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        access.requireAdmin(jwt, organizationId);
        if (!(body.get("active") instanceof Boolean active))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid active");
        if (!active) {
            Integer assigned = jdbc.queryForObject("SELECT COUNT(*) FROM plot_assignments WHERE organization_id = ? AND membership_id = ? AND ended_at IS NULL", Integer.class, organizationId, id);
            if (assigned != null && assigned > 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "End active plot assignments first");
        }
        if (jdbc.update("UPDATE organization_memberships SET is_active = ? WHERE id = ? AND organization_id = ? AND role <> 'ADMIN'",
                active, id, organizationId) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return members(jwt, organizationId).stream()
                .filter(m -> ((Number) m.get("membership_id")).longValue() == id)
                .findFirst().orElseThrow();
    }

    @GetMapping("/{kind}")
    public List<Map<String, Object>> list(@AuthenticationPrincipal Jwt jwt, @PathVariable String kind,
            @RequestParam Long organizationId, @RequestParam(required = false) Long parentId) {
        access.requireAdmin(jwt, organizationId);
        String table = table(kind);
        String parent = switch (kind) {
            case "plots" -> "farm_id";
            case "plantings" -> "plot_id";
            case "production-cycles" -> "planting_id";
            default -> null;
        };
        String sql = "SELECT * FROM " + table + " WHERE organization_id = ?" +
                (parent != null && parentId != null ? " AND " + parent + " = ?" : "") + " ORDER BY id";
        return parent != null && parentId != null ? jdbc.queryForList(sql, organizationId, parentId)
                : jdbc.queryForList(sql, organizationId);
    }

    @PostMapping("/{kind}")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> create(@AuthenticationPrincipal Jwt jwt, @PathVariable String kind,
            @RequestParam Long organizationId, @RequestBody Map<String, Object> body) {
        access.requireAdmin(jwt, organizationId);
        String table = table(kind);
        Long id = switch (kind) {
            case "farms" -> jdbc.queryForObject("""
                INSERT INTO farms(organization_id, farm_code, farm_name, address_text)
                VALUES (?, ?, ?, ?) RETURNING id
                """, Long.class, organizationId, text(body, "farmCode", 40), text(body, "farmName", 150), body.get("addressText"));
            case "plots" -> jdbc.queryForObject("""
                INSERT INTO plots(organization_id, farm_id, plot_code, plot_name, area_hectares)
                VALUES (?, ?, ?, ?, ?) RETURNING id
                """, Long.class, organizationId, positive(body, "farmId"), text(body, "plotCode", 40),
                    text(body, "plotName", 150), area(body));
            case "plantings" -> jdbc.queryForObject("""
                INSERT INTO plantings(organization_id, plot_id, crop_type_id, variety_id, planting_code, planted_at)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                """, Long.class, organizationId, positive(body, "plotId"), positive(body, "cropTypeId"),
                    body.get("varietyId"), text(body, "plantingCode", 40), date(body, "plantedAt", false));
            case "production-cycles" -> {
                LocalDate start = date(body, "startDate", true);
                LocalDate end = date(body, "endDate", false);
                if (end != null && end.isBefore(start)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date precedes start date");
                yield jdbc.queryForObject("""
                    INSERT INTO production_cycles(organization_id, planting_id, cycle_code, cycle_year, start_date, end_date)
                    VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                    """, Long.class, organizationId, positive(body, "plantingId"), text(body, "cycleCode", 40),
                        year(body), start, end);
            }
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
        return row(table, organizationId, id);
    }

    @PutMapping("/{kind}/{id}")
    @Transactional
    public Map<String, Object> update(@AuthenticationPrincipal Jwt jwt, @PathVariable String kind,
            @PathVariable Long id, @RequestParam Long organizationId, @RequestBody Map<String, Object> body) {
        access.requireAdmin(jwt, organizationId);
        String table = table(kind);
        row(table, organizationId, id);
        switch (kind) {
            case "farms" -> jdbc.update("UPDATE farms SET farm_name = ?, address_text = ? WHERE id = ? AND organization_id = ?",
                    text(body, "farmName", 150), body.get("addressText"), id, organizationId);
            case "plots" -> jdbc.update("UPDATE plots SET plot_name = ?, area_hectares = ? WHERE id = ? AND organization_id = ?",
                    text(body, "plotName", 150), area(body), id, organizationId);
            case "plantings" -> jdbc.update("UPDATE plantings SET planted_at = ? WHERE id = ? AND organization_id = ?",
                    date(body, "plantedAt", false), id, organizationId);
            case "production-cycles" -> {
                LocalDate start = date(body, "startDate", true);
                LocalDate end = date(body, "endDate", false);
                if (end != null && end.isBefore(start)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date precedes start date");
                jdbc.update("UPDATE production_cycles SET cycle_year = ?, start_date = ?, end_date = ? WHERE id = ? AND organization_id = ?",
                        year(body), start, end, id, organizationId);
            }
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return row(table, organizationId, id);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> invalidRelation() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", "Mã đã tồn tại hoặc dữ liệu liên quan không hợp lệ."));
    }

    @PatchMapping("/{kind}/{id}/status")
    @Transactional
    public Map<String, Object> advanceStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable String kind,
            @PathVariable Long id, @RequestParam Long organizationId) {
        access.requireAdmin(jwt, organizationId);
        if (!kind.equals("plantings") && !kind.equals("production-cycles"))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String table = table(kind);
        Map<String, Object> current = row(table, organizationId, id);
        String status = String.valueOf(current.get("status"));
        String next = switch (kind + ":" + status) {
            case "plantings:PLANNED" -> "ACTIVE";
            case "plantings:ACTIVE" -> "ENDED";
            case "production-cycles:DRAFT" -> "ACTIVE";
            case "production-cycles:ACTIVE" -> "COMPLETED";
            default -> throw new ResponseStatusException(HttpStatus.CONFLICT, "No next status");
        };
        if (next.equals("ACTIVE")) {
            String parentSql = kind.equals("plantings")
                    ? "SELECT COUNT(*) FROM plots WHERE id = ? AND organization_id = ? AND status = 'ACTIVE'"
                    : "SELECT COUNT(*) FROM plantings WHERE id = ? AND organization_id = ? AND status = 'ACTIVE'";
            Object parentId = current.get(kind.equals("plantings") ? "plot_id" : "planting_id");
            Integer active = jdbc.queryForObject(parentSql, Integer.class, parentId, organizationId);
            if (active == null || active == 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Activate parent record first");
        }
        if (kind.equals("plantings") && next.equals("ENDED")) {
            Integer open = jdbc.queryForObject("SELECT COUNT(*) FROM production_cycles WHERE planting_id = ? AND status IN ('DRAFT','ACTIVE')", Integer.class, id);
            if (open != null && open > 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Complete cycles first");
        }
        int updated = jdbc.update(
                "UPDATE " + table + " SET status = ? WHERE id = ? AND organization_id = ? AND status = ?",
                next, id, organizationId, status
        );
        if (updated != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Record status changed. Reload data.");
        }
        return row(table, organizationId, id);
    }

    @DeleteMapping("/{kind}/{id}")
    @Transactional
    public Map<String, Object> archive(@AuthenticationPrincipal Jwt jwt, @PathVariable String kind,
            @PathVariable Long id, @RequestParam Long organizationId) {
        access.requireAdmin(jwt, organizationId);
        String table = table(kind);
        row(table, organizationId, id);
        String childSql = switch (kind) {
            case "farms" -> "SELECT COUNT(*) FROM plots WHERE farm_id = ? AND status = 'ACTIVE'";
            case "plots" -> "SELECT (SELECT COUNT(*) FROM plantings WHERE plot_id = ? AND status IN ('PLANNED','ACTIVE')) + (SELECT COUNT(*) FROM plot_assignments WHERE plot_id = ? AND ended_at IS NULL)";
            case "plantings" -> "SELECT COUNT(*) FROM production_cycles WHERE planting_id = ? AND status IN ('DRAFT','ACTIVE')";
            case "production-cycles" -> "SELECT (SELECT COUNT(*) FROM farming_logs WHERE production_cycle_id = ?) + (SELECT COUNT(*) FROM harvest_events WHERE production_cycle_id = ?)";
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
        Integer children = kind.equals("production-cycles") || kind.equals("plots")
                ? jdbc.queryForObject(childSql, Integer.class, id, id)
                : jdbc.queryForObject(childSql, Integer.class, id);
        if (children != null && children > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Active or historical child records prevent archiving");
        String status = switch (kind) {
            case "farms", "plots" -> "INACTIVE";
            default -> "CANCELLED";
        };
        jdbc.update("UPDATE " + table + " SET status = ? WHERE id = ? AND organization_id = ?", status, id, organizationId);
        return row(table, organizationId, id);
    }
}
