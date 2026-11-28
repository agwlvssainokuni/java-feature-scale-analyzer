# Scalability Requirements — u1-walking-skeleton（最初の細い一本）

上流の成果物：`inception/requirements-analysis/requirements.md`（NFR1・NFR8）、`construction/u1-walking-skeleton/functional-design/functional-spec.md`・`rules.md`、`inception/contract-design/contract-summary.md`（C2〜C6 の部品のインターフェース）。回答は `nfr-requirements-questions.md`。

このツールは開発者の PC で1回ずつ実行する1つのプロセスで、利用者の数や負荷の増減はありません。増えうるのは「解析対象の大きさ」と「部品の機能」です。前者は NFR1 として u3・u5 が持ちます。u1 は後者、つまり後の Unit が部品を深めても全体を作り直さずに済む分け方（NFR8）を持ちます。

| ID | 要件 | 確かめ方 | 合否の基準 |
|---|---|---|---|
| NFR8.1 | 部品ごとにパッケージ `cherry.fsa.<部品名>` を分け、外に見せるのは契約のインターフェース・C1 の型・結果の型だけにする | ArchUnit のテスト | 部品の内部のクラスを別の部品が参照していれば check が失敗する |
| NFR8.2 | CoreModel と AllocationEngine は Spring に依存しない。ほかの部品の処理の本体も Spring に依存させず、Spring への登録は設定のクラスで行う | ArchUnit のテスト | 決めた部品が Spring の型を参照していれば check が失敗する |
| NFR8.3 | 部品を呼ぶ順番（WF1）は Cli だけが持ち、部品どうしは Cli を通さずに呼び合わない（components.md の依存の向きのとおり） | ArchUnit のテストで、components.md の依存の向きにない参照を禁じる | 依存の向きに反する参照があれば check が失敗する |
| NFR8.4 | 部品の差し替えができる：各部品は契約のインターフェースの実装として登録し、テストでは偽物の実装に差し替えられる | 按分の部品を、手で作った AllocationInput だけでテストできること | ほかの部品を動かさずに按分のテストが通る |

解析対象が大きくなったときの、メモリの使い方や並列化は u3・u5 で決めます。
