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
package cherry.fsa.app;

import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;

/**
 * ツールの起動の入口。
 *
 * <p>Web の種類を「なし」に固定し、起動のロゴと起動時のログを出さず、コマンドの引数を Spring の設定値として読ませない（NFR7.4・NFR7.5）。
 */
@SpringBootConfiguration(proxyBeanMethods = false)
@Import(FsaConfiguration.class)
public class FsaApplication {

    /** 予期しない内部エラーの終了コード（BR10.3）。 */
    static final int EXIT_INTERNAL_ERROR = 3;

    /**
     * {@code java -jar} から呼ばれる入口。
     *
     * @param args コマンドの引数
     */
    public static void main(String[] args) {
        System.exit(run(args));
    }

    /**
     * ツールを起動し、終了コードを返す（{@link System#exit} は呼ばない）。
     *
     * <p>コンテキストは try-with-resources で受け取り、終了コードを取り出した後に必ず閉じる。
     *
     * @param args コマンドの引数
     * @return 終了コード
     */
    static int run(String[] args) {
        try (ConfigurableApplicationContext context = createApplication().run(args)) {
            return SpringApplication.exit(context);
        } catch (RuntimeException e) {
            // Spring Boot の起動そのものが失敗した（ツールの不具合）。終了コードは 3（reliability-design.md 1）
            System.err.println("内部エラー: ツールを起動できませんでした（" + e.getClass().getName() + "）");
            return EXIT_INTERNAL_ERROR;
        }
    }

    /**
     * 起動の設定を済ませた {@link SpringApplication} を作る。
     *
     * @return 起動の準備ができたアプリケーション
     */
    static SpringApplication createApplication() {
        SpringApplication application = new SpringApplication(FsaApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);
        application.setLogStartupInfo(false);
        application.setAddCommandLineProperties(false);
        application.setRegisterShutdownHook(false);
        return application;
    }
}
