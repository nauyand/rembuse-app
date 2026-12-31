package com.etdah.rembuseapps;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellAddress;

import java.io.File;
import java.io.InputStream;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Isi ketiga sheet untuk layar Preview.
 *
 * Dibaca dari workbook yang disusun dengan cara yang SAMA seperti saat
 * menyimpan, jadi yang terlihat di Preview adalah yang akan masuk ke file.
 */
public final class Pratinjau {

    /** Satu kelompok di sheet Rincian: Material, Jasa, atau Operasional. */
    public static class Bagian {
        public String nama;
        public String[] kepala;
        public final List<String[]> baris = new ArrayList<>();
        public String total;
    }

    /** Satu foto di sheet Lampiran. */
    public static class Foto {
        public final File file;
        public final String keterangan;
        public final int lebar;
        public final int tinggi;

        public Foto(File file, String keterangan, int lebar, int tinggi) {
            this.file = file;
            this.keterangan = keterangan;
            this.lebar = lebar;
            this.tinggi = tinggi;
        }
    }

    public String judulResume = "";
    public String judulRincian = "";

    /** Pasangan nama dan isi, misalnya "PIC" dan "Budi". */
    public final List<String[]> info = new ArrayList<>();
    public String[] kepalaItem;
    public final List<String[]> item = new ArrayList<>();
    public String total = "";
    public String kas = "";
    public String saldo = "";

    public final List<Bagian> bagian = new ArrayList<>();
    public final List<Foto> foto;

    private Pratinjau(List<Foto> foto) {
        this.foto = foto;
    }

    static Pratinjau susun(InputStream template, Map<String, Map<String, Object>> sel,
                           List<Foto> foto) throws Exception {
        Pratinjau p = new Pratinjau(foto);

        try (Workbook workbook = WorkbookFactory.create(template)) {
            ExcelHelper.isiSel(workbook, sel);
            boolean terhitung = ExcelHelper.hitungRumus(workbook);
            double[] jumlah = p.bacaRincian(workbook.getSheet("Rincian"));
            p.bacaResume(workbook.getSheet("Resume"), terhitung ? null : jumlah);
        }
        return p;
    }

    private double[] bacaRincian(Sheet s) {
        judulRincian = teks(s, "A2");
        int[][] letak = {{7, 9, 37}, {41, 43, 49}, {53, 55, 117}};
        double[] jumlah = new double[letak.length];

        for (int i = 0; i < letak.length; i++) {
            Bagian b = new Bagian();
            b.nama = teks(s, "A" + letak[i][0]);
            b.kepala = new String[6];
            for (int k = 0; k < 6; k++) {
                b.kepala[k] = ExcelHelper.teksSel(s, letak[i][0], k);
            }

            for (int r = letak[i][1]; r <= letak[i][2]; r++) {
                // Baris kosong bawaan template tidak ditampilkan.
                if (teks(s, "C" + r).isEmpty() && teks(s, "E" + r).isEmpty()) continue;

                String[] isi = new String[6];
                for (int k = 0; k < 6; k++) isi[k] = ExcelHelper.teksSel(s, r - 1, k);
                isi[2] = angka(s, "C" + r);
                b.baris.add(isi);
                jumlah[i] += nilai(s, "C" + r);
            }

            b.total = format(jumlah[i]);
            bagian.add(b);
        }
        return jumlah;
    }

    /** @param jumlah total per jenis, jika rumus tidak bisa dihitung di HP ini. */
    private void bacaResume(Sheet s, double[] jumlah) {
        judulResume = teks(s, "E3");

        for (int r = 8; r <= 12; r++) {
            String isi = teks(s, "G" + r);
            if (!isi.isEmpty()) info.add(new String[]{teks(s, "C" + r), isi});
        }

        kepalaItem = new String[]{teks(s, "C14"), teks(s, "D14"), teks(s, "H14")};
        double semua = 0;
        for (int i = 0; i < 3; i++) {
            double n = jumlah == null ? nilai(s, "H" + (15 + i)) : jumlah[i];
            semua += n;
            item.add(new String[]{teks(s, "C" + (15 + i)), teks(s, "D" + (15 + i)), format(n)});
        }

        total = jumlah == null ? angka(s, "H18") : format(semua);
        kas = angka(s, "H20");
        saldo = jumlah == null ? angka(s, "H22") : format(nilai(s, "H20") - semua);
    }

    private static String teks(Sheet s, String alamat) {
        CellAddress a = new CellAddress(alamat);
        return ExcelHelper.teksSel(s, a.getRow(), a.getColumn());
    }

    private static double nilai(Sheet s, String alamat) {
        CellAddress a = new CellAddress(alamat);
        Row baris = s.getRow(a.getRow());
        Cell sel = baris == null ? null : baris.getCell(a.getColumn());
        if (sel == null) return 0;
        CellType tipe = sel.getCellType() == CellType.FORMULA
                ? sel.getCachedFormulaResultType() : sel.getCellType();
        return tipe == CellType.NUMERIC ? sel.getNumericCellValue() : 0;
    }

    private static String angka(Sheet s, String alamat) {
        return format(nilai(s, alamat));
    }

    private static String format(double n) {
        return NumberFormat.getIntegerInstance(new Locale("id", "ID")).format(n);
    }
}
