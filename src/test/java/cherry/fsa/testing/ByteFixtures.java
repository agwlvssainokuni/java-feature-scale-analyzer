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
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 改行・BOM・文字コード・深い入れ子の境界のバイト列を作る、テストだけの道具（BR7.3）。
 *
 * <p>{@code .gitattributes} の LF への統一と Spotless の整形に影響されないよう、これらの場合はファイルとして置かず、ここで LF・UTF-8 の本文からバイト列を作る。
 */
public final class ByteFixtures {

    /** UTF-8 の BOM。 */
    private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    /** 改行・BOM の場合の元になる本文（LF・UTF-8、13 行。code 7・comment 5・blank 1）。 */
    public static final String SAMPLE = """
            package fixture.generated;

            /*
             * ブロックコメント
             */
            public class Sample {
                // 行コメント
                private String url = "http://example.com/*x*/";
                int add(int a, int b) {
                    return a + b; // 足す
                }
            }
            // 末尾
            """;

    private ByteFixtures() {}

    /**
     * LF の本文を UTF-8 のバイト列にする。
     *
     * @param lfText LF で区切った本文
     * @return バイト列
     */
    public static byte[] lf(String lfText) {
        return lfText.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * LF を CRLF に置き換えたバイト列。
     *
     * @param lfText LF で区切った本文
     * @return バイト列
     */
    public static byte[] crlf(String lfText) {
        return lf(lfText.replace("\n", "\r\n"));
    }

    /**
     * LF を CR に置き換えたバイト列。
     *
     * @param lfText LF で区切った本文
     * @return バイト列
     */
    public static byte[] cr(String lfText) {
        return lf(lfText.replace("\n", "\r"));
    }

    /**
     * 改行を LF・CRLF・CR の順に交互に使ったバイト列。
     *
     * @param lfText LF で区切った本文
     * @return バイト列
     */
    public static byte[] mixed(String lfText) {
        String[] terminators = {"\n", "\r\n", "\r"};
        StringBuilder text = new StringBuilder();
        int count = 0;
        for (int i = 0; i < lfText.length(); i++) {
            char c = lfText.charAt(i);
            if (c == '\n') {
                text.append(terminators[count % terminators.length]);
                count++;
            } else {
                text.append(c);
            }
        }
        return lf(text.toString());
    }

    /**
     * 先頭に UTF-8 の BOM を付けたバイト列。
     *
     * @param content 元のバイト列
     * @return BOM 付きのバイト列
     */
    public static byte[] withBom(byte[] content) {
        return concat(BOM, content);
    }

    /**
     * Shift_JIS の日本語のコメントを1行含む、UTF-8 として読めないバイトを持つソース（5 行。code 4・comment 1）。
     *
     * @return バイト列
     */
    public static byte[] shiftJisComment() {
        Charset shiftJis = Charset.forName("Shift_JIS");
        return concat(
                lf("package fixture.generated;\nclass ShiftJis {\n"),
                "    // 日本語のコメント\n".getBytes(shiftJis),
                lf("    int value = 1;\n}\n"));
    }

    /**
     * 括弧の入れ子が深い式を持つソース（4 行）。
     *
     * @param depth 入れ子の段数
     * @return バイト列
     */
    public static byte[] deepNesting(int depth) {
        return lf("package fixture.generated;\nclass Deep {\n    int x = "
                + "(".repeat(depth)
                + "1"
                + ")".repeat(depth)
                + ";\n}\n");
    }

    /**
     * cloc との比較に使う、テストの中で作る場合の一式（相対パス → バイト列。並びは固定）。
     *
     * @return 相対パスごとのバイト列
     */
    public static Map<String, byte[]> clocCases() {
        Map<String, byte[]> cases = new LinkedHashMap<>();
        cases.put("generated/Lf.java", lf(SAMPLE));
        cases.put("generated/Crlf.java", crlf(SAMPLE));
        cases.put("generated/Cr.java", cr(SAMPLE));
        cases.put("generated/Mixed.java", mixed(SAMPLE));
        cases.put("generated/Bom.java", withBom(lf(SAMPLE)));
        cases.put("generated/NoFinalNewline.java", lf(SAMPLE.stripTrailing()));
        cases.put("generated/ShiftJis.java", shiftJisComment());
        return Collections.unmodifiableMap(cases);
    }

    /**
     * バイト列をディレクトリの中に書き出す（途中のディレクトリも作る）。
     *
     * @param directory 書き出す先（JUnit の一時ディレクトリなど）
     * @param relativePath 相対パス（区切りは {@code /}）
     * @param content バイト列
     * @return 書き出したファイル
     * @throws IOException 書き出せなかったとき
     */
    public static Path write(Path directory, String relativePath, byte[] content) throws IOException {
        Path file = directory.resolve(relativePath);
        Files.createDirectories(file.getParent());
        return Files.write(file, content);
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }
}
