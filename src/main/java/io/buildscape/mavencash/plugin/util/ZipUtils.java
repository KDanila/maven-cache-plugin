package io.buildscape.mavencash.plugin.util;

import java.io.*;
import java.util.zip.*;

public class ZipUtils {

    public static boolean unzipToDirectory(InputStream zipStream, File targetDir) {
        try (ZipInputStream zis = new ZipInputStream(zipStream)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                File outFile = new File(targetDir, entry.getName());
                if (entry.isDirectory()) {
                    outFile.mkdirs();
                } else {
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    try (OutputStream os = new FileOutputStream(outFile)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = zis.read(buf)) >= 0) {
                            os.write(buf, 0, n);
                        }
                    }
                }
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public static boolean zipDirectory(File srcDir, File outZip) {
        if (srcDir == null || !srcDir.exists()) return false;
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outZip))) {
            zipRec(srcDir, srcDir, zos);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void zipRec(File root, File current, ZipOutputStream zos) throws IOException {
        File[] files = current.listFiles();
        if (files == null) return;
        for (File f : files) {
            String entryName = root.toPath().relativize(f.toPath()).toString();
            if (f.isDirectory()) {
                zos.putNextEntry(new ZipEntry(entryName + "/"));
                zos.closeEntry();
                zipRec(root, f, zos);
            } else {
                zos.putNextEntry(new ZipEntry(entryName));
                try (InputStream is = new FileInputStream(f)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = is.read(buf)) >= 0) {
                        zos.write(buf, 0, n);
                    }
                }
                zos.closeEntry();
            }
        }
    }
}

