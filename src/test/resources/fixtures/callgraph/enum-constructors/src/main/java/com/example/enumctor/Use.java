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

/** 各 enum の定数を使う起点（enum-ctor-cleanup FR2.1・FR2.2・FR2.4）。 */
public class Use {

    public Object color() {
        return Outer.Color.RED;
    }

    public Object size() {
        return DefaultOuter.Size.SMALL;
    }

    public Object level() {
        return Holder.Slot.Level.LOW;
    }

    public Object shape() {
        return Shapes.Shape.SQUARE;
    }

    public Object mode() {
        return Plain.Mode.ON;
    }

    public Object top() {
        return Top.ALPHA;
    }
}
