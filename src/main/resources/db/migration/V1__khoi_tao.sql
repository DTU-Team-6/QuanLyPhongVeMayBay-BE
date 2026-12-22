-- MySQL dump 10.13  Distrib 9.7.4, for macos15 (x86_64)
--
-- Host: 127.0.0.1    Database: ve_may_bay_fe_test_moi
-- ------------------------------------------------------
-- Server version	9.7.4

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `audit_log`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `audit_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint DEFAULT NULL COMMENT 'Người dùng thực hiện (FK)',
  `hanh_dong` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'LOGIN, THEM_NHAN_VIEN, XOA_VE, HUY_DAT_CHO...',
  `chi_tiet` text COLLATE utf8mb4_unicode_ci,
  `thoi_gian` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `ip` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_audit_user` (`user_id`),
  KEY `idx_audit_thoigian` (`thoi_gian`),
  CONSTRAINT `fk_audit_nguoidung` FOREIGN KEY (`user_id`) REFERENCES `nguoi_dung` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `chuyen_bay`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `chuyen_bay` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `ma_chuyen_bay` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Số hiệu chuyến bay (VN236, VJ202...)',
  `ma_hang` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Hãng bay khai thác',
  `ma_san_bay_di` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Sân bay cất cánh',
  `ma_san_bay_den` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Sân bay hạ cánh',
  `thoi_gian_khoi_hanh` datetime NOT NULL COMMENT 'Ngày giờ cất cánh',
  `thoi_gian_ha_canh` datetime NOT NULL COMMENT 'Ngày giờ hạ cánh (hỗ trợ qua đêm)',
  `trang_thai` enum('DUNG_GIO','DELAY','DA_HUY') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'DUNG_GIO',
  PRIMARY KEY (`id`),
  KEY `idx_chuyenbay_search` (`ma_san_bay_di`,`ma_san_bay_den`,`thoi_gian_khoi_hanh`,`trang_thai`),
  KEY `fk_chuyenbay_hang` (`ma_hang`),
  KEY `fk_chuyenbay_sb_den` (`ma_san_bay_den`),
  CONSTRAINT `fk_chuyenbay_hang` FOREIGN KEY (`ma_hang`) REFERENCES `hang_hang_khong` (`ma_hang`) ON UPDATE CASCADE,
  CONSTRAINT `fk_chuyenbay_sb_den` FOREIGN KEY (`ma_san_bay_den`) REFERENCES `san_bay` (`ma_san_bay`) ON UPDATE CASCADE,
  CONSTRAINT `fk_chuyenbay_sb_di` FOREIGN KEY (`ma_san_bay_di`) REFERENCES `san_bay` (`ma_san_bay`) ON UPDATE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=1595 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `dat_cho`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `dat_cho` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `ma_dat_cho` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Mã PNR đặt chỗ 6-10 ký tự',
  `khach_hang_id` bigint DEFAULT NULL COMMENT 'NULL nếu là khách vãng lai mua tại quầy',
  `nhan_vien_id` bigint DEFAULT NULL COMMENT 'Nhân viên lập phiếu (NULL nếu khách tự đặt)',
  `email_nguoi_dat` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL,
  `so_dien_thoai_nguoi_dat` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Chuẩn quốc tế E.164 (+84...)',
  `ho_ten_nguoi_dat` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL,
  `loai_chuyen_bay` enum('MOT_CHIEU','KHU_HOI') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'MOT_CHIEU',
  `so_nguoi_lon` int NOT NULL DEFAULT '1' COMMENT 'Snapshot số người lớn',
  `so_tre_em` int NOT NULL DEFAULT '0' COMMENT 'Snapshot số trẻ em',
  `so_em_be` int NOT NULL DEFAULT '0' COMMENT 'Snapshot số em bé',
  `ngay_dat` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `tong_gia_goc` decimal(14,2) NOT NULL DEFAULT '0.00' COMMENT 'Snapshot tổng giá gốc mua hãng',
  `tong_gia_ban` decimal(14,2) NOT NULL DEFAULT '0.00' COMMENT 'Snapshot tổng tiền bán cho khách',
  `trang_thai` enum('CHO_THANH_TOAN','DA_THANH_TOAN','DA_HUY') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'CHO_THANH_TOAN',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_datcho_mapnr` (`ma_dat_cho`),
  KEY `idx_datcho_khachhang` (`khach_hang_id`,`ngay_dat`),
  KEY `idx_datcho_baocao` (`ngay_dat`,`trang_thai`,`nhan_vien_id`),
  KEY `fk_datcho_nhanvien` (`nhan_vien_id`),
  CONSTRAINT `fk_datcho_khachhang` FOREIGN KEY (`khach_hang_id`) REFERENCES `khach_hang` (`nguoi_dung_id`) ON DELETE SET NULL ON UPDATE CASCADE,
  CONSTRAINT `fk_datcho_nhanvien` FOREIGN KEY (`nhan_vien_id`) REFERENCES `nhan_vien` (`nguoi_dung_id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `dich_vu_chuyen_bay`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `dich_vu_chuyen_bay` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `ten_dich_vu` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Suất ăn nóng, Chọn chỗ ngồi sớm, Lounge VIP...',
  `mo_ta` text COLLATE utf8mb4_unicode_ci,
  `gia_tien` decimal(12,2) NOT NULL DEFAULT '0.00',
  `trang_thai` enum('HOAT_DONG','TAM_NGUNG') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'HOAT_DONG',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `diem_den`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `diem_den` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `ten_diem_den` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Bà Nà Hills, Phố cổ Hội An, Vịnh Hạ Long...',
  `ma_san_bay` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Sân bay lân cận',
  `mo_ta` text COLLATE utf8mb4_unicode_ci,
  `hinh_anh` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_diemden_sanbay` (`ma_san_bay`),
  CONSTRAINT `fk_diemden_sanbay` FOREIGN KEY (`ma_san_bay`) REFERENCES `san_bay` (`ma_san_bay`) ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `dinh_danh_oauth`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `dinh_danh_oauth` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `nguoi_dung_id` bigint NOT NULL,
  `nha_cung_cap` varchar(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `ma_dinh_danh` varchar(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dinh_danh_oauth` (`nha_cung_cap`,`ma_dinh_danh`),
  KEY `idx_dinh_danh_oauth_nguoi_dung` (`nguoi_dung_id`),
  CONSTRAINT `fk_dinh_danh_oauth_nguoi_dung` FOREIGN KEY (`nguoi_dung_id`) REFERENCES `nguoi_dung` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `gioi_han_quen_mat_khau`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `gioi_han_quen_mat_khau` (
  `loai` enum('EMAIL','IP') COLLATE utf8mb4_unicode_ci NOT NULL,
  `khoa_bam` char(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `so_lan` smallint unsigned NOT NULL,
  `het_han` datetime(6) NOT NULL,
  PRIMARY KEY (`loai`,`khoa_bam`),
  KEY `idx_gioi_han_quen_mat_khau_het_han` (`het_han`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `goi_hanh_ly`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `goi_hanh_ly` (
  `id` int NOT NULL AUTO_INCREMENT,
  `so_kg` int NOT NULL COMMENT '15, 20, 23, 30 kg',
  `gia_tien` decimal(12,2) NOT NULL COMMENT 'Cước phí mua thêm',
  `mo_ta` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `hang_hang_khong`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `hang_hang_khong` (
  `ma_hang` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Mã hãng (VN, VJ, QH, BL...)',
  `ten_hang` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Vietnam Airlines, Vietjet Air...',
  `logo_url` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `trang_thai` enum('HOAT_DONG','TAM_NGUNG') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'HOAT_DONG',
  PRIMARY KEY (`ma_hang`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `hang_ve_chuyen_bay`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `hang_ve_chuyen_bay` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `chuyen_bay_id` bigint NOT NULL,
  `loai_khoang` enum('PHO_THONG','THUONG_GIA') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PHO_THONG',
  `gia_goc` decimal(12,2) NOT NULL COMMENT 'Giá gốc nhập từ hãng',
  `gia_ban` decimal(12,2) NOT NULL COMMENT 'Giá bán niêm yết',
  `thue_phi` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT 'Thuế và phí sân bay',
  `hanh_ly_xach_tay_kg` int NOT NULL DEFAULT '10' COMMENT 'Hành lý xách tay miễn cước (10kg)',
  `hanh_ly_ky_gui_kg` int NOT NULL DEFAULT '23' COMMENT 'Hành lý ký gửi miễn cước (23kg)',
  `tong_so_ghe` int NOT NULL DEFAULT '150',
  `so_ghe_trong` int NOT NULL DEFAULT '150',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chuyenbay_khoang` (`chuyen_bay_id`,`loai_khoang`),
  CONSTRAINT `fk_hangve_chuyenbay` FOREIGN KEY (`chuyen_bay_id`) REFERENCES `chuyen_bay` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `chk_ghe_hop_le` CHECK (((`so_ghe_trong` >= 0) and (`so_ghe_trong` <= `tong_so_ghe`)))
) ENGINE=InnoDB AUTO_INCREMENT=1626 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `hanh_khach`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `hanh_khach` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `dat_cho_id` bigint NOT NULL COMMENT 'Thuộc đơn đặt chỗ nào',
  `ho_ten` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Họ và tên hành khách',
  `ngay_sinh` date NOT NULL COMMENT 'Bắt buộc để kiểm tra độ tuổi Trẻ em/Em bé',
  `gioi_tinh` enum('Nam','Nu','Khac') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'Nam',
  `email` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `so_dien_thoai` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Chuẩn quốc tế E.164 (+84...)',
  `cmnd_passport` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Bắt buộc với người lớn; Trẻ em/Em bé để NULL',
  `loai_hanh_khach` enum('NGUOI_LON','TRE_EM','EM_BE') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NGUOI_LON',
  `nguoi_lon_di_kem_id` bigint DEFAULT NULL COMMENT 'Self-FK trỏ tới người lớn bảo hộ em bé / trẻ em',
  PRIMARY KEY (`id`),
  KEY `idx_hanhkhach_datcho` (`dat_cho_id`),
  KEY `idx_hanhkhach_nguoilon` (`nguoi_lon_di_kem_id`),
  CONSTRAINT `fk_hanhkhach_datcho` FOREIGN KEY (`dat_cho_id`) REFERENCES `dat_cho` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_hanhkhach_nguoilon` FOREIGN KEY (`nguoi_lon_di_kem_id`) REFERENCES `hanh_khach` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `khach_hang`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `khach_hang` (
  `nguoi_dung_id` bigint NOT NULL,
  `cmnd_passport` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Số CMND/CCCD hoặc Hộ chiếu',
  `quoc_tich` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'Việt Nam',
  `xep_hang` enum('Member','Silver','Gold','Diamond') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'Member',
  `diem_tich_luy` int NOT NULL DEFAULT '0',
  PRIMARY KEY (`nguoi_dung_id`),
  CONSTRAINT `fk_khachhang_nguoidung` FOREIGN KEY (`nguoi_dung_id`) REFERENCES `nguoi_dung` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `nguoi_dung`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `nguoi_dung` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `tai_khoan_email` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Email đăng nhập hệ thống',
  `mat_khau` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Mật khẩu băm (NULL nếu nhân viên tạo khách hàng tại quầy)',
  `ho_ten` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Họ và tên',
  `ngay_sinh` date DEFAULT NULL,
  `gioi_tinh` enum('Nam','Nu','Khac') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'Khac',
  `so_dien_thoai` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Chuẩn quốc tế E.164 (+84...)',
  `dia_chi` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `anh_dai_dien` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `vai_tro` enum('ADMIN','NHAN_VIEN','KHACH_HANG') COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Vai trò duy nhất toàn hệ thống',
  `trang_thai` tinyint NOT NULL DEFAULT '1' COMMENT '1: Hoạt động, 0: Tạm khóa/Chờ kích hoạt',
  `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `anh_dai_dien_public_id` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Public ID avatar trên Cloudinary',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_nguoidung_email` (`tai_khoan_email`)
) ENGINE=InnoDB AUTO_INCREMENT=12 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `nhan_vien`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `nhan_vien` (
  `nguoi_dung_id` bigint NOT NULL,
  `ma_nhan_vien` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Mã NV quản lý (NV1, NV2, ADMIN1...)',
  PRIMARY KEY (`nguoi_dung_id`),
  UNIQUE KEY `uk_nhanvien_manv` (`ma_nhan_vien`),
  CONSTRAINT `fk_nhanvien_nguoidung` FOREIGN KEY (`nguoi_dung_id`) REFERENCES `nguoi_dung` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `phien_lam_moi`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `phien_lam_moi` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `nguoi_dung_id` bigint NOT NULL,
  `nhom_phien` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `token_hash` char(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `het_han` datetime(6) NOT NULL,
  `da_su_dung` tinyint(1) NOT NULL DEFAULT '0',
  `da_thu_hoi` tinyint(1) NOT NULL DEFAULT '0',
  `ghi_nho` tinyint(1) NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_phien_lam_moi_token_hash` (`token_hash`),
  KEY `idx_phien_lam_moi_nhom` (`nhom_phien`),
  KEY `idx_phien_lam_moi_nguoi_dung` (`nguoi_dung_id`),
  CONSTRAINT `fk_phien_lam_moi_nguoi_dung` FOREIGN KEY (`nguoi_dung_id`) REFERENCES `nguoi_dung` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=22 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `san_bay`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `san_bay` (
  `ma_san_bay` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Mã IATA sân bay (DAD, SGN, HAN...)',
  `ten_san_bay` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Tên sân bay',
  `thanh_pho` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Tỉnh/Thành phố',
  `quoc_gia` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'Việt Nam',
  PRIMARY KEY (`ma_san_bay`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `thanh_toan`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `thanh_toan` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `ma_giao_dich` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Mã giao dịch nội bộ',
  `dat_cho_id` bigint NOT NULL,
  `phuong_thuc` enum('PAYPAL','VNPAY','MOMO','THE_NOI_DIA','TIEN_MAT') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PAYPAL',
  `so_tien` decimal(14,2) NOT NULL,
  `thoi_gian_thanh_toan` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `ma_giao_dich_doi_tac` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Mã phản hồi từ cổng thanh toán đối tác',
  `trang_thai` enum('CHO_XU_LY','THANH_CONG','THAT_BAI','DA_HOAN_TIEN') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'CHO_XU_LY' COMMENT 'Mặc định là CHO_XU_LY, cập nhật qua IPN/Webhook',
  `ghi_chu` text COLLATE utf8mb4_unicode_ci,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_thanhtoan_magd` (`ma_giao_dich`),
  KEY `idx_thanhtoan_datcho` (`dat_cho_id`),
  CONSTRAINT `fk_thanhtoan_datcho` FOREIGN KEY (`dat_cho_id`) REFERENCES `dat_cho` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `tin_nhan_chat`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `tin_nhan_chat` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `nguoi_gui_id` bigint NOT NULL,
  `nguoi_nhan_id` bigint NOT NULL,
  `noi_dung` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `gui_luc` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `da_doc` tinyint(1) NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  KEY `idx_chat_gui` (`nguoi_gui_id`),
  KEY `idx_chat_nhan` (`nguoi_nhan_id`),
  CONSTRAINT `fk_chat_nguoigui` FOREIGN KEY (`nguoi_gui_id`) REFERENCES `nguoi_dung` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_chat_nguoinhan` FOREIGN KEY (`nguoi_nhan_id`) REFERENCES `nguoi_dung` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `tin_tuc`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `tin_tuc` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `nguoi_dung_id` bigint NOT NULL COMMENT 'Tác giả bài viết (Admin / Nhân viên)',
  `loai_tin` enum('KHUYEN_MAI','QUY_DINH_HANH_LY','GIOI_THIEU','THONG_BAO') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'KHUYEN_MAI' COMMENT 'Phân loại theo menu website',
  `tieu_de` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `noi_dung` longtext COLLATE utf8mb4_unicode_ci NOT NULL,
  `anh_dai_dien` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `trang_thai` enum('HIEN_THI','AN') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'HIEN_THI' COMMENT 'Trạng thái hiển thị bài viết',
  `thoi_gian_tao` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_tintuc_loaitin` (`loai_tin`,`trang_thai`),
  KEY `idx_tintuc_tacgia` (`nguoi_dung_id`),
  CONSTRAINT `fk_tintuc_nguoidung` FOREIGN KEY (`nguoi_dung_id`) REFERENCES `nguoi_dung` (`id`) ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `ve_dich_vu`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ve_dich_vu` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `ve_id` bigint NOT NULL COMMENT 'Gắn với vé máy bay cụ thể (chiều đi hoặc chiều về)',
  `dich_vu_id` bigint NOT NULL COMMENT 'Thuộc dịch vụ nào trong danh mục',
  `so_luong` int NOT NULL DEFAULT '1',
  `thanh_tien` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT 'Snapshot giá tiền dịch vụ',
  PRIMARY KEY (`id`),
  KEY `idx_vedichvu_ve` (`ve_id`),
  KEY `idx_vedichvu_dichvu` (`dich_vu_id`),
  CONSTRAINT `fk_vedichvu_dichvu` FOREIGN KEY (`dich_vu_id`) REFERENCES `dich_vu_chuyen_bay` (`id`) ON UPDATE CASCADE,
  CONSTRAINT `fk_vedichvu_ve` FOREIGN KEY (`ve_id`) REFERENCES `ve_may_bay` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `ve_may_bay`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ve_may_bay` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `ma_ve` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Mã vé định danh (DN001, HCM001...)',
  `dat_cho_id` bigint NOT NULL COMMENT 'Thuộc đơn đặt chỗ',
  `hanh_khach_id` bigint NOT NULL COMMENT 'Thuộc về hành khách nào',
  `hang_ve_id` bigint NOT NULL COMMENT 'Hạng vé khoang chuyến bay (đã chứa chuyen_bay_id)',
  `goi_hanh_ly_id` int DEFAULT NULL COMMENT 'Gói hành lý ký gửi mua thêm cho chiều này',
  `chieu_bay` enum('CHIEU_DI','CHIEU_VE') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'CHIEU_DI',
  `so_ghe` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Vị trí ghế (NULL nếu là em bé ngồi cùng người lớn)',
  `gia_goc` decimal(12,2) NOT NULL COMMENT 'Snapshot giá gốc',
  `gia_ban` decimal(12,2) NOT NULL COMMENT 'Snapshot giá bán',
  `thue_phi` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT 'Snapshot thuế phí',
  `cuoc_hanh_ly` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT 'Snapshot cước phí hành lý mua thêm',
  `tong_gia` decimal(12,2) NOT NULL COMMENT 'Snapshot tổng giá = gia_ban + thue_phi + cuoc_hanh_ly',
  `da_in_ve` tinyint(1) NOT NULL DEFAULT '0',
  `trang_thai` enum('CHO_THANH_TOAN','DA_THANH_TOAN','DA_HUY') COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'CHO_THANH_TOAN',
  `ho_ten_nguoi_di` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Tên người đi riêng của vé',
  `email_thanh_toan` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'Email snapshot riêng của vé, không thay email đặt chỗ',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ve_mave` (`ma_ve`),
  KEY `idx_ve_datcho` (`dat_cho_id`),
  KEY `idx_ve_hanhkhach` (`hanh_khach_id`),
  KEY `idx_ve_hangve` (`hang_ve_id`),
  KEY `fk_ve_hanhly` (`goi_hanh_ly_id`),
  CONSTRAINT `fk_ve_datcho` FOREIGN KEY (`dat_cho_id`) REFERENCES `dat_cho` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_ve_hangve` FOREIGN KEY (`hang_ve_id`) REFERENCES `hang_ve_chuyen_bay` (`id`) ON UPDATE CASCADE,
  CONSTRAINT `fk_ve_hanhkhach` FOREIGN KEY (`hanh_khach_id`) REFERENCES `hanh_khach` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_ve_hanhly` FOREIGN KEY (`goi_hanh_ly_id`) REFERENCES `goi_hanh_ly` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `xac_thuc_token`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `xac_thuc_token` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `token_hash` char(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'Lưu SHA-256 dạng hex của token gốc (không lưu token rõ)',
  `loai_token` enum('XAC_THUC_EMAIL','QUEN_MAT_KHAU') COLLATE utf8mb4_unicode_ci NOT NULL,
  `da_su_dung` tinyint(1) NOT NULL DEFAULT '0' COMMENT 'Chống replay attack: Mỗi token chỉ dùng 1 lần',
  `het_han` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_token_hash` (`token_hash`),
  KEY `idx_token_user` (`user_id`),
  CONSTRAINT `fk_token_nguoidung` FOREIGN KEY (`user_id`) REFERENCES `nguoi_dung` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-11-26 10:09:34
