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
package com.example.enumctor;

/** どのコンストラクタが呼ばれたかを辺で見分けるための目印（中身は空）。 */
public final class Mark {

    private Mark() {}

    public static void outer(String name) {}

    public static void color(String name) {}

    public static void size(String name) {}

    public static void holder(String name) {}

    public static void level(String name) {}

    public static void shapes(String name) {}

    public static void shape(String name) {}

    public static void plain(String name) {}

    public static void mode(String name) {}

    public static void top(String name) {}
}
