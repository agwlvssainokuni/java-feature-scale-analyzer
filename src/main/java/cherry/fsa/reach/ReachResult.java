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
package cherry.fsa.reach;

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.MethodSignature;
import java.util.List;

/**
 * 到達の結果（C3）。
 *
 * @param reaches 到達（featureId・シグネチャの辞書順）
 * @param unreachedMethods どの機能からも到達しないメソッド（シグネチャの辞書順。BR7.4）
 * @param diagnostics 診断
 */
public record ReachResult(
        List<FeatureReach> reaches, List<MethodSignature> unreachedMethods, List<Diagnostic> diagnostics) {

    public ReachResult {
        reaches = List.copyOf(reaches);
        unreachedMethods = List.copyOf(unreachedMethods);
        diagnostics = List.copyOf(diagnostics);
    }
}
