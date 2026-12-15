package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.report.ReportResponse;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class BaoCaoExcel {
    public static final String MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String SHEET_NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PACKAGE_REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships";

    private BaoCaoExcel() {}

    public static byte[] taoTep(ReportResponse baoCao, ReportResponse doiChieu) {
        var bytes = new ByteArrayOutputStream();
        boolean coDoiChieu = doiChieu != null;
        try (var zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            ghi(zip, "[Content_Types].xml", """
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                    <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                    <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                    """ + (coDoiChieu ? """
                    <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                    """ : "") + "</Types>");
            ghi(zip, "_rels/.rels", "<Relationships xmlns=\"" + PACKAGE_REL_NS + "\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + REL_NS + "/officeDocument\" Target=\"xl/workbook.xml\"/>"
                    + "</Relationships>");
            ghi(zip, "xl/workbook.xml", "<workbook xmlns=\"" + SHEET_NS + "\" xmlns:r=\"" + REL_NS + "\"><sheets>"
                    + "<sheet name=\"Báo cáo\" sheetId=\"1\" r:id=\"rId1\"/>"
                    + (coDoiChieu ? "<sheet name=\"Đối chiếu\" sheetId=\"2\" r:id=\"rId2\"/>" : "")
                    + "</sheets></workbook>");
            ghi(zip, "xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"" + PACKAGE_REL_NS + "\">"
                    + lienKetTrang(1) + (coDoiChieu ? lienKetTrang(2) : "") + "</Relationships>");
            ghi(zip, "xl/worksheets/sheet1.xml", trangTinh(baoCao));
            if (coDoiChieu) ghi(zip, "xl/worksheets/sheet2.xml", trangTinh(doiChieu));
        } catch (IOException | XMLStreamException exception) {
            throw new IllegalStateException("Không xuất được báo cáo Excel.", exception);
        }
        return bytes.toByteArray();
    }

    private static String lienKetTrang(int soTrang) {
        return "<Relationship Id=\"rId" + soTrang + "\" Type=\"" + REL_NS
                + "/worksheet\" Target=\"worksheets/sheet" + soTrang + ".xml\"/>";
    }

    private static String trangTinh(ReportResponse report) throws XMLStreamException {
        var text = new StringWriter();
        XMLStreamWriter xml = XMLOutputFactory.newFactory().createXMLStreamWriter(text);
        xml.writeStartElement("worksheet");
        xml.writeDefaultNamespace(SHEET_NS);
        xml.writeStartElement("sheetData");
        dong(xml, "Từ ngày", report.startDate(), "Đến ngày", report.endDate(), "Đơn vị tiền", report.tienTe());
        dong(xml, "Mã", "Nội dung", "Số đơn đặt chỗ", "Số vé", "Giá gốc", "Doanh thu", "Lợi nhuận");
        for (var item : report.items()) {
            dong(xml, item.key(), item.label(), item.soDonDatCho(), item.soVeBanRa(),
                    item.tongGiaGoc(), item.doanhThu(), item.loiNhuan());
        }
        var summary = report.summary();
        dong(xml, "", "Tổng cộng", summary.tongSoDonDatCho(), summary.tongSoVe(), summary.tongGiaGoc(),
                summary.tongDoanhThu(), summary.tongLoiNhuan());
        xml.writeEndElement();
        xml.writeEndElement();
        xml.close();
        return text.toString();
    }

    private static void dong(XMLStreamWriter xml, Object... values) throws XMLStreamException {
        xml.writeStartElement("row");
        for (Object value : values) {
            xml.writeStartElement("c");
            if (value instanceof Number number) {
                xml.writeStartElement("v");
                xml.writeCharacters(number.toString());
                xml.writeEndElement();
            } else if (value != null) {
                xml.writeAttribute("t", "inlineStr");
                xml.writeStartElement("is");
                xml.writeStartElement("t");
                xml.writeCharacters(value.toString());
                xml.writeEndElement();
                xml.writeEndElement();
            }
            xml.writeEndElement();
        }
        xml.writeEndElement();
    }

    private static void ghi(ZipOutputStream zip, String name, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(xml.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
