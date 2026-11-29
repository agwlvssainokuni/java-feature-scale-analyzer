# Security Test Instructions — enum の this(...) の修正と互換のコードの片づけ

対象の目標は次の 2 つです。

- NFR3：通信しない・読み込むものを変えない
- FR7：公開のリポジトリに手元の PC の情報（ホームディレクトリのパス・ユーザー名）を入れない

## 1. 通信の禁止の規則（NFR3）

`./gradlew check` に入っている ArchUnit の規則（`src/test/java/cherry/fsa/ArchitectureRulesTest.java`）が通ることで確かめます。この作業で変えたのは C5 の注釈だけで、規則（通信の禁止、`onlyTypeResolutionAttachesASymbolResolver`）は変えていません。

```bash
./gradlew test --tests 'cherry.fsa.ArchitectureRulesTest'
```

## 2. 通信を禁じた sandbox での実行（NFR3、macOS）

```bash
P='(version 1)(allow default)(deny network*)'
sandbox-exec -p "$P" curl -sS -m 5 https://example.com -o /dev/null        # 対照：失敗すること
sandbox-exec -p "$P" java -jar build/libs/feature-scale-analyzer-0.1.3.jar analyze \
  --config samples/self-analysis/fsa.yaml --output-dir build/bt-evidence/sandbox/out
```

期待する結果：analyze が終了コード 0 で終わり、標準エラーが空、総量の整合が OK で、`result/` がサンプル（`20261129T104629Z-c28cc609`）と、runId を除いて一致する。

## 3. サンプルに手元の PC の情報がないこと（FR7）

```bash
for p in '/Users/' '/home/' 'C:\Users' 'C:\\Users' 'C:/Users' '/private/' '/var/folders' "$(id -un)"; do
  printf '%s -> %s\n' "$p" "$(grep -rniF -- "$p" samples/ | wc -l | tr -d ' ')"
done
```

期待する結果：大文字と小文字を区別せずに探して、すべて 0 件。

## 4. 依存の脆弱性

同梱のライブラリは変えていません。Dependabot の開いている警告が 0 件であることを確かめます。

```bash
gh api 'repos/{owner}/{repo}/dependabot/alerts?state=open' --jq 'length'    # → 0
```

## 5. 結果

`test-results.md` の 4 を参照してください。
