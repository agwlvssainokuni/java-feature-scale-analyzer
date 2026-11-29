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
package com.example.unresolved;

import org.external.Client;
import org.external.Factory;

/** リフレクション・外部ライブラリの型の呼び出し・型の分からない受け手（FR3.6）。 */
public class Dyn {

    private Client client;

    public void run() throws Exception {
        Class<?> type = Class.forName("com.example.unresolved.Dyn");
        type.getMethod("run").invoke(this);
        client.send();
        Factory.create().start();
        local();
    }

    void local() {
    }
}
