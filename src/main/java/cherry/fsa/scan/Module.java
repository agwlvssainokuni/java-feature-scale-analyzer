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

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * モジュール（持ち主：ProjectScanner。u4 の entities.md）。
 *
 * @param modulePath モジュールのパス（対象ルートからのディレクトリの相対パス、{@code /} 区切り。ルートは {@code "."}。BR1.5）
 * @param buildSystem ビルドの仕組み（u1 との互換のため残す。{@code buildSystems} の最初の1つ（MAVEN を先）、空なら NONE）
 * @param buildSystems このモジュールを見つけたビルドの仕組み（Maven と Gradle の両方で見つかれば両方。ビルド定義がなければ空。BR1.1）
 * @param excluded {@code --module}・{@code --exclude-module} で対象から外したか（外したモジュールのファイルは列挙しない。BR1.6）
 */
public record Module(String modulePath, BuildSystem buildSystem, Set<BuildSystem> buildSystems, boolean excluded) {

    /** ルートのモジュールのパス。 */
    public static final String ROOT = ".";

    /** ビルドの仕組み。 */
    public enum BuildSystem {
        /** ビルド定義で見つけたものではない（ルートだけで、ビルド定義がない）。 */
        NONE,
        /** Maven（pom.xml の modules）。 */
        MAVEN,
        /** Gradle（settings.gradle(.kts) の include）。 */
        GRADLE
    }

    public Module {
        Objects.requireNonNull(modulePath, "modulePath");
        Objects.requireNonNull(buildSystem, "buildSystem");
        EnumSet<BuildSystem> systems = EnumSet.noneOf(BuildSystem.class);
        systems.addAll(buildSystems);
        if (systems.contains(BuildSystem.NONE)) {
            throw new IllegalArgumentException("buildSystems must not contain NONE");
        }
        if (buildSystem != primary(systems)) {
            throw new IllegalArgumentException("buildSystem must be the first of buildSystems: " + buildSystem);
        }
        buildSystems = Collections.unmodifiableSet(systems);
    }

    /**
     * u1 との互換の形で作る（除外していないモジュール）。
     *
     * @param modulePath モジュールのパス
     * @param buildSystem ビルドの仕組み（NONE なら buildSystems は空）
     */
    public Module(String modulePath, BuildSystem buildSystem) {
        this(modulePath, buildSystem, buildSystem == BuildSystem.NONE ? Set.of() : Set.of(buildSystem), false);
    }

    /**
     * 見つけたビルドの仕組みから作る。
     *
     * @param modulePath モジュールのパス
     * @param buildSystems 見つけたビルドの仕組み
     * @param excluded 対象から外したか
     * @return モジュール
     */
    public static Module of(String modulePath, Set<BuildSystem> buildSystems, boolean excluded) {
        EnumSet<BuildSystem> systems = EnumSet.noneOf(BuildSystem.class);
        systems.addAll(buildSystems);
        return new Module(modulePath, primary(systems), systems, excluded);
    }

    private static BuildSystem primary(Set<BuildSystem> systems) {
        if (systems.contains(BuildSystem.MAVEN)) {
            return BuildSystem.MAVEN;
        }
        return systems.contains(BuildSystem.GRADLE) ? BuildSystem.GRADLE : BuildSystem.NONE;
    }
}
