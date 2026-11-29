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
package cherry.fsa.suggest;

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.FsaInputException;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/**
 * 出力先の既存のファイルを上書きしない書き出し（BR3.2、NFR11.2〜NFR11.4、security-design.md 2）。
 *
 * <p>同じディレクトリの一時ファイルに書いてから、ハードリンクで出力先の名前を付ける。ハードリンクは名前が既にあれば（宛先のない記号リンクを含む）必ず失敗するので、確かめと名前付けの間に別のファイルができても上書きしない。ハードリンクを作れないときは
 * {@code CREATE_NEW} と {@code NOFOLLOW_LINKS} で直接書く。{@code Files.move} の {@code ATOMIC_MOVE} は既存のファイルを置き換えうるので使わない。
 */
final class TemplateFileWriter {

    /** どの経路で書いたか（テストで、ハードリンクの経路を通ったことを確かめる）。 */
    enum Route {
        /** 一時ファイルにハードリンクで名前を付けた。 */
        HARD_LINK,
        /** ハードリンクを作れず、CREATE_NEW で直接書いた。 */
        DIRECT
    }

    /** 一時ファイルの名前の頭。 */
    static final String TEMP_PREFIX = ".fsa-suggest-";

    /** 一時ファイルの名前の後ろ。 */
    static final String TEMP_SUFFIX = ".tmp";

    private static final int TEMP_ATTEMPTS = 16;
    private static final String OPTION = "--output";

    private final FileOps ops;
    private final RandomGenerator random;
    private final Consumer<String> warnings;

    /**
     * 書き出しを作る。
     *
     * @param ops ファイル操作
     * @param random 一時ファイルの名前の乱数
     * @param warnings 警告の書き先（標準エラー）
     */
    TemplateFileWriter(FileOps ops, RandomGenerator random, Consumer<String> warnings) {
        this.ops = Objects.requireNonNull(ops, "ops");
        this.random = Objects.requireNonNull(random, "random");
        this.warnings = Objects.requireNonNull(warnings, "warnings");
    }

    /**
     * 本番の書き出しを作る（{@link java.nio.file.Files}、{@link SecureRandom}、警告は標準エラー）。
     *
     * @return 書き出し
     */
    static TemplateFileWriter create() {
        return new TemplateFileWriter(FileOps.system(), new SecureRandom(), System.err::println);
    }

    /**
     * 出力先に、既存のファイルを上書きせずに書く。
     *
     * @param requested 出力先
     * @param content 内容
     * @return 書いた経路
     * @throws FsaInputException 出力先が既にある・親のディレクトリがない・書けないとき（終了コード 1）
     */
    Route writeNew(Path requested, byte[] content) {
        Path output = requested.toAbsolutePath().normalize();
        // 1. 既にある名前（ファイル・ディレクトリ・宛先のない記号リンク）は入力の誤り。親のディレクトリがないときも
        if (Files.exists(output, LinkOption.NOFOLLOW_LINKS)) {
            throw alreadyExists(output);
        }
        Path parent = output.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw new FsaInputException(
                    output, null, OPTION, "出力先のディレクトリがありません。", "既にあるディレクトリの中のパスを --output に指定してください。");
        }
        Path temp = null;
        try {
            // 2. 同じディレクトリの一時ファイルに書く（Files.createFile の既定の権限。NFR11.4）
            temp = createTemp(parent);
            ops.write(temp, content);
            // 3. ハードリンクで出力先の名前を付ける
            try {
                ops.createLink(output, temp);
                return Route.HARD_LINK;
            } catch (FileAlreadyExistsException e) {
                throw alreadyExists(output);
            } catch (UnsupportedOperationException | IOException e) {
                // 4. ハードリンクを作れない（理由は OS とロケールで違うので見分けない）。CREATE_NEW は既にある名前では必ず失敗する
                writeDirect(output, content);
                return Route.DIRECT;
            }
        } catch (IOException e) {
            throw new FsaInputException(
                    output,
                    null,
                    OPTION,
                    "出力先に書き込めませんでした（" + e.getClass().getSimpleName() + "）。",
                    "出力先のディレクトリの権限と空き容量を確かめるか、別の --output を指定してください。",
                    e);
        } finally {
            // 5. どの場合も一時ファイルを消す
            if (temp != null) {
                deleteTemp(temp);
            }
        }
    }

    private Path createTemp(Path parent) throws IOException {
        for (int attempt = 0; attempt < TEMP_ATTEMPTS; attempt++) {
            Path temp =
                    parent.resolve(TEMP_PREFIX + String.format(Locale.ROOT, "%016x", random.nextLong()) + TEMP_SUFFIX);
            try {
                ops.createFile(temp);
                return temp;
            } catch (FileAlreadyExistsException e) {
                // 同じ名前の一時ファイルがある：別の乱数で作り直す
            }
        }
        throw new IOException("cannot create a temporary file in " + parent);
    }

    private void writeDirect(Path output, byte[] content) throws IOException {
        OutputStream stream;
        try {
            stream = ops.newOutputStream(
                    output, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
        } catch (FileAlreadyExistsException e) {
            throw alreadyExists(output);
        }
        try (OutputStream out = stream) {
            out.write(content);
        } catch (IOException e) {
            // 書けなかったら、作った出力先を消す（壊れたファイルを残さない。NFR11.3）
            try {
                ops.delete(output);
            } catch (IOException suppressed) {
                e.addSuppressed(suppressed);
            }
            throw e;
        }
    }

    private void deleteTemp(Path temp) {
        try {
            ops.delete(temp);
        } catch (IOException e) {
            warnings.accept("警告：一時ファイルを消せませんでした：" + DisplayText.quote(temp.toString()));
        }
    }

    private static FsaInputException alreadyExists(Path output) {
        return new FsaInputException(
                output, null, OPTION, "出力先にファイルが既にあります（上書きしません）。", "別の --output を指定するか、既存のファイルを消してください。");
    }
}
