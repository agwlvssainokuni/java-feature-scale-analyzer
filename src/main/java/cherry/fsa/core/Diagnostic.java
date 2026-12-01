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

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 続けられる問題の記録（C7 の recoverable、BR11.2）。
 *
 * @param severity 重さ
 * @param kind 種類
 * @param relativePath 対象ルートからの相対パス（分かるときだけ。ほかは null）
 * @param line 行番号（1 から。分かるときだけ。ほかは null）
 * @param message 英語の内部の説明（表示の文言は Messages が kind から作る）
 */
public record Diagnostic(
        Severity severity,
        DiagnosticKind kind,
        @Nullable String relativePath,
        @Nullable Integer line,
        String message) {

    public Diagnostic {
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(message, "message");
        if (line != null && line < 1) {
            throw new IllegalArgumentException("line must be 1 or more: " + line);
        }
    }

    /**
     * 警告の診断。
     *
     * @param kind 種類
     * @param relativePath 相対パス（なければ null）
     * @param line 行番号（なければ null）
     * @param message 英語の内部の説明
     * @return 診断
     */
    public static Diagnostic warning(
            DiagnosticKind kind, @Nullable String relativePath, @Nullable Integer line, String message) {
        return new Diagnostic(Severity.WARNING, kind, relativePath, line, message);
    }

    /**
     * 情報の診断。
     *
     * @param kind 種類
     * @param relativePath 相対パス（なければ null）
     * @param line 行番号（なければ null）
     * @param message 英語の内部の説明
     * @return 診断
     */
    public static Diagnostic info(
            DiagnosticKind kind, @Nullable String relativePath, @Nullable Integer line, String message) {
        return new Diagnostic(Severity.INFO, kind, relativePath, line, message);
    }
}
