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
package cherry.fsa.structure;

import cherry.fsa.core.FsaInternalException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * 構文解析と構文木の走査を動かす、スタックの大きさを決めた専用のスレッド（NFR9.3・NFR9.5、security-design.md 1）。
 *
 * <p>スレッドは JVM の中で1本だけ（デーモン）で、仕事を1つずつ順に動かす。このスレッドの上から呼べば、その場で動かす（入れ子の呼び出しで止まらない）。仕事の中で起きた例外と {@link Error}（{@link StackOverflowError} を含む）は、包まずにそのまま呼び出し元へ投げ直す。どれを捕まえるかは呼び出し元が決める。
 */
final class ParserThread {

    /** スレッドのスタックの大きさ（64 MB）。 */
    static final long STACK_SIZE = 64L * 1024 * 1024;

    /** スレッドの名前。 */
    static final String THREAD_NAME = "fsa-parser";

    private static final AtomicReference<Thread> THREAD = new AtomicReference<>();

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(null, runnable, THREAD_NAME, STACK_SIZE);
        thread.setDaemon(true);
        THREAD.set(thread);
        return thread;
    });

    private ParserThread() {}

    /**
     * 仕事を専用のスレッドの上で動かし、終わるまで待つ。
     *
     * @param <T> 結果の型
     * @param task 仕事
     * @return 仕事の結果
     */
    static <T> T call(Supplier<T> task) {
        if (Thread.currentThread() == THREAD.get()) {
            return task.get();
        }
        Future<T> future = EXECUTOR.submit(task::get);
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new FsaInternalException("interrupted while waiting for the parser thread", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Error error) {
                throw error;
            }
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new FsaInternalException("parser thread task failed", cause);
        }
    }

    /**
     * 呼び出したスレッドが専用のスレッドかどうか（テストで使う）。
     *
     * @return 専用のスレッドの上なら true
     */
    static boolean isParserThread() {
        return Thread.currentThread() == THREAD.get();
    }
}
