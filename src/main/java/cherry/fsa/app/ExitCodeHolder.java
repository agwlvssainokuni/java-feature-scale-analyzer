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
package cherry.fsa.app;

import org.springframework.boot.ExitCodeGenerator;

/**
 * コマンドが決めた終了コードを、Spring Boot の終了の仕組みへ渡す入れ物（reliability-design.md 1。code-generation-plan.md の Assumptions）。
 */
final class ExitCodeHolder implements ExitCodeGenerator {

    private volatile int exitCode;

    /**
     * 終了コードを入れる。
     *
     * @param exitCode 終了コード
     */
    void set(int exitCode) {
        this.exitCode = exitCode;
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
