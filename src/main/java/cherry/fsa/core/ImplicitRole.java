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

/** メソッドの暗黙の役割（FR2.5）。この順で優先する。u1 が付けるのは ENTRY_POINT と NORMAL だけ（BR4.5）。 */
public enum ImplicitRole {
    /** エントリポイントに指定されたメソッド。 */
    ENTRY_POINT,
    /** 注入のためのコンストラクタ（u2）。 */
    INJECT_CONSTRUCTOR,
    /** getter / setter（u2）。 */
    GETTER_SETTER,
    /** それ以外。 */
    NORMAL
}
