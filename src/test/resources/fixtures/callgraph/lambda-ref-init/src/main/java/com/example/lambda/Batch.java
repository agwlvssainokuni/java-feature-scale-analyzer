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
package com.example.lambda;

import java.util.List;

/** ラムダ・メソッド参照・無名クラス・初期化・static の初期化（FR3.3）。 */
public class Batch {

    private static final Registry REGISTRY = Registry.create();

    private final Service service;

    private final Helper helper = new Helper();

    {
        helper.prepare();
    }

    static {
        Registry.boot();
    }

    public Batch(Service service) {
        this.service = service;
    }

    public Batch() {
        this(new Service());
    }

    public void run(List<String> ids) {
        ids.forEach(id -> service.handle(id));
        ids.forEach(this::process);
        Runnable task = new Runnable() {
            @Override
            public void run() {
                service.finish();
            }
        };
        task.run();
    }

    void process(String id) {
    }
}
