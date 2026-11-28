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
package fixture.measurement;

import java.util.List;

class LambdaAnonymousLocal {
    void run(List<String> items) {
        items.forEach(item -> {
            System.out.println(item);
        });
        Runnable task = new Runnable() {
            @Override
            public void run() {
                System.out.println("anonymous");
            }
        };
        class Local {
            void hello() {
                System.out.println("local");
            }
        }
        new Local().hello();
        task.run();
    }
}
