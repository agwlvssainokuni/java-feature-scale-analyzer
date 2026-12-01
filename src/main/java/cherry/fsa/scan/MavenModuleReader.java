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
package cherry.fsa.scan;

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.InputText;
import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.jspecify.annotations.Nullable;

/**
 * pom.xml の {@code <project><modules><module>} の値を読む（BR1.2、NFR10.4、security-design.md 3）。Maven は実行しない（NFR5.1）。
 *
 * <p>JDK の StAX を、DTD・外部の実体・外部のスキーマを読まない設定で使う。DTD の出来事（DOCTYPE）と実体の参照は、黙って読み飛ばさずに入力の誤りにする。要素の入れ子は 64 段まで。{@code
 * <profiles>} の中の {@code <modules>}・{@code <parent>}・{@code <repositories>} などは読まない（親の pom も取りに行かない）。
 */
final class MavenModuleReader {

    /** 要素の入れ子の上限。 */
    static final int MAX_DEPTH = 64;

    private static final List<String> MODULE_PATH = List.of("project", "modules", "module");

    /**
     * {@code <module>} の値。
     *
     * @param value 書かれた値（前後の空白を除く）
     * @param line 値が書かれた行
     */
    record ModuleEntry(String value, int line) {
        ModuleEntry {
            Objects.requireNonNull(value, "value");
        }
    }

    private MavenModuleReader() {}

    /**
     * pom.xml を読む。
     *
     * @param pom pom.xml
     * @param relativePath 対象ルートからの相対パス（誤りの表示に使う）
     * @return {@code <module>} の値（書かれた順）
     * @throws FsaInputException 読めない・XML として正しくない・DOCTYPE や実体の参照がある・入れ子が深すぎるとき
     */
    static List<ModuleEntry> read(Path pom, String relativePath) {
        byte[] bytes = InputText.readBytes(pom, relativePath);
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, false);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        List<ModuleEntry> modules = new ArrayList<>();
        XMLStreamReader reader = null;
        try {
            reader = factory.createXMLStreamReader(new ByteArrayInputStream(bytes));
            List<String> path = new ArrayList<>();
            StringBuilder text = null;
            int textLine = 0;
            while (reader.hasNext()) {
                int event = reader.next();
                switch (event) {
                    case XMLStreamConstants.DTD ->
                        throw error(
                                pom,
                                relativePath,
                                reader,
                                "DOCTYPE（DTD）があります。",
                                "pom.xml から <!DOCTYPE ...> を消してください（このツールは DTD を読みません）。");
                    case XMLStreamConstants.ENTITY_REFERENCE ->
                        throw error(
                                pom,
                                relativePath,
                                reader,
                                "実体の参照（&" + DisplayText.quote(reader.getLocalName()) + ";）があります。",
                                "pom.xml から実体の参照を消してください（このツールは実体を展開しません）。");
                    case XMLStreamConstants.START_ELEMENT -> {
                        path.add(reader.getLocalName());
                        if (path.size() > MAX_DEPTH) {
                            throw error(
                                    pom,
                                    relativePath,
                                    reader,
                                    "要素の入れ子が深すぎます（" + MAX_DEPTH + " 段まで）。",
                                    "pom.xml の要素の入れ子を浅くしてください。");
                        }
                        if (path.equals(MODULE_PATH)) {
                            text = new StringBuilder();
                            textLine = reader.getLocation().getLineNumber();
                        }
                    }
                    case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> {
                        if (text != null) {
                            text.append(reader.getText());
                        }
                    }
                    case XMLStreamConstants.END_ELEMENT -> {
                        if (text != null && path.equals(MODULE_PATH)) {
                            String value = text.toString().strip();
                            if (!value.isEmpty()) {
                                modules.add(new ModuleEntry(value, Math.max(1, textLine)));
                            }
                            text = null;
                        }
                        path.removeLast();
                    }
                    default -> {
                        // コメント・処理命令・空白は読まない
                    }
                }
            }
        } catch (XMLStreamException e) {
            Integer line = e.getLocation() != null && e.getLocation().getLineNumber() > 0
                    ? e.getLocation().getLineNumber()
                    : null;
            throw new FsaInputException(
                    pom,
                    line,
                    relativePath,
                    "pom.xml を XML として読めません（" + DisplayText.quote(e.getMessage()) + "）。",
                    "pom.xml の書き方（タグの閉じ忘れ・文字コードの宣言）を確かめてください。",
                    e);
        } finally {
            close(reader);
        }
        return modules;
    }

    private static FsaInputException error(
            Path pom, String relativePath, XMLStreamReader reader, String reason, String fix) {
        int line = reader.getLocation().getLineNumber();
        return new FsaInputException(pom, line > 0 ? line : null, relativePath, "pom.xml に" + reason, fix);
    }

    private static void close(@Nullable XMLStreamReader reader) {
        if (reader == null) {
            return;
        }
        try {
            reader.close();
        } catch (XMLStreamException e) {
            // メモリの上のバイト列を読むだけで、ファイルは開いていない。閉じられないのは内部の不具合
            throw new IllegalStateException("cannot close XML reader", e);
        }
    }
}
