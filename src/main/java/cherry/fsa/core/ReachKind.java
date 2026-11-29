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

/** 到達の種別（FR3.9）。この順で優先する。 */
public enum ReachKind {
    /** その機能の起点。 */
    ENTRY_POINT,
    /** 呼び出し箇所を辿って到達した。 */
    DIRECT,
    /** クラス単位の暗黙の紐づけ（呼び出し元のない注入のためのコンストラクタ・getter / setter を、同じクラスのほかのメソッドに到達した機能へ紐づけた。BR7.2・FR3.8）。 */
    IMPLICIT_CLASS_FALLBACK
}
