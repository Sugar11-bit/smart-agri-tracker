package com.smat.backend.qc.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PlotEvidenceLock {
    private final JdbcTemplate jdbc;

    public PlotEvidenceLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(Long plotId) {
        jdbc.queryForObject("SELECT id FROM plots WHERE id = ? FOR NO KEY UPDATE", Long.class, plotId);
    }
}
