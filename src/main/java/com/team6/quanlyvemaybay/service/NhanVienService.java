package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.common.ErrorDetail;
import com.team6.quanlyvemaybay.dto.nhanvien.DanhSachNhanVienResponse;
import com.team6.quanlyvemaybay.dto.nhanvien.NhanVienResponse;
import com.team6.quanlyvemaybay.dto.nhanvien.SuaNhanVienRequest;
import com.team6.quanlyvemaybay.dto.nhanvien.SuaNhanVienResponse;
import com.team6.quanlyvemaybay.dto.nhanvien.ThemNhanVienRequest;
import com.team6.quanlyvemaybay.dto.nhanvien.ThemNhanVienResponse;
import com.team6.quanlyvemaybay.dto.nhanvien.TieuChiTimNhanVien;
import com.team6.quanlyvemaybay.dto.nhanvien.XoaNhanVienResponse;
import com.team6.quanlyvemaybay.entity.NguoiDung;
import com.team6.quanlyvemaybay.entity.NhanVien;
import com.team6.quanlyvemaybay.entity.enums.VaiTro;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.exception.ResourceNotFoundException;
import com.team6.quanlyvemaybay.repository.NguoiDungRepository;
import com.team6.quanlyvemaybay.repository.NhanVienRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class NhanVienService {
    private final NguoiDungRepository nguoiDungRepository;
    private final NhanVienRepository nhanVienRepository;
    private final PasswordEncoder passwordEncoder;
    private final PhienLamMoiService phienLamMoiService;

    public NhanVienService(
            NguoiDungRepository nguoiDungRepository,
            NhanVienRepository nhanVienRepository,
            PasswordEncoder passwordEncoder,
            PhienLamMoiService phienLamMoiService
    ) {
        this.nguoiDungRepository = nguoiDungRepository;
        this.nhanVienRepository = nhanVienRepository;
        this.passwordEncoder = passwordEncoder;
        this.phienLamMoiService = phienLamMoiService;
    }

    @Transactional(readOnly = true)
    public DanhSachNhanVienResponse danhSach(TieuChiTimNhanVien tieuChi, String tuKhoa, int trang, int kichThuoc) {
        String keyword = tuKhoa == null ? "" : tuKhoa.strip();
        if ((tieuChi == null) != keyword.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_SEARCH",
                    "Cần cung cấp đồng thời tiêu chí và từ khóa tìm kiếm.");
        }
        Page<NhanVien> page = nhanVienRepository.timNhanVien(tieuChi == null ? "" : tieuChi.name(), keyword,
                PageRequest.of(trang, kichThuoc));
        return new DanhSachNhanVienResponse(page.getContent().stream().map(this::chuyenDoi).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    private NhanVienResponse chuyenDoi(NhanVien nv) {
        NguoiDung nd = nv.getNguoiDung();
        return new NhanVienResponse(nd.getId(), nv.getMaNhanVien(), nd.getHoTen(), nd.getNgaySinh(),
                nd.getGioiTinh(), nd.getTaiKhoanEmail(), nd.getSoDienThoai(), nd.getVaiTro(), nd.getTrangThai());
    }

    @Transactional
    public ThemNhanVienResponse themNhanVien(ThemNhanVienRequest request) {
        String maNhanVien = request.maNhanVien().strip().toUpperCase(Locale.ROOT);
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        if (request.vaiTro() != VaiTro.ADMIN && request.vaiTro() != VaiTro.NHAN_VIEN) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "Vai trò nhân viên không hợp lệ.",
                    List.of(new ErrorDetail("vaiTro", "INVALID_FIELD", "Chỉ nhận ADMIN hoặc NHAN_VIEN")));
        }
        if (nguoiDungRepository.existsByTaiKhoanEmailIgnoreCase(email)) {
            throw trungDuLieu("email", "Email đã được sử dụng.");
        }
        if (nhanVienRepository.existsByMaNhanVienIgnoreCase(maNhanVien)) {
            throw trungDuLieu("maNhanVien", "Mã nhân viên đã tồn tại.");
        }

        NguoiDung nguoiDung = new NguoiDung();
        nguoiDung.setTaiKhoanEmail(email);
        nguoiDung.setMatKhau(passwordEncoder.encode(request.matKhau()));
        nguoiDung.setHoTen(request.hoTen().strip());
        nguoiDung.setNgaySinh(request.ngaySinh());
        nguoiDung.setGioiTinh(request.gioiTinh());
        nguoiDung.setSoDienThoai(SoDienThoai.chuanHoa(request.soDienThoai()));
        nguoiDung.setVaiTro(request.vaiTro());
        nguoiDung.setTrangThai((byte) 1);

        NhanVien nhanVien = new NhanVien();
        nhanVien.setNguoiDung(nguoiDung);
        nhanVien.setMaNhanVien(maNhanVien);
        try {
            nguoiDungRepository.saveAndFlush(nguoiDung);
            nhanVienRepository.saveAndFlush(nhanVien);
        } catch (DataIntegrityViolationException ex) {
            // Ràng buộc UNIQUE trong DB bảo vệ cả khi hai yêu cầu đồng thời vượt qua bước kiểm tra trước.
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_EMPLOYEE",
                    "Email hoặc mã nhân viên đã tồn tại.");
        }
        return new ThemNhanVienResponse(nguoiDung.getId(), maNhanVien, nguoiDung.getHoTen(),
                nguoiDung.getNgaySinh(), nguoiDung.getGioiTinh(), email, nguoiDung.getSoDienThoai(),
                nguoiDung.getVaiTro(), nguoiDung.getTrangThai());
    }

    @Transactional
    public SuaNhanVienResponse suaNhanVien(Long id, SuaNhanVienRequest request, Long nguoiThucHienId) {
        List<Long> adminIds = nguoiDungRepository.khoaAdminDangHoatDong();
        NhanVien nhanVien = nhanVienRepository.findWithNguoiDungById(id)
                .orElseThrow(() -> new ResourceNotFoundException("EMPLOYEE_NOT_FOUND", "Không tìm thấy nhân viên."));
        if (request.vaiTro() != VaiTro.ADMIN && request.vaiTro() != VaiTro.NHAN_VIEN) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "Vai trò nhân viên không hợp lệ.",
                    List.of(new ErrorDetail("vaiTro", "INVALID_FIELD", "Chỉ nhận ADMIN hoặc NHAN_VIEN")));
        }
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        if (nguoiDungRepository.existsByTaiKhoanEmailIgnoreCaseAndIdNot(email, id)) {
            throw trungEmail();
        }
        NguoiDung nguoiDung = nhanVien.getNguoiDung();
        boolean doiVaiTro = nguoiDung.getVaiTro() != request.vaiTro();
        if (doiVaiTro && id.equals(nguoiThucHienId)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CANNOT_CHANGE_OWN_ROLE", "Không thể tự thay đổi vai trò của mình.");
        }
        if (doiVaiTro && nguoiDung.getVaiTro() == VaiTro.ADMIN && adminIds.contains(id) && adminIds.size() == 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "LAST_ACTIVE_ADMIN", "Không thể hạ quyền quản trị viên hoạt động cuối cùng.");
        }
        nguoiDung.setHoTen(request.hoTen().strip());
        nguoiDung.setNgaySinh(request.ngaySinh());
        nguoiDung.setGioiTinh(request.gioiTinh());
        nguoiDung.setTaiKhoanEmail(email);
        nguoiDung.setSoDienThoai(SoDienThoai.chuanHoa(request.soDienThoai()));
        nguoiDung.setVaiTro(request.vaiTro());
        try {
            nguoiDungRepository.saveAndFlush(nguoiDung);
        } catch (DataIntegrityViolationException ex) {
            // UNIQUE trong DB vẫn chặn email trùng nếu có yêu cầu đồng thời.
            throw trungEmail();
        }
        if (doiVaiTro) phienLamMoiService.thuHoiNguoiDung(id);
        return new SuaNhanVienResponse(id, nhanVien.getMaNhanVien(), nguoiDung.getHoTen(),
                nguoiDung.getNgaySinh(), nguoiDung.getGioiTinh(), email, nguoiDung.getSoDienThoai(),
                nguoiDung.getVaiTro(), nguoiDung.getTrangThai());
    }

    @Transactional
    public XoaNhanVienResponse xoaNhanVien(Long id, Long nguoiThucHienId) {
        if (id.equals(nguoiThucHienId)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CANNOT_DEACTIVATE_SELF",
                    "Không thể tự ngừng hoạt động tài khoản của mình.");
        }
        List<Long> adminIds = nguoiDungRepository.khoaAdminDangHoatDong();
        NhanVien nhanVien = nhanVienRepository.findWithNguoiDungById(id)
                .orElseThrow(() -> new ResourceNotFoundException("EMPLOYEE_NOT_FOUND", "Không tìm thấy nhân viên."));
        if (nhanVien.getNguoiDung().getTrangThai() == null
                || nhanVien.getNguoiDung().getTrangThai() != 1) {
            throw daNgungHoatDong();
        }
        if (adminIds.contains(id) && adminIds.size() == 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "LAST_ACTIVE_ADMIN", "Không thể ngừng hoạt động quản trị viên cuối cùng.");
        }
        // UPDATE có điều kiện để hai yêu cầu đồng thời không cùng báo xóa thành công.
        if (nguoiDungRepository.ngungHoatDongNeuDangHoatDong(id) != 1) {
            throw daNgungHoatDong();
        }
        phienLamMoiService.thuHoiNguoiDung(id);
        return new XoaNhanVienResponse(id, nhanVien.getMaNhanVien(), (byte) 0);
    }

    private BusinessException trungDuLieu(String field, String message) {
        return new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_EMPLOYEE", message,
                List.of(new ErrorDetail(field, "DUPLICATE", message)));
    }

    private BusinessException trungEmail() {
        return new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_EMPLOYEE_EMAIL", "Email đã được sử dụng.",
                List.of(new ErrorDetail("email", "DUPLICATE", "Email đã được sử dụng.")));
    }

    private BusinessException daNgungHoatDong() {
        return new BusinessException(HttpStatus.CONFLICT, "EMPLOYEE_ALREADY_INACTIVE",
                "Nhân viên đã ngừng hoạt động.");
    }
}
