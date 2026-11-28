# NFR Requirements の質問 — u4-inputs（入力の完成）

上流の成果物：`construction/u4-inputs/functional-design/functional-spec.md`・`rules.md`、`inception/requirements-analysis/requirements.md`（NFR4・NFR6・NFR10）、`inception/contract-design/contract-summary.md`（E1〜E4）。

u1 で決めた技術（Jackson 3 の YAML、picocli、Spring Boot）と、ネットワークへ接続しないこと・配布物のライセンスの決まりは聞き直しません。この Unit で新しく要る読み込みの道具のうち、選びようのある点だけを聞きます。pom.xml は JDK の XML の読み込み（StAX）で、glob は OS で結果が変わらないよう自前の変換で扱います（ライブラリを足さない。選択の余地がないため聞きません）。

## Q1. [開発] 基盤コード定義の CSV の読み込み（FR1.3、BR4.5）

A. Jackson の CSV の読み込み（`jackson-dataformat-csv`）を使う。Apache-2.0 で、すでに使っている Jackson 3 と同じ版で揃い（Spring Boot の BOM が版を決める）、RFC 4180 の引用の規則と、誤りの行番号を扱える。配布物に含める依存が1つ増えるので、許可した一覧に足す (Recommended：引用・改行を含む値・行番号などの細かい点を、実績のある部品に任せられ、YAML / JSON と同じ作りで読めるため)
B. RFC 4180 の読み込みを自分で書く（依存を増やさない。百行ほどのコードとテストが増える）
C. CSV は扱わない（要件の変更が要る）
X. Other (please specify)

[Answer]: A
