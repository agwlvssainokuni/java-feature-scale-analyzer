/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cherry.fsa.testing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * 悪意のある zip（重なり型・中央ディレクトリの大きさの偽装）を、テストの中でバイト列から作る（NFR9.7 のテスト）。
 *
 * <p>{@link java.util.zip.ZipOutputStream} は正しい zip しか書けないため、ローカルヘッダー・中央ディレクトリ・終わりの記録を自分で並べる。
 */
public final class RawZip {

    private RawZip() {}

    /**
     * 中央ディレクトリの1つの項目。
     *
     * @param name 項目の名前
     * @param localHeaderOffset 指すローカルヘッダーの位置
     * @param declaredSize 中央ディレクトリに書く展開後の大きさ
     */
    private record CentralEntry(String name, int localHeaderOffset, int declaredSize) {}

    /**
     * 1つの展開データを、中央ディレクトリの複数の項目から指す重なり型の zip を書く。
     *
     * @param file 書き出す先
     * @param content 展開後の中身
     * @param entries 中央ディレクトリの項目の数
     * @return 書き出した先
     * @throws IOException 書き込みに失敗したとき
     */
    public static Path overlapping(Path file, byte[] content, int entries) throws IOException {
        byte[] compressed = deflate(content);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeLocal(out, "data.bin", content, compressed, content.length);
        List<CentralEntry> central = new ArrayList<>();
        for (int i = 0; i < entries; i++) {
            central.add(new CentralEntry("entry" + i + ".bin", 0, content.length));
        }
        writeCentral(out, central, content, compressed);
        Files.write(file, out.toByteArray());
        return file;
    }

    /**
     * 中央ディレクトリとローカルヘッダーに、実際より小さな展開後の大きさを書いた zip を書く。
     *
     * @param file 書き出す先
     * @param content 展開後の中身
     * @param declaredSize 書く展開後の大きさ
     * @return 書き出した先
     * @throws IOException 書き込みに失敗したとき
     */
    public static Path understated(Path file, byte[] content, int declaredSize) throws IOException {
        byte[] compressed = deflate(content);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeLocal(out, "data.bin", content, compressed, declaredSize);
        writeCentral(out, List.of(new CentralEntry("data.bin", 0, declaredSize)), content, compressed);
        Files.write(file, out.toByteArray());
        return file;
    }

    private static byte[] deflate(byte[] content) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        deflater.setInput(content);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        while (!deflater.finished()) {
            int n = deflater.deflate(buffer);
            out.write(buffer, 0, n);
        }
        deflater.end();
        return out.toByteArray();
    }

    private static int crc(byte[] content) {
        CRC32 crc = new CRC32();
        crc.update(content);
        return (int) crc.getValue();
    }

    private static void writeLocal(
            ByteArrayOutputStream out, String name, byte[] content, byte[] compressed, int declaredSize) {
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        ByteBuffer header = ByteBuffer.allocate(30).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(0x04034b50);
        header.putShort((short) 20); // 展開に要る版
        header.putShort((short) 0); // 印
        header.putShort((short) 8); // deflate
        header.putShort((short) 0); // 時刻
        header.putShort((short) 0x21); // 日付（1980-01-01）
        header.putInt(crc(content));
        header.putInt(compressed.length);
        header.putInt(declaredSize);
        header.putShort((short) nameBytes.length);
        header.putShort((short) 0);
        out.writeBytes(header.array());
        out.writeBytes(nameBytes);
        out.writeBytes(compressed);
    }

    private static void writeCentral(
            ByteArrayOutputStream out, List<CentralEntry> entries, byte[] content, byte[] compressed) {
        int start = out.size();
        for (CentralEntry entry : entries) {
            byte[] nameBytes = entry.name().getBytes(StandardCharsets.UTF_8);
            ByteBuffer header = ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN);
            header.putInt(0x02014b50);
            header.putShort((short) 20); // 作った版
            header.putShort((short) 20); // 展開に要る版
            header.putShort((short) 0);
            header.putShort((short) 8);
            header.putShort((short) 0);
            header.putShort((short) 0x21);
            header.putInt(crc(content));
            header.putInt(compressed.length);
            header.putInt(entry.declaredSize());
            header.putShort((short) nameBytes.length);
            header.putShort((short) 0); // 追加の欄
            header.putShort((short) 0); // 注釈
            header.putShort((short) 0); // ディスク
            header.putShort((short) 0); // 内部の属性
            header.putInt(0); // 外部の属性
            header.putInt(entry.localHeaderOffset());
            out.writeBytes(header.array());
            out.writeBytes(nameBytes);
        }
        int size = out.size() - start;
        ByteBuffer end = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN);
        end.putInt(0x06054b50);
        end.putShort((short) 0);
        end.putShort((short) 0);
        end.putShort((short) entries.size());
        end.putShort((short) entries.size());
        end.putInt(size);
        end.putInt(start);
        end.putShort((short) 0);
        out.writeBytes(end.array());
    }
}
