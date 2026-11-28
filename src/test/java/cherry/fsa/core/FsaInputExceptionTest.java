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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 入力の誤りの集まりのテスト（BR6.1、entities.md の InputProblem・FsaInputException）。 */
class FsaInputExceptionTest {

    private static InputProblem problem(int line) {
        return new InputProblem(Path.of("e.yaml"), line, "features[" + line + "]", "理由" + line, "直し方" + line);
    }

    private static List<InputProblem> problems(int count) {
        List<InputProblem> list = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            list.add(problem(i));
        }
        return list;
    }

    @Test
    void singleProblemConstructorKeepsU1Fields() {
        FsaInputException e = new FsaInputException(Path.of("a.yaml"), 3, "item", "理由", "直し方");

        assertThat(e.problems()).containsExactly(new InputProblem(Path.of("a.yaml"), 3, "item", "理由", "直し方"));
        assertThat(e.omittedCount()).isZero();
        assertThat(e.getMessage()).isEqualTo("理由");
    }

    @Test
    void firstProblemFillsTheU1Fields() {
        FsaInputException e = FsaInputException.of(problems(3));

        assertThat(e.file()).isEqualTo(Path.of("e.yaml"));
        assertThat(e.line()).isEqualTo(1);
        assertThat(e.item()).isEqualTo("features[1]");
        assertThat(e.reason()).isEqualTo("理由1");
        assertThat(e.fix()).isEqualTo("直し方1");
        assertThat(e.problems()).hasSize(3);
    }

    @Test
    void keepsTwentyAndCountsTheRest() {
        FsaInputException e = FsaInputException.of(problems(23));

        assertThat(e.problems()).hasSize(20);
        assertThat(e.problems().getLast().line()).isEqualTo(20);
        assertThat(e.omittedCount()).isEqualTo(3);
        assertThat(FsaInputException.of(problems(20)).omittedCount()).isZero();
    }

    @Test
    void combinesErrorsOfOneStage() {
        FsaInputException entrypoints = FsaInputException.of(problems(15));
        FsaInputException platform = FsaInputException.of(problems(22));

        FsaInputException combined = FsaInputException.combine(List.of(entrypoints, platform));

        assertThat(combined.problems()).hasSize(20);
        assertThat(combined.omittedCount()).isEqualTo(15 + 22 - 20);
        assertThat(FsaInputException.combine(List.of(entrypoints))).isSameAs(entrypoints);
    }

    @Test
    void rejectsEmptyOrTooManyProblems() {
        assertThatThrownBy(() -> new FsaInputException(List.of(), 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FsaInputException(problems(21), 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FsaInputException(problems(1), -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FsaInputException.combine(List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new InputProblem(null, 0, null, "r", "f"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
