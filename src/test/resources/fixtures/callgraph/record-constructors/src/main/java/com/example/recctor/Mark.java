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
package com.example.recctor;

/**
 * compact constructor からだけ呼ばれる目印（どの record の compact constructor に辺があるかを見分ける。レビューの指摘 R-01・R-02）。
 * 中身を持たないのは、外部の呼び出しの数（等号で確かめている）を変えないため。
 */
public final class Mark {

    private Mark() {}

    public static void pair(String value) {}

    public static void shell(String value) {}

    public static void core(String value) {}

    public static void entry(String value) {}

    public static void point(String value) {}
}
