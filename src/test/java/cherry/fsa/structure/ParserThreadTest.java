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
package cherry.fsa.structure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** 構文解析の専用のスレッドと、括弧の入れ子の深さ（NFR9.3・NFR9.5）。 */
class ParserThreadTest {

    @Test
    void runsTheTaskOnTheDedicatedThread() {
        String name = ParserThread.call(() -> Thread.currentThread().getName());

        assertThat(name).isEqualTo(ParserThread.THREAD_NAME);
        assertThat(ParserThread.isParserThread()).isFalse();
        assertThat(ParserThread.call(ParserThread::isParserThread)).isTrue();
        assertThat(ParsedSources.empty().onParserThread(ParserThread::isParserThread))
                .isTrue();
    }

    @Test
    void nestedCallsRunInPlace() {
        int value = ParserThread.call(() -> ParserThread.call(() -> 41) + 1);

        assertThat(value).isEqualTo(42);
    }

    @Test
    void deepRecursionThatOverflowsTheDefaultStackSucceeds() {
        // 既定のスタック（数 MB）では足りず、64 MB なら足りる深さ
        assertThat(ParserThread.call(() -> depth(200_000))).isEqualTo(200_000);
    }

    @Test
    void stackOverflowIsRethrownAsIsAndTheThreadKeepsWorking() {
        assertThatThrownBy(() -> ParserThread.call(() -> depth(Integer.MAX_VALUE)))
                .isInstanceOf(StackOverflowError.class);

        assertThat(ParserThread.call(() -> "still alive")).isEqualTo("still alive");
    }

    @Test
    void runtimeExceptionsAndOtherErrorsAreRethrownUnwrapped() {
        assertThatThrownBy(() -> ParserThread.call(() -> {
                    throw new IllegalStateException("broken");
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("broken");
        assertThatThrownBy(() -> ParserThread.call(() -> {
                    throw new AssertionError("invariant");
                }))
                .isInstanceOf(AssertionError.class)
                .hasMessage("invariant");
    }

    @Test
    void nestingDepthIgnoresBracketsInCommentsStringsAndTextBlocks() {
        assertThat(NestingDepth.maxDepth("")).isZero();
        // class の { → m の { → 配列の初期化の {（[] と () はその時点で閉じている）
        assertThat(NestingDepth.maxDepth("class A { void m() { int[] a = {1}; } }"))
                .isEqualTo(3);
        assertThat(NestingDepth.maxDepth("""
                class A {
                    // ((((((
                    /* {{{{{{ */
                    String s = "((((((\\"((((";
                    char c = '(';
                    String t = \"""
                        [[[[[[
                        \""";
                }
                """)).isEqualTo(1);
        // 閉じ括弧が多すぎても 0 より下にはしない
        assertThat(NestingDepth.maxDepth(")))((")).isEqualTo(2);
    }

    private static int depth(int remaining) {
        return remaining == 0 ? 0 : 1 + depth(remaining - 1);
    }
}
