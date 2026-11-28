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
package cherry.fsa.linecount;

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.LineClass;
import cherry.fsa.core.LineCounts;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * ファイルの行の分類（持ち主：LineClassifier）。
 *
 * @param relativePath 対象ルートからの相対パス
 * @param lineClasses 物理行ごとの分類（1 行目が添字 0。物理行の数と同じ長さ。BR1.5）
 * @param totals code / comment / blank の合計
 * @param hasBom 先頭に UTF-8 の BOM があったか（BR1.4）
 * @param lineTerminators ファイルの中で使われた改行の種類
 * @param decodedText BOM を除き、UTF-8 として読めないバイトを U+FFFD に置き換えた本文（BR1.6）。StructureAnalyzer は構文解析にこれを使い、ファイルを読み直さない
 * @param diagnostics 診断（ENCODING_INVALID など）
 * @param readFailureReason ファイルを読めなかった理由（BR5.2。読めたときは null）。読めなかったファイルは行を持たず、StructureAnalyzer が UNPARSED にしてこの理由を写す
 */
public record FileLineProfile(
        String relativePath,
        List<LineClass> lineClasses,
        LineCounts totals,
        boolean hasBom,
        Set<LineTerminator> lineTerminators,
        String decodedText,
        List<Diagnostic> diagnostics,
        String readFailureReason) {

    /** 改行の種類（BR1.4）。 */
    public enum LineTerminator {
        /** {@code \n} */
        LF,
        /** {@code \r\n} */
        CRLF,
        /** 単独の {@code \r} */
        CR
    }

    public FileLineProfile {
        Objects.requireNonNull(relativePath, "relativePath");
        lineClasses = List.copyOf(lineClasses);
        Objects.requireNonNull(totals, "totals");
        Set<LineTerminator> terminators = EnumSet.noneOf(LineTerminator.class);
        terminators.addAll(lineTerminators);
        lineTerminators = Collections.unmodifiableSet(terminators);
        Objects.requireNonNull(decodedText, "decodedText");
        diagnostics = List.copyOf(diagnostics);
        if (readFailureReason != null && (!lineClasses.isEmpty() || totals.total() != 0)) {
            throw new IllegalArgumentException("an unreadable file must have no lines: " + relativePath);
        }
    }

    /**
     * u1 の形（本文と改行の情報なし）で作る。テストの偽物などに使う。
     *
     * @param relativePath 対象ルートからの相対パス
     * @param lineClasses 物理行ごとの分類
     * @param totals code / comment / blank の合計
     * @param diagnostics 診断
     */
    public FileLineProfile(
            String relativePath, List<LineClass> lineClasses, LineCounts totals, List<Diagnostic> diagnostics) {
        this(relativePath, lineClasses, totals, false, Set.of(), "", diagnostics, null);
    }

    /**
     * 読めなかったファイルの、行のない分類を作る（BR5.2）。
     *
     * @param relativePath 対象ルートからの相対パス
     * @param reason 読めなかった理由（英語の内部の説明）
     * @return totals 0 で理由つきの分類
     */
    public static FileLineProfile unreadable(String relativePath, String reason) {
        return new FileLineProfile(
                relativePath,
                List.of(),
                LineCounts.ZERO,
                false,
                Set.of(),
                "",
                List.of(),
                Objects.requireNonNull(reason, "reason"));
    }

    /**
     * 読めなかったファイルかどうか。
     *
     * @return 読めなかったなら true
     */
    public boolean isUnreadable() {
        return readFailureReason != null;
    }

    /**
     * 行の分類を返す。
     *
     * @param line 行番号（1 から）
     * @return その行の分類
     */
    public LineClass lineClass(int line) {
        return lineClasses.get(line - 1);
    }
}
