
package com.inkvoice.ai;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ExportManager {

    private static final String FOLDER = "InkVoice AI";

    private interface FileWriter {
        void write(OutputStream output) throws Exception;
    }

    private static String timestamp() {
        return new SimpleDateFormat(
                "yyyyMMdd_HHmmss",
                Locale.getDefault()
        ).format(new Date());
    }

    private static String saveFile(
            Context context,
            String filename,
            String mimeType,
            FileWriter writer
    ) throws Exception {

        OutputStream output;
        Uri uri = null;
        File legacyFile = null;

        if (Build.VERSION.SDK_INT >= 29) {

            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
            values.put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER
            );
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);

            uri = context.getContentResolver().insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values
            );

            if (uri == null) {
                throw new Exception("Could not create download file");
            }

            output = context.getContentResolver().openOutputStream(uri);

        } else {

            File directory = new File(
                    Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS
                    ),
                    FOLDER
            );

            if (!directory.exists() && !directory.mkdirs()) {
                throw new Exception("Could not create Downloads folder");
            }

            legacyFile = new File(directory, filename);
            output = new FileOutputStream(legacyFile);
        }

        if (output == null) {
            throw new Exception("Could not open download file");
        }

        try {
            writer.write(output);
            output.flush();
        } catch (Exception e) {
            if (uri != null) {
                context.getContentResolver().delete(uri, null, null);
            }
            if (legacyFile != null) legacyFile.delete();
            throw e;
        } finally {
            output.close();
        }

        if (uri != null && Build.VERSION.SDK_INT >= 29) {
            ContentValues completed = new ContentValues();
            completed.put(MediaStore.MediaColumns.IS_PENDING, 0);
            context.getContentResolver().update(
                    uri, completed, null, null
            );
        }

        return filename;
    }

    public static String exportCsv(
            Context context,
            String title,
            String topic,
            String mode,
            String notes
    ) throws Exception {

        String filename = "InkVoice_" + timestamp() + ".csv";

        return saveFile(
                context,
                filename,
                "text/csv",
                output -> {

                    StringBuilder csv = new StringBuilder();

                    // UTF-8 BOM helps Excel recognise the text encoding.
                    csv.append('\uFEFF');

                    csv.append("InkVoice AI Notebook\n");
                    csv.append("Mode,").append(csvValue(mode)).append("\n");
                    csv.append("Topic,").append(csvValue(topic)).append("\n");
                    csv.append("Title,").append(csvValue(title)).append("\n");
                    csv.append("\n");
                    csv.append("No.,Recognised Speech / Notes\n");

                    String[] lines = notes.split("\\n", -1);

                    for (int i = 0; i < lines.length; i++) {
                        csv.append(i + 1)
                                .append(",")
                                .append(csvValue(lines[i]))
                                .append("\n");
                    }

                    output.write(
                            csv.toString().getBytes(StandardCharsets.UTF_8)
                    );
                }
        );
    }

    private static String csvValue(String value) {
        if (value == null) value = "";

        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    public static String exportPdf(
            Context context,
            String title,
            String topic,
            String mode,
            String notes
    ) throws Exception {

        String filename = "InkVoice_" + timestamp() + ".pdf";

        return saveFile(
                context,
                filename,
                "application/pdf",
                output -> {

                    PdfDocument document = new PdfDocument();

                    try {
                        final int pageWidth = 595;
                        final int pageHeight = 842;
                        final int margin = 42;

                        Paint heading = new Paint();
                        heading.setTextSize(21);
                        heading.setFakeBoldText(true);

                        Paint subheading = new Paint();
                        subheading.setTextSize(12);
                        subheading.setFakeBoldText(true);

                        Paint body = new Paint();
                        body.setTextSize(12);

                        List<String> lines = new ArrayList<>();

                        lines.add("INKVOICE AI");
                        lines.add("");
                        lines.add("Notebook: " + title);
                        lines.add("Mode: " + mode);
                        lines.add("Topic: " + topic);
                        lines.add("");
                        lines.add("NOTES");
                        lines.add("");

                        if (notes == null || notes.trim().isEmpty()) {
                            lines.add("No notes recorded.");
                        } else {
                            String[] paragraphs = notes.split("\\n", -1);

                            for (String paragraph : paragraphs) {
                                if (paragraph.isEmpty()) {
                                    lines.add("");
                                    continue;
                                }

                                int start = 0;

                                while (start < paragraph.length()) {
                                    int count = body.breakText(
                                            paragraph.substring(start),
                                            true,
                                            pageWidth - margin * 2,
                                            null
                                    );

                                    if (count <= 0) count = 1;

                                    lines.add(
                                            paragraph.substring(
                                                    start, start + count
                                            )
                                    );

                                    start += count;
                                }
                            }
                        }

                        int pageNumber = 1;
                        PdfDocument.Page page = null;
                        Canvas canvas = null;
                        float y = margin;

                        for (int i = 0; i < lines.size(); i++) {

                            String line = lines.get(i);

                            if (page == null || y > pageHeight - margin) {

                                if (page != null) {
                                    document.finishPage(page);
                                }

                                PdfDocument.PageInfo info =
                                        new PdfDocument.PageInfo.Builder(
                                                pageWidth,
                                                pageHeight,
                                                pageNumber++
                                        ).create();

                                page = document.startPage(info);
                                canvas = page.getCanvas();
                                y = margin;
                            }

                            Paint selectedPaint = body;

                            if (i == 0) {
                                selectedPaint = heading;
                            } else if (
                                    line.startsWith("Notebook:")
                                    || line.startsWith("Mode:")
                                    || line.startsWith("Topic:")
                                    || line.equals("NOTES")
                            ) {
                                selectedPaint = subheading;
                            }

                            canvas.drawText(
                                    line,
                                    margin,
                                    y,
                                    selectedPaint
                            );

                            y += selectedPaint.getTextSize() + 10;
                        }

                        if (page != null) {
                            document.finishPage(page);
                        }

                        document.writeTo(output);

                    } finally {
                        document.close();
                    }
                }
        );
    }
}
