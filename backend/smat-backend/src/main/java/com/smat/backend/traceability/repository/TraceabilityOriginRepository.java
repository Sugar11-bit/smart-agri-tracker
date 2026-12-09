
package com.smat.backend.traceability.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;

@Repository
public class TraceabilityOriginRepository {

    private final JdbcTemplate jdbc;

    public TraceabilityOriginRepository(
            JdbcTemplate jdbc
    ) {
        this.jdbc = jdbc;
    }

    public record OriginRow(

            String farmName,

            String plotName,

            String cropName,

            String varietyName,

            LocalDate plantedDate,

            String cycleName,

            Integer seasonYear

    ) {}

    public OriginRow findByBatchId(
            Long batchId
    ) {

        return jdbc.queryForObject("""
            SELECT

                f.farm_name,
                p.plot_name,

                ct.crop_name,
                cv.variety_name,

                pl.planted_at AS planted_date,

                pc.cycle_code AS cycle_name,
                pc.cycle_year AS season_year

            FROM harvest_batches hb

            JOIN production_cycles pc
                ON pc.id = hb.production_cycle_id

            JOIN plantings pl
                ON pl.id = pc.planting_id

            JOIN plots p
                ON p.id = pl.plot_id

            JOIN farms f
                ON f.id = p.farm_id

            JOIN crop_types ct
                ON ct.id = pl.crop_type_id

            LEFT JOIN crop_varieties cv
                ON cv.id = pl.variety_id
               AND cv.crop_type_id = pl.crop_type_id

            WHERE hb.id = ?

            """,

                (rs, rowNum) -> new OriginRow(

                        rs.getString("farm_name"),

                        rs.getString("plot_name"),

                        rs.getString("crop_name"),

                        rs.getString("variety_name"),

                        rs.getObject(
                                "planted_date",
                                LocalDate.class
                        ),

                        rs.getString("cycle_name"),

                        rs.getObject(
                                "season_year",
                                Integer.class
                        )
                ),

                batchId
        );
    }
}
