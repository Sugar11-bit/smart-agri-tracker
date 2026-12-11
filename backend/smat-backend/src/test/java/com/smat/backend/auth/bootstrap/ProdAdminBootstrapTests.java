package com.smat.backend.auth.bootstrap;

import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProdAdminBootstrapTests {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);

    @BeforeEach
    void runTransactionBody() {
        doAnswer(call -> {
            Consumer<TransactionStatus> body = call.getArgument(0);
            body.accept(mock(TransactionStatus.class));
            return null;
        }).when(transactions).executeWithoutResult(any());
    }

    private ApplicationRunner runner(boolean reset) {
        return new ProdAdminBootstrap().createFirstAdmin(
                jdbc, encoder, transactions, "admin", "long-private-password",
                "HTX_XT", "Hợp tác xã Xuân Trường", reset);
    }

    @Test
    void existingDatabaseIsNeverChangedWithoutExplicitReset() throws Exception {
        when(jdbc.queryForObject("SELECT COUNT(*) FROM organizations", Integer.class)).thenReturn(1);
        when(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).thenReturn(1);

        runner(false).run(null);

        verifyNoInteractions(encoder);
        verify(jdbc, never()).update(startsWith("UPDATE users"), any(), any());
    }

    @Test
    void explicitResetTargetsOnlyTheExistingActiveAdmin() throws Exception {
        when(jdbc.queryForObject("SELECT COUNT(*) FROM organizations", Integer.class)).thenReturn(1);
        when(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).thenReturn(1);
        when(jdbc.queryForObject(contains("JOIN organization_memberships"),
                eq(Integer.class), eq("admin"))).thenReturn(1);
        when(encoder.encode("long-private-password")).thenReturn("bcrypt-hash");

        runner(true).run(null);

        verify(jdbc).update(startsWith("UPDATE users SET password_hash"),
                eq("bcrypt-hash"), eq("admin"));
    }
}
