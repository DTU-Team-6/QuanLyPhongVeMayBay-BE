CREATE TABLE `gioi_han_quen_mat_khau` (
    `loai` ENUM('EMAIL', 'IP') NOT NULL,
    `khoa_bam` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    `so_lan` SMALLINT UNSIGNED NOT NULL,
    `het_han` DATETIME(6) NOT NULL,
    PRIMARY KEY (`loai`, `khoa_bam`),
    KEY `idx_gioi_han_quen_mat_khau_het_han` (`het_han`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
