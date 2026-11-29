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

import java.util.List;

/** 各 record を new する入口（record-ctor-edges FR4.1・FR4.2・FR4.4・FR4.6・FR4.7・FR3.1、レビューの指摘 R-01・R-02）。 */
public class Factory {

    public Money money() {
        return new Money("JPY", 100L);
    }

    public Unit canonicalUnit() {
        return new Unit("a", 1, true);
    }

    public Unit shortUnit() {
        return new Unit("b", 2);
    }

    public Bag<Integer> bag() {
        return new Bag<>(List.of("x"), 1, Holder.Tag.RED, new int[] {1}, "l1", "l2");
    }

    public Plain plain() {
        return new Plain("p", 3);
    }

    public Outer.Inner inner() {
        return new Outer.Inner("i", 4);
    }

    public Outer.Inner shortInner() {
        return new Outer.Inner("j");
    }

    public Pair pair() {
        return new Pair("k", 1);
    }

    public Pair swappedPair() {
        return new Pair(2, "k");
    }

    public Pair longPair() {
        return new Pair("k", 3L);
    }

    public Shell shell() {
        return new Shell("s", 5);
    }

    public Shell shortShell() {
        return new Shell("t");
    }

    public Shell.Core core() {
        return new Shell.Core("c", 6);
    }

    public Shell.Core shortCore() {
        return new Shell.Core("d");
    }

    public Kind.Entry entry() {
        return new Kind.Entry("e", 7);
    }

    public Kind.Entry shortEntry() {
        return new Kind.Entry("f");
    }

    public void make() {
        money();
        canonicalUnit();
        shortUnit();
        bag();
        plain();
        inner();
        shortInner();
        pair();
        swappedPair();
        longPair();
        shell();
        shortShell();
        core();
        shortCore();
        entry();
        shortEntry();
        Locals.points();
    }
}
