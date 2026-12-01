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
package cherry.fsa.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 続けられない入力の誤り（C7、BR11.1・BR6.1）。終了コードは 1。
 *
 * <p>何が（file・line・item）・なぜ（reason）・どう直すか（fix）を持つ。reason と fix は利用者に見せる日本語の文。
 *
 * <p>確かめの段階ごとに集めた誤り（{@link #problems()}、最大 {@value #MAX_REPORTED_PROBLEMS} 件）と、上限を超えた分の数（{@link
 * #omittedCount()}）も持つ。file・line・item・reason・fix は1件目の問題の値。
 */
public class FsaInputException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** 1回の表示に出す誤りの上限（BR6.1、Q6）。 */
    public static final int MAX_REPORTED_PROBLEMS = 20;

    @SuppressWarnings("serial") // Path は直列化しない（終了コードを決めるためだけに使う）
    private final transient @Nullable Path file;

    private final @Nullable Integer line;
    private final @Nullable String item;
    private final String reason;
    private final String fix;

    @SuppressWarnings("serial") // 誤りの一覧は直列化しない（表示のためだけに使う）
    private final transient List<InputProblem> problems;

    private final int omittedCount;

    /**
     * 入力の誤りを作る。
     *
     * @param file 誤りのあるファイル（なければ null）
     * @param line 行番号（分からなければ null）
     * @param item 項目の名前（なければ null）
     * @param reason なぜ誤りか
     * @param fix どう直すか
     */
    public FsaInputException(
            @Nullable Path file, @Nullable Integer line, @Nullable String item, String reason, String fix) {
        this(file, line, item, reason, fix, null);
    }

    /**
     * 原因の例外つきで入力の誤りを作る。
     *
     * @param file 誤りのあるファイル（なければ null）
     * @param line 行番号（分からなければ null）
     * @param item 項目の名前（なければ null）
     * @param reason なぜ誤りか
     * @param fix どう直すか
     * @param cause 原因の例外（なければ null）
     */
    public FsaInputException(
            @Nullable Path file,
            @Nullable Integer line,
            @Nullable String item,
            String reason,
            String fix,
            @Nullable Throwable cause) {
        this(List.of(new InputProblem(file, line, item, reason, fix)), 0, cause);
    }

    /**
     * 集めた誤りから入力の誤りを作る。
     *
     * @param problems 誤り（1 件以上、{@value #MAX_REPORTED_PROBLEMS} 件まで）
     * @param omittedCount 上限を超えて表示しない誤りの数
     */
    public FsaInputException(List<InputProblem> problems, int omittedCount) {
        this(problems, omittedCount, null);
    }

    private FsaInputException(List<InputProblem> problems, int omittedCount, @Nullable Throwable cause) {
        super(Objects.requireNonNull(problems, "problems").isEmpty() ? "no problem" : firstReason(problems), cause);
        if (problems.isEmpty()) {
            throw new IllegalArgumentException("problems must not be empty");
        }
        if (problems.size() > MAX_REPORTED_PROBLEMS) {
            throw new IllegalArgumentException("too many problems: " + problems.size());
        }
        if (omittedCount < 0) {
            throw new IllegalArgumentException("omittedCount must not be negative: " + omittedCount);
        }
        this.problems = List.copyOf(problems);
        this.omittedCount = omittedCount;
        InputProblem first = this.problems.getFirst();
        this.file = first.file();
        this.line = first.line();
        this.item = first.item();
        this.reason = first.reason();
        this.fix = first.fix();
    }

    private static String firstReason(List<InputProblem> problems) {
        return problems.getFirst().reason();
    }

    /**
     * 集めた誤りを、上限（{@value #MAX_REPORTED_PROBLEMS} 件）までに切って入力の誤りにする（BR6.1）。
     *
     * @param problems 集めた誤り（1 件以上。並びはそのまま使う）
     * @return 入力の誤り
     */
    public static FsaInputException of(List<InputProblem> problems) {
        int shown = Math.min(problems.size(), MAX_REPORTED_PROBLEMS);
        return new FsaInputException(problems.subList(0, shown), problems.size() - shown);
    }

    /**
     * 同じ確かめの段階で見つけた複数の入力の誤りを1つにまとめる（BR6.1：定義ファイルの段階では、エントリポイント定義と基盤コード定義の誤りを合わせて数える）。
     *
     * @param errors まとめる誤り（1 件以上。並びはそのまま使う）
     * @return まとめた入力の誤り
     */
    public static FsaInputException combine(List<FsaInputException> errors) {
        if (errors.isEmpty()) {
            throw new IllegalArgumentException("errors must not be empty");
        }
        if (errors.size() == 1) {
            return errors.getFirst();
        }
        List<InputProblem> all = new ArrayList<>();
        int omitted = 0;
        for (FsaInputException error : errors) {
            all.addAll(error.problems());
            omitted += error.omittedCount();
        }
        int shown = Math.min(all.size(), MAX_REPORTED_PROBLEMS);
        return new FsaInputException(all.subList(0, shown), omitted + all.size() - shown);
    }

    /**
     * 誤りのあるファイル。
     *
     * @return ファイル（なければ null）
     */
    public @Nullable Path file() {
        return file;
    }

    /**
     * 行番号。
     *
     * @return 行番号（分からなければ null）
     */
    public @Nullable Integer line() {
        return line;
    }

    /**
     * 項目の名前。
     *
     * @return 項目（なければ null）
     */
    public @Nullable String item() {
        return item;
    }

    /**
     * なぜ誤りか。
     *
     * @return 理由
     */
    public String reason() {
        return reason;
    }

    /**
     * どう直すか。
     *
     * @return 直し方
     */
    public String fix() {
        return fix;
    }

    /**
     * 表示する誤り（1〜{@value #MAX_REPORTED_PROBLEMS} 件）。
     *
     * @return 誤りの一覧
     */
    public List<InputProblem> problems() {
        return problems;
    }

    /**
     * 上限を超えて表示しない誤りの数。
     *
     * @return 数（なければ 0）
     */
    public int omittedCount() {
        return omittedCount;
    }
}
