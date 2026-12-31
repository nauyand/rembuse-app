package com.etdah.rembuseapps;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.ClientAnchor;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Drawing;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellAddress;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFPictureData;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFShape;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class ExcelHelper {

    /** Ukuran 1 piksel dalam satuan EMU (dipakai posisi gambar di Excel). */
    private static final int EMU_PER_PIKSEL = 9525;

    /** Tinggi foto di sheet Lampiran (piksel). */
    private static final float TINGGI_FOTO = 420f;

    /** Lebar maksimal foto di sheet Lampiran (piksel). */
    private static final float LEBAR_MAKS_FOTO = 700f;

    /** Logo perusahaan selalu berada di atas baris ini (indeks dari 0). */
    private static final int BATAS_BARIS_LOGO = 8;

    /** Batas baris yang diperiksa (template punya sel nyasar di baris 1048576). */
    private static final int BARIS_MAKS = 2000;

    /** Sel yang selalu diisi aplikasi, jadi tidak dianggap catatan manual. */
    private static final Set<String> SEL_APLIKASI = new HashSet<>(Arrays.asList(
            "Resume!E3", "Resume!G10", "Resume!G11", "Resume!G12", "Resume!H20",
            "Rincian!A2"));

    /** Teks yang ditulis aplikasi di kolom Keterangan (F) dan sheet Lampiran. */
    private static final Pattern POLA_KETERANGAN_APLIKASI =
            Pattern.compile("^(Bon: lampiran|Tanpa bon)");
    private static final Pattern POLA_LAMPIRAN_APLIKASI =
            Pattern.compile("^(Bon (Material|Jasa|Operasional) no\\.|Lampiran lain)");

    /** Satu gambar beserta keterangannya. */
    public static class Gambar {
        public final byte[] data;
        public final int lebar;
        public final int tinggi;
        public final String keterangan;

        public Gambar(byte[] data, int lebar, int tinggi, String keterangan) {
            this.data = data;
            this.lebar = lebar;
            this.tinggi = tinggi;
            this.keterangan = keterangan == null ? "" : keterangan;
        }
    }

    /** Semua data yang dibaca dari file reimbursement. */
    public static class ReimburseData {
        public final Map<String, String> resume = new LinkedHashMap<>();

        /** Baris yang ada isinya saja, masing-masing kolom A-F. */
        public final List<List<String>> material = new ArrayList<>();
        public final List<List<String>> jasa = new ArrayList<>();
        public final List<List<String>> operasional = new ArrayList<>();

        public final List<Gambar> photos = new ArrayList<>();

        /** Jumlah gambar yang ada di file tetapi datanya tidak bisa diambil. */
        public int fotoTidakTerbaca = 0;

        /**
         * Isi yang diketik manual di Excel di luar sel yang dikelola aplikasi
         * (misalnya No. ref). Sheet -> alamat sel -> nilai. Ditulis kembali
         * saat file disimpan.
         */
        public final Map<String, Map<String, Object>> selLain = new LinkedHashMap<>();

        /** Isi yang TIDAK bisa dipertahankan aplikasi saat file ditimpa. */
        public final List<String> peringatan = new ArrayList<>();
    }

    // =====================================================================
    // Membaca
    // =====================================================================

    /**
     * Mengambil teks sel. Sengaja TIDAK memakai DataFormatter: pada format
     * tertentu (misalnya format akuntansi) DataFormatter memanggil
     * java.awt.Color yang tidak ada di Android sehingga aplikasi crash.
     * Tanggal selalu dikembalikan sebagai dd/MM/yyyy.
     */
    static String cellText(Cell cell) {
        if (cell == null) return "";

        try {
            CellType type = cell.getCellType();

            // Untuk sel rumus, gunakan hasil terakhir yang tersimpan.
            if (type == CellType.FORMULA) {
                type = cell.getCachedFormulaResultType();
            }

            switch (type) {
                case STRING:
                    return cell.getStringCellValue().trim();

                case NUMERIC:
                    if (DateUtil.isCellDateFormatted(cell)) {
                        return new SimpleDateFormat("dd/MM/yyyy", Locale.US)
                                .format(cell.getDateCellValue());
                    }
                    return angkaPolos(cell.getNumericCellValue());

                case BOOLEAN:
                    return String.valueOf(cell.getBooleanCellValue());

                default:
                    return "";
            }
        } catch (Throwable t) {
            // Jangan sampai satu sel aneh membuat seluruh file gagal dibuka.
            return "";
        }
    }

    private static String angkaPolos(double angka) {
        if (angka == Math.rint(angka) && Math.abs(angka) < 1e15) {
            return String.valueOf((long) angka);
        }
        // Maksimal 2 desimal, supaya "1234.567" tidak terbaca sebagai
        // 1.234.567 oleh MainActivity.parseAngka().
        return java.math.BigDecimal.valueOf(angka)
                .setScale(2, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    static String teksSel(Sheet sheet, int baris, int kolom) {
        if (baris < 0) return "";
        Row row = sheet.getRow(baris);
        return row == null ? "" : cellText(row.getCell(kolom));
    }

    /** Membaca satu sel (dipakai untuk verifikasi hasil ekspor). */
    public static String readCell(
            InputStream input,
            String sheetName,
            String cellAddress
    ) throws Exception {
        try (Workbook workbook = WorkbookFactory.create(input)) {
            Sheet sheet = workbook.getSheet(sheetName);

            if (sheet == null) {
                throw new IllegalArgumentException(
                        "Sheet tidak ditemukan: " + sheetName);
            }

            CellAddress address = new CellAddress(cellAddress);
            return teksSel(sheet, address.getRow(), address.getColumn());
        }
    }

    /**
     * Membaca seluruh isi file reimbursement dengan SEKALI buka.
     * File dibuka langsung dari disk dalam mode baca-saja agar hemat memori.
     *
     * @param templateInput TEMPLATE.xlsx, pembanding untuk mengenali isi yang
     *                      ditambahkan manual di Excel.
     */
    public static ReimburseData readReimbursement(
            File file, InputStream templateInput) throws Exception {

        ReimburseData data = new ReimburseData();

        try (Workbook workbook = WorkbookFactory.create(file, null, true)) {
            Sheet resume = workbook.getSheet("Resume");
            Sheet rincian = workbook.getSheet("Rincian");

            if (resume == null || rincian == null) {
                throw new Exception(
                        "Bukan file reimbursement: sheet Resume/Rincian tidak ditemukan.");
            }

            for (String alamat : new String[]{"G10", "G11", "G12", "H20"}) {
                CellAddress address = new CellAddress(alamat);
                data.resume.put(alamat,
                        teksSel(resume, address.getRow(), address.getColumn()));
            }

            int[] material = cariBagian(rincian, "Material", 9, 37);
            int[] jasa = cariBagian(rincian, "Jasa", 43, 49);
            int[] operasional = cariBagian(rincian, "Operasional", 55, 117);

            bacaBaris(rincian, material, data.material);
            bacaBaris(rincian, jasa, data.jasa);
            bacaBaris(rincian, operasional, data.operasional);

            bacaFoto(workbook, data);

            boolean susunanBaku = material[0] == 9 && material[1] == 37
                    && jasa[0] == 43 && jasa[1] == 49
                    && operasional[0] == 55 && operasional[1] == 117;

            try (Workbook template = WorkbookFactory.create(templateInput)) {
                periksaIsiLain(workbook, template, susunanBaku, data);
            }
        }

        return data;
    }

    /**
     * Mencari baris pertama dan terakhir (nomor baris Excel) satu kelompok
     * transaksi dari judul dan baris "Total"-nya, supaya tetap terbaca benar
     * walaupun ada baris yang disisipkan atau dihapus di Excel.
     */
    static int[] cariBagian(Sheet sheet, String judul, int awalBaku, int akhirBaku) {
        int batas = Math.min(sheet.getLastRowNum(), BARIS_MAKS);

        for (int r = 0; r < batas; r++) {
            if (!judul.equalsIgnoreCase(teksSel(sheet, r, 0))
                    || !"No".equalsIgnoreCase(teksSel(sheet, r + 1, 0))) {
                continue;
            }

            for (int akhir = r + 2; akhir <= batas; akhir++) {
                if ("Total".equalsIgnoreCase(teksSel(sheet, akhir, 0))) {
                    return new int[]{r + 3, akhir};
                }
            }
        }

        return new int[]{awalBaku, akhirBaku};
    }

    /** Membaca kolom A-F untuk baris yang punya tanggal, nominal, atau uraian. */
    static void bacaBaris(Sheet sheet, int[] bagian, List<List<String>> result) {
        for (int r = bagian[0] - 1; r < bagian[1]; r++) {
            List<String> values = new ArrayList<>();

            for (int c = 0; c < 6; c++) {
                values.add(teksSel(sheet, r, c));
            }

            // Baris yang hanya berisi nomor/kategori adalah baris kosong
            // bawaan template.
            if (values.get(1).isEmpty() && values.get(2).isEmpty()
                    && values.get(4).isEmpty()) {
                continue;
            }

            // Tanpa nomor: pakai urutan barisnya, sama seperti saat diekspor.
            if (values.get(0).isEmpty()) {
                values.set(0, String.valueOf(r - bagian[0] + 2));
            }

            result.add(values);
        }
    }

    /**
     * Mengumpulkan SEMUA foto di file. Satu gambar yang bermasalah tidak
     * boleh membuat seluruh file gagal dibuka.
     */
    private static void bacaFoto(Workbook workbook, ReimburseData data) {
        Set<String> sudahDibaca = new HashSet<>();

        // 1. Foto di sheet Lampiran, dengan keterangan satu baris di atasnya.
        Sheet lampiran = workbook.getSheet("Lampiran");

        for (XSSFPicture gambar : daftarGambar(lampiran)) {
            try {
                XSSFPictureData isi = gambar.getPictureData();

                String keterangan = "";
                try {
                    XSSFClientAnchor anchor = gambar.getClientAnchor();
                    keterangan = teksSel(lampiran, anchor.getRow1() - 1, 0);
                } catch (Throwable ignored) {
                    // File lama tanpa keterangan.
                }

                data.photos.add(new Gambar(isi.getData(), 0, 0, keterangan));
                sudahDibaca.add(namaBagian(isi));
            } catch (Throwable t) {
                // Misalnya gambar berupa tautan ke file di komputer lain.
                data.fotoTidakTerbaca++;
                android.util.Log.w("REMBUSE_EXCEL", "Gambar dilewati", t);
            }
        }

        // 2. Logo perusahaan di kepala sheet bukan foto bon.
        for (String nama : new String[]{"Resume", "Rincian"}) {
            for (XSSFPicture gambar : daftarGambar(workbook.getSheet(nama))) {
                try {
                    if (gambar.getClientAnchor().getRow1() < BATAS_BARIS_LOGO) {
                        sudahDibaca.add(namaBagian(gambar.getPictureData()));
                    }
                } catch (Throwable ignored) {
                    // Akan terbaca sebagai lampiran biasa.
                }
            }
        }

        // 3. Sisanya: foto yang digrup, ditempel di sheet lain, dan sebagainya.
        for (Object objek : workbook.getAllPictures()) {
            if (!(objek instanceof XSSFPictureData)) continue;

            XSSFPictureData isi = (XSSFPictureData) objek;
            if (!sudahDibaca.add(namaBagian(isi))) continue;

            data.photos.add(new Gambar(isi.getData(), 0, 0, ""));
        }
    }

    private static List<XSSFPicture> daftarGambar(Sheet sheet) {
        List<XSSFPicture> hasil = new ArrayList<>();
        if (!(sheet instanceof XSSFSheet)) return hasil;

        XSSFDrawing drawing = ((XSSFSheet) sheet).getDrawingPatriarch();
        if (drawing == null) return hasil;

        for (XSSFShape shape : drawing.getShapes()) {
            if (shape instanceof XSSFPicture) hasil.add((XSSFPicture) shape);
        }
        return hasil;
    }

    private static String namaBagian(XSSFPictureData isi) {
        return isi.getPackagePart().getPartName().getName();
    }

    /**
     * Membandingkan file dengan template untuk menemukan isi yang ditambahkan
     * manual di Excel. Yang bisa dipertahankan masuk ke data.selLain, sisanya
     * dicatat di data.peringatan.
     */
    private static void periksaIsiLain(
            Workbook workbook, Workbook template, boolean susunanBaku, ReimburseData data) {

        for (Sheet sheet : workbook) {
            if (template.getSheet(sheet.getSheetName()) == null
                    && (sheet.getPhysicalNumberOfRows() > 0
                        || !daftarGambar(sheet).isEmpty())) {
                data.peringatan.add("Sheet tambahan \"" + sheet.getSheetName() + "\"");
            }
        }

        if (!susunanBaku) {
            data.peringatan.add("Baris yang disisipkan atau dihapus di sheet Rincian "
                    + "(susunannya kembali seperti template)");
        }

        int catatan = 0;
        for (List<List<String>> kelompok : Arrays.asList(
                data.material, data.jasa, data.operasional)) {
            for (List<String> baris : kelompok) {
                String ket = baris.get(5);
                if (!ket.isEmpty() && !POLA_KETERANGAN_APLIKASI.matcher(ket).find()) catatan++;
            }
        }
        if (catatan > 0) {
            data.peringatan.add("Catatan di kolom Keterangan sheet Rincian ("
                    + catatan + " baris)");
        }

        List<String> selHilang = new ArrayList<>();

        for (String nama : new String[]{"Resume", "Rincian", "Lampiran"}) {
            Sheet sheet = workbook.getSheet(nama);
            Sheet asli = template.getSheet(nama);
            if (sheet == null || asli == null) continue;
            if (nama.equals("Rincian") && !susunanBaku) continue;

            for (Row row : sheet) {
                if (row.getRowNum() > BARIS_MAKS) break;

                for (Cell cell : row) {
                    int r = row.getRowNum();
                    int c = cell.getColumnIndex();
                    String alamat = new CellAddress(r, c).formatAsString();

                    if (SEL_APLIKASI.contains(nama + "!" + alamat)) continue;

                    // Kolom A-F baris transaksi sudah dibaca bacaBaris().
                    boolean barisTransaksi = nama.equals("Rincian")
                            && ((r >= 8 && r <= 36) || (r >= 42 && r <= 48)
                                || (r >= 54 && r <= 116));
                    if (barisTransaksi && c < 6) continue;

                    Row barisAsli = asli.getRow(r);
                    Cell selAsli = barisAsli == null ? null : barisAsli.getCell(c);
                    boolean rumusAsli = selAsli != null
                            && selAsli.getCellType() == CellType.FORMULA;

                    if (cell.getCellType() == CellType.FORMULA) {
                        // Jika ada baris yang disisipkan, rumus ikut bergeser
                        // dengan sendirinya; itu bukan perubahan manual.
                        if (susunanBaku && (!rumusAsli || !cell.getCellFormula()
                                .equals(selAsli.getCellFormula()))) {
                            selHilang.add(nama + "!" + alamat);
                        }
                        continue;
                    }

                    String teks = cellText(cell);
                    // Total yang diketik manual dihitung ulang oleh rumus template.
                    if (teks.isEmpty() || rumusAsli || teks.equals(cellText(selAsli))) continue;

                    if (nama.equals("Lampiran")) {
                        if (!POLA_LAMPIRAN_APLIKASI.matcher(teks).find()) {
                            selHilang.add(nama + "!" + alamat);
                        }
                    } else if (barisTransaksi) {
                        // Isinya bisa bergeser ke transaksi lain, jadi tidak
                        // aman untuk ditulis kembali di alamat yang sama.
                        selHilang.add(nama + "!" + alamat);
                    } else {
                        Map<String, Object> isi = data.selLain.get(nama);
                        if (isi == null) {
                            isi = new LinkedHashMap<>();
                            data.selLain.put(nama, isi);
                        }
                        boolean angka = cell.getCellType() == CellType.NUMERIC
                                && !DateUtil.isCellDateFormatted(cell);
                        isi.put(alamat, angka ? (Object) cell.getNumericCellValue() : teks);
                    }
                }
            }
        }

        if (!selHilang.isEmpty()) {
            int tampil = Math.min(selHilang.size(), 5);
            StringBuilder sb = new StringBuilder("Isi atau rumus yang ditambahkan manual di ");
            for (int i = 0; i < tampil; i++) {
                if (i > 0) sb.append(", ");
                sb.append(selHilang.get(i));
            }
            if (selHilang.size() > tampil) {
                sb.append(", dan ").append(selHilang.size() - tampil).append(" sel lain");
            }
            data.peringatan.add(sb.toString());
        }
    }

    // =====================================================================
    // Menulis
    // =====================================================================

    public static void writeWorkbook(
            InputStream templateInput,
            OutputStream output,
            Map<String, Map<String, Object>> allValues,
            List<Gambar> photos
    ) throws Exception {

        try (Workbook workbook = WorkbookFactory.create(templateInput)) {

            // 1. Tulis data sel pada semua sheet.
            isiSel(workbook, allValues);

            // 2. Sisipkan foto bon pada sheet Lampiran, masing-masing
            //    dengan keterangan di atasnya dan proporsi aslinya.
            if (photos != null && !photos.isEmpty()) {
                Sheet lampiran = workbook.getSheet("Lampiran");

                if (lampiran == null) {
                    throw new IllegalArgumentException(
                            "Sheet Lampiran tidak ditemukan.");
                }

                Drawing<?> drawing = lampiran.createDrawingPatriarch();
                CreationHelper helper = workbook.getCreationHelper();

                float tinggiBaris = lampiran.getDefaultRowHeightInPoints() * 96f / 72f;
                if (tinggiBaris <= 0) tinggiBaris = 20f;

                int baris = 0;

                for (Gambar foto : photos) {
                    if (foto == null || foto.data == null || foto.data.length == 0) {
                        continue;
                    }

                    // Keterangan foto.
                    tulisSel(lampiran, baris, 0, foto.keterangan);

                    int pictureType = isPng(foto.data)
                            ? Workbook.PICTURE_TYPE_PNG
                            : Workbook.PICTURE_TYPE_JPEG;

                    int pictureIndex = workbook.addPicture(foto.data, pictureType);

                    // Hitung ukuran agar foto tidak gepeng.
                    float rasio = foto.lebar > 0 && foto.tinggi > 0
                            ? (float) foto.lebar / foto.tinggi
                            : 0.75f;

                    float tinggi = TINGGI_FOTO;
                    float lebar = tinggi * rasio;

                    if (lebar > LEBAR_MAKS_FOTO) {
                        lebar = LEBAR_MAKS_FOTO;
                        tinggi = lebar / rasio;
                    }

                    int barisAwal = baris + 1;

                    ClientAnchor anchor = helper.createClientAnchor();
                    anchor.setCol1(0);
                    anchor.setRow1(barisAwal);
                    anchor.setDx1(0);
                    anchor.setDy1(0);

                    // Kolom akhir + sisa piksel.
                    int kolom = 0;
                    float sisaLebar = lebar;
                    while (true) {
                        float lebarKolom = lampiran.getColumnWidthInPixels(kolom);
                        if (lebarKolom <= 0) lebarKolom = 64f;
                        if (sisaLebar <= lebarKolom || kolom > 50) break;
                        sisaLebar -= lebarKolom;
                        kolom++;
                    }
                    anchor.setCol2(kolom);
                    anchor.setDx2(Math.round(sisaLebar * EMU_PER_PIKSEL));

                    // Baris akhir + sisa piksel.
                    int jumlahBarisPenuh = (int) (tinggi / tinggiBaris);
                    float sisaTinggi = tinggi - jumlahBarisPenuh * tinggiBaris;
                    anchor.setRow2(barisAwal + jumlahBarisPenuh);
                    anchor.setDy2(Math.round(sisaTinggi * EMU_PER_PIKSEL));

                    anchor.setAnchorType(ClientAnchor.AnchorType.MOVE_AND_RESIZE);

                    drawing.createPicture(anchor, pictureIndex);

                    // Foto berikutnya: beri jarak 2 baris.
                    baris = barisAwal + jumlahBarisPenuh + 3;
                }
            }

            // 3. Hitung ulang rumus template (total, saldo) agar nilainya
            //    langsung tampil, dan minta Excel menghitung ulang saat dibuka.
            workbook.setForceFormulaRecalculation(true);
            hitungRumus(workbook);

            // 4. Simpan workbook sekali saja.
            workbook.write(output);
            output.flush();
        }
    }

    /** Mengisi sel: nama sheet -> alamat sel -> nilai. */
    static void isiSel(Workbook workbook, Map<String, Map<String, Object>> semua) {
        for (Map.Entry<String, Map<String, Object>> isiSheet : semua.entrySet()) {
            Sheet sheet = workbook.getSheet(isiSheet.getKey());

            if (sheet == null) {
                throw new IllegalArgumentException(
                        "Sheet tidak ditemukan: " + isiSheet.getKey());
            }

            for (Map.Entry<String, Object> sel : isiSheet.getValue().entrySet()) {
                CellAddress address = new CellAddress(sel.getKey());
                tulisSel(sheet, address.getRow(), address.getColumn(), sel.getValue());
            }
        }
    }

    /** @return false jika rumus tidak bisa dihitung di HP ini. */
    static boolean hitungRumus(Workbook workbook) {
        try {
            workbook.getCreationHelper()
                    .createFormulaEvaluator()
                    .evaluateAll();
            return true;
        } catch (Throwable t) {
            // Tidak fatal: Excel tetap menghitung ulang saat dibuka.
            android.util.Log.w("REMBUSE_EXCEL", "Evaluasi rumus dilewati", t);
            return false;
        }
    }

    private static void tulisSel(Sheet sheet, int baris, int kolom, Object value) {
        Row row = sheet.getRow(baris);
        if (row == null) row = sheet.createRow(baris);

        Cell cell = row.getCell(kolom);
        if (cell == null) cell = row.createCell(kolom);

        if (value == null) {
            cell.setBlank();
        } else if (value instanceof Number) {
            cell.setCellValue(((Number) value).doubleValue());
        } else if (value instanceof Boolean) {
            cell.setCellValue((Boolean) value);
        } else {
            cell.setCellValue(value.toString());
        }
    }

    private static boolean isPng(byte[] data) {
        return data.length >= 8
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47
                && data[4] == 0x0D
                && data[5] == 0x0A
                && data[6] == 0x1A
                && data[7] == 0x0A;
    }
}
