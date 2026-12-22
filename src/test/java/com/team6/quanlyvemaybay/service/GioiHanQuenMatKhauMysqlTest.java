package com.team6.quanlyvemaybay.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "RATE_LIMIT_TEST_DATABASE_URL", matches = ".+")
class GioiHanQuenMatKhauMysqlTest {
    private JdbcTemplate jdbc;
    private TransactionTemplate transaction;
    private final String runId = UUID.randomUUID().toString();

    @BeforeEach
    void setUp() {
        String url = System.getenv("RATE_LIMIT_TEST_DATABASE_URL");
        URI target = URI.create(url.startsWith("jdbc:") ? url.substring(5) : url);
        assertTrue("mysql".equals(target.getScheme())
                        && ("localhost".equals(target.getHost()) || "127.0.0.1".equals(target.getHost()))
                        && "/ve_may_bay_fe_test_moi".equals(target.getPath()),
                "Chỉ chạy test trên MySQL cục bộ và database kiểm thử đã xác nhận.");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                url,
                System.getenv("RATE_LIMIT_TEST_DATABASE_USER"),
                System.getenv("RATE_LIMIT_TEST_DATABASE_PASSWORD"));
        jdbc = new JdbcTemplate(dataSource);
        assertEquals("ve_may_bay_fe_test_moi", jdbc.queryForObject("SELECT DATABASE()", String.class),
                "Chỉ chạy test ghi dữ liệu trên database kiểm thử đã xác nhận.");
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Test
    void sameEmailAcrossConcurrentIpsAllowsOnlyOneUntilExpiry() throws Exception {
        String email = "reset-" + runId + "@example.invalid";
        List<String> ips = new ArrayList<>();
        for (int i = 0; i < 12; i++) ips.add("test-ip-" + runId + "-" + i);
        List<Key> keys = new ArrayList<>();
        keys.add(new Key("EMAIL", hash(email)));
        ips.forEach(ip -> keys.add(new Key("IP", hash(ip))));
        assertAbsent(keys);
        try {
            long allowed = concurrentRequests(ips.stream().map(ip -> new Request(email, ip)).toList());
            assertEquals(1, allowed);
            jdbc.update("UPDATE gioi_han_quen_mat_khau SET het_han = UTC_TIMESTAMP(6) WHERE loai = ? AND khoa_bam = ?",
                    "EMAIL", hash(email));
            assertTrue(request(email, ips.get(0)));
        } finally {
            cleanup(keys);
        }
    }

    @Test
    void sameIpAcrossConcurrentEmailsAllowsTenUntilExpiry() throws Exception {
        String ip = "test-ip-" + runId;
        List<String> emails = new ArrayList<>();
        for (int i = 0; i < 21; i++) emails.add("reset-" + runId + "-" + i + "@example.invalid");
        List<Key> keys = new ArrayList<>();
        keys.add(new Key("IP", hash(ip)));
        emails.forEach(email -> keys.add(new Key("EMAIL", hash(email))));
        assertAbsent(keys);
        try {
            long allowed = concurrentRequests(emails.subList(0, 20).stream()
                    .map(email -> new Request(email, ip)).toList());
            assertEquals(10, allowed);
            jdbc.update("UPDATE gioi_han_quen_mat_khau SET het_han = UTC_TIMESTAMP(6) WHERE loai = ? AND khoa_bam = ?",
                    "IP", hash(ip));
            assertTrue(request(emails.get(20), ip));
        } finally {
            cleanup(keys);
        }
    }

    @Test
    void cleanupRemovesOnlyExpiredEntries() throws Exception {
        try (var connection = jdbc.getDataSource().getConnection();
             var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TEMPORARY TABLE gioi_han_quen_mat_khau (
                        loai ENUM('EMAIL', 'IP') NOT NULL,
                        khoa_bam CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
                        so_lan SMALLINT UNSIGNED NOT NULL,
                        het_han DATETIME(6) NOT NULL,
                        PRIMARY KEY (loai, khoa_bam),
                        KEY (het_han)
                    ) ENGINE=InnoDB
                    """);
            JdbcTemplate temporaryJdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
            List<Object[]> expired = new ArrayList<>();
            for (int i = 0; i < 501; i++) expired.add(new Object[]{hash("expired-" + i)});
            temporaryJdbc.batchUpdate("""
                    INSERT INTO gioi_han_quen_mat_khau (loai, khoa_bam, so_lan, het_han)
                    VALUES ('EMAIL', ?, 1, TIMESTAMPADD(SECOND, -1, UTC_TIMESTAMP(6)))
                    """, expired);
            temporaryJdbc.update("""
                    INSERT INTO gioi_han_quen_mat_khau (loai, khoa_bam, so_lan, het_han)
                    VALUES ('IP', ?, 1, TIMESTAMPADD(SECOND, 60, UTC_TIMESTAMP(6)))
                    """, hash("active"));
            new GioiHanQuenMatKhauService(temporaryJdbc).xoaGioiHanHetHan();
            assertEquals(1, temporaryJdbc.queryForObject("SELECT COUNT(*) FROM gioi_han_quen_mat_khau", Integer.class));
            assertEquals(1, temporaryJdbc.queryForObject(
                    "SELECT COUNT(*) FROM gioi_han_quen_mat_khau WHERE loai = 'IP'", Integer.class));
        }
    }

    private long concurrentRequests(List<Request> requests) throws Exception {
        var executor = Executors.newFixedThreadPool(requests.size());
        var ready = new CountDownLatch(requests.size());
        var start = new CountDownLatch(1);
        try {
            var results = requests.stream().map(item -> executor.submit(() -> {
                ready.countDown();
                if (!start.await(30, TimeUnit.SECONDS)) throw new IllegalStateException("Không thể bắt đầu test.");
                return request(item.email(), item.ip());
            })).toList();
            assertTrue(ready.await(30, TimeUnit.SECONDS));
            start.countDown();
            long allowed = 0;
            for (var result : results) {
                if (result.get(30, TimeUnit.SECONDS)) allowed++;
            }
            return allowed;
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));
        }
    }

    private boolean request(String email, String ip) {
        return Boolean.TRUE.equals(transaction.execute(status ->
                new GioiHanQuenMatKhauService(jdbc).choPhep(email, ip)));
    }

    private void assertAbsent(List<Key> keys) {
        for (Key key : keys) {
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM gioi_han_quen_mat_khau WHERE loai = ? AND khoa_bam = ?",
                    Integer.class, key.loai(), key.hash()));
        }
    }

    private void cleanup(List<Key> keys) {
        for (Key key : keys) {
            jdbc.update("DELETE FROM gioi_han_quen_mat_khau WHERE loai = ? AND khoa_bam = ?",
                    key.loai(), key.hash());
        }
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private record Request(String email, String ip) {}
    private record Key(String loai, String hash) {}
}
