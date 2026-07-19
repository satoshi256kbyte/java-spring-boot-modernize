# Transform Custom 適用手順: Spring Boot 2.7 → 4.1（Java 25 LTS）モダナイズ

## 概要

Step1（Spring Boot 2.7 + Java 11）を最終的な Step2/Step3 の姿である
**Spring Boot 4.1.x + Java 25 LTS** まで、AWS Transform custom の
`AWS/spring-boot-version-upgrade` マネージド変換で直接アップグレードする手順です。

AWS公式ドキュメントによると、この変換は「Jackson 3 packages」「Spring Security 7 DSL」
「testing infrastructure」への対応を明記しており、javax→jakarta移行や
Security DSL更新に限らず、4.x系で必要になる変更まで含めて対象バージョンを問わず
自動化できる想定のツールです。そのため、変換対象を「Spring Boot 4.1.x / Java 25 LTS」
と明示的に指示して、2.7 → 4.1 を一度の変換で実行します。

それでもTransform Customの自動変換だけでは対応しきれない部分（依存関係の
バージョン整合など、エコシステム側の足並みの乱れに起因するもの）が実際には残ったため、
その部分だけを手動 + AI（仕様駆動開発）で補いました。

## 前提条件

- AWS Transform custom の CLI（`atx`）がインストール・設定済みであること
  （`aws` CLI のサブコマンドではなく、`atx` という独立した CLI ツールです。
  インストール手順は[こちら](https://docs.aws.amazon.com/transform/latest/userguide/custom-get-started.html)）
- AWS Transform custom へのアクセス権限があること

## 手順

### 1. AWS Transform custom CLI のセットアップ

```bash
# atx が利用可能か確認
atx --version

# 利用可能な変換定義の一覧を確認（AWS/spring-boot-version-upgrade が含まれているか）
atx custom def list
```

### 2. 変換の実行

`atx custom def exec` に、変換定義名・対象リポジトリ・ビルドコマンドを渡して実行します。
対象バージョンなどの詳細な指示は `--configuration` で渡す `additionalPlanContext`
（エージェントへの自然文での追加指示）で伝えます。

設定ファイルは [`config.yaml`](./config.yaml) としてこのリポジトリにコミット済みです。
中の `codeRepositoryPath: ./step1-legacy` は**リポジトリのルートディレクトリ
（`java-spring-boot-modernize/`）からの相対パス**で解決されるため、`atx` は必ず
リポジトリのルートディレクトリで実行してください（`transform-guide/` に `cd` した
状態で実行すると `step1-legacy` を見つけられません）。

```bash
# リポジトリのルートディレクトリで実行する
# 非対話モード（-x）+ 全ツール信頼（-t）で、CI/CDでも実行できる形で変換を実行
atx custom def exec --configuration file://transform-guide/config.yaml -x -t
```

`config.yaml` の中身（`additionalPlanContext` にAs-Is/To-Beと具体的な変更点を記載）:

```yaml
codeRepositoryPath: ./step1-legacy
transformationName: AWS/spring-boot-version-upgrade
buildCommand: mvn clean install
validationCommands: |
  mvn checkstyle:check
  mvn verify
additionalPlanContext: |
  ## 目的
  （中略。詳細は config.yaml 本体を参照）
```

`buildCommand` に加えて `validationCommands` も指定しています。これは変換後に実際に
ビルド・テストを実行させ、失敗した場合は原因を修正してから完了とするよう
エージェントに促すための、公式にドキュメント化された設定項目です
（[Build and Validation Commands](https://docs.aws.amazon.com/transform/latest/userguide/custom-workflows.html)）。

実際に一度実行してみたところ、静的な書き換え自体は正しくても
ビルド・テストまでは実行されておらず（`migration-results.yaml` に
`build_verification: "NOT_AVAILABLE - no JDK/Maven in build environment"`
と自己申告されていました）、以下3点の実行時エラーが残っていました。

| # | 内容 |
|---|------|
| 1 | `Dockerfile` のベースイメージが Java 11 のままで、`pom.xml` の `java.version: 25` と矛盾し、コンテナビルドが失敗する |
| 2 | `SecurityConfig.java` に未使用の import が残り、Checkstyleが失敗する |
| 3 | `flyway-core` の直接依存のままで `spring-boot-starter-flyway` に切り替わっておらず、Flyway自体が起動せずテーブルが作成されない |

この3点を`config.yaml`の`additionalPlanContext`に修正指示として明記し、
`validationCommands`を追加した上で再実行したところ、3点とも解消され、
`mvn verify`（ユニットテスト14件＋統合テスト11件）がBUILD SUCCESSになることを
実際に確認しました。ただし、再実行後も以下2点は残っており、手動で修正しました。

| # | 内容 |
|---|------|
| 4 | `pom.xml`の`description`が「Legacy (Spring Boot 2.7 + Java 11)」のまま巻き戻っていた |
| 5 | `maven-checkstyle-plugin`が3.3.1のままで、`includeTestSourceRoots`パラメータが認識されず警告が出ていた（テストソースがCheckstyle対象から漏れる可能性があった） |

つまり、`additionalPlanContext`と`validationCommands`による明示的な指示は
機能するものの、指示していない細部（文言の整合性、プラグインのバージョン）までは
完全にはカバーしきれない、というのが3回実行してみた結論です。

### 3. 変換結果の確認

変換完了後、以下のポイントを確認します。

#### pom.xml の変更確認

```bash
# Spring Boot バージョン
grep "spring-boot-starter-parent" step2-upgraded/pom.xml
# 期待値: <version>4.1.x</version>

# Java バージョン
grep "java.version" step2-upgraded/pom.xml
# 期待値: <java.version>25</java.version>

# MySQL Connector
grep "mysql-connector" step2-upgraded/pom.xml
# 期待値: mysql-connector-j（com.mysql グループ）
```

#### javax → jakarta 移行の確認

```bash
# javax.persistence が残っていないか確認
grep -r "javax.persistence" step2-upgraded/src/
# 期待値: 該当なし

# jakarta.persistence に置き換わっているか確認
grep -r "jakarta.persistence" step2-upgraded/src/
# 期待値: Entity, Repository 等で使用
```

#### Spring Security 7 DSL の確認

```bash
# WebSecurityConfigurerAdapter が消えているか
grep -r "WebSecurityConfigurerAdapter" step2-upgraded/src/
# 期待値: 該当なし

# SecurityFilterChain Bean に置き換わっているか
grep -r "SecurityFilterChain" step2-upgraded/src/
# 期待値: SecurityConfig.java で使用
```

#### Jackson 3 移行の確認

```bash
# テストコードの ObjectMapper が Jackson 3 パッケージになっているか
grep -r "tools.jackson.databind.ObjectMapper" step2-upgraded/src/test/
# 期待値: EmployeeRestControllerIT.java 等で使用
```

### 4. ビルドとテスト実行

```bash
cd step2-upgraded

# コンパイル確認
./mvnw compile

# ユニットテスト + 統合テスト
./mvnw verify

# E2Eテスト
./mvnw verify -Pe2e

# Lint チェック
./mvnw checkstyle:check
```

### 5. docker-compose での動作確認

```bash
docker-compose up --build
# ブラウザで http://localhost:8080 にアクセス
# admin / admin123 でログインし、CRUD 操作が正常に動作することを確認
```

## Transform Custom が自動処理する変更一覧

| カテゴリ | Before (Step1) | After (Step2) |
|----------|----------------|---------------|
| Spring Boot | 2.7.18 | 4.1.x |
| Java | 11 | 25 |
| 名前空間 | javax.persistence | jakarta.persistence |
| 名前空間 | javax.validation | jakarta.validation |
| 名前空間 | javax.servlet | jakarta.servlet |
| Security | WebSecurityConfigurerAdapter | SecurityFilterChain Bean |
| Security API | authorizeRequests() | authorizeHttpRequests() |
| Security API | antMatchers() | requestMatchers() |
| Security | and() チェーン | Lambda DSL |
| Jackson | Jackson 2（com.fasterxml.jackson） | Jackson 3（tools.jackson） |
| MySQL Connector | mysql:mysql-connector-java | com.mysql:mysql-connector-j |
| Thymeleaf Security | springsecurity5 | springsecurity6 |
| Hibernate Dialect | MySQL57Dialect | MySQLDialect |

## Transform Custom で対応しきれなかったもの

このセクションは当初、筆者が手動でStep1→Step2を移行した際に苦労した点をそのまま
リストにしていた。しかし実際に`atx custom def exec`を3回実行して検証した結果、
そのほとんどは「Transform Custom自体の限界」ではなかったことが分かったため、
実態に合わせて書き直している。

### 実際にはTransform Customが自動処理できていたもの

以下は手動移行時には筆者が気づかず苦労した点だが、Transform Customは
3回の実行すべてで、追加の指示なしに正しく処理していた。

| 項目 | 内容 |
|------|------|
| テスト用オートコンフィグの分割 | `@AutoConfigureMockMvc`・`@DataJpaTest`・`@AutoConfigureTestDatabase` の新パッケージへの移動・import修正を自動で実施 |
| Testcontainers のメジャーバージョン差 | mysql/junit-jupiter/selenium を旧来の個別アーティファクト名で追加するのではなく、`testcontainers-mysql`等の新しい統一アーティファクト名を使うことで、バージョン不整合の問題自体を回避していた |
| Checkstyle ルール強化 | `ConstantName`ルール厳格化に伴う小文字ロガー変数名（`logger`→`LOGGER`）のリネームを自動で実施 |

### additionalPlanContextへの明記が必要だったもの

以下は1回目・2回目の実行では自動処理されず、実際にビルド・テストを回して
初めて発覚した問題。ただし`config.yaml`の`additionalPlanContext`に修正指示を
明記し、`validationCommands`で検証させたところ、3回目の実行で解消された。
つまり「Transform Customでは対応不可能」ではなく「指示しないと気づかれない」
という性質のものだった。

| 項目 | 内容 |
|------|------|
| Flyway のスターター化 | `flyway-core` を直接依存させるだけでは動かず、`spring-boot-starter-flyway` 経由に切り替える必要があった（切り替えないと Flyway 自体が起動せず、テーブルが1つも作成されない） |
| Dockerfileのベースイメージ | `pom.xml`の`java.version`更新に対して`Dockerfile`のベースイメージがJava 11のまま放置されており、コンテナビルドが失敗する |
| 未使用importの残留 | 修正を試みた形跡（`CookieCsrfTokenRepository`のimport）だけが残り、実装には使われずCheckstyleが失敗する |

### 3回試行後も手動修正が必要だったもの

`additionalPlanContext`で明示的に指示した項目が解消された後も、
以下の細部は自動では直らず、手動で修正した。

| 項目 | 内容 |
|------|------|
| pom.xmlのdescription | 「Legacy (Spring Boot 2.7 + Java 11)」のまま巻き戻っており、実際の中身（4.1/25）と矛盾していた |
| maven-checkstyle-pluginのバージョン | 3.3.1のままで、`includeTestSourceRoots`パラメータが認識されない警告が出ていた |
| README.md | Step1のREADMEがそのままコピーされており、Step2向けの内容（タイトル・技術スタック表）に書き換わっていなかった |

### まとめ: どう治すべきか

Transform Customの「対応しきれない」問題の多くは、実は**ツールの限界ではなく
指示の具体性の問題**だった。したがって対処法は次の順序で考えるべき:

1. まず`buildCommand`・`validationCommands`を設定し、実際にビルド・テストを
   実行・検証させる（これをしないと問題自体が発覚しない）
2. 検証で見つかった問題を`additionalPlanContext`に自然文で追記し、再実行する
   （本ケースのFlyway・Dockerfile・未使用importは、この方法で実際に解消した）
3. それでも残る細部（文言・プラグインバージョンなど実害の小さいもの）は、
   都度手動で仕上げる。無理に自動化しようとせず、AIエージェントによる
   仕上げ作業として割り切るのが現実的

詳細なBefore/Afterコード例は [`conversion-notes.md`](./conversion-notes.md) を参照。

## CI/CD への組み込み（継続的なフレームワーク・ライブラリアップグレードの自動化）

AWS Transform custom の CLI（`atx`）は非対話モード（`-x`/`--non-interactive`、
`-t`/`--trust-all-tools`）を持っており、GitHub Actions 等の CI/CD パイプラインに
組み込んで定期実行できます。ポイントは、**デプロイ用パイプラインとは別の時間軸で動く**
ということです。Transform Custom は変換結果を PR として提案するところまでを担当し、
検証・マージ・デプロイは既存のパイプラインにそのまま乗せます。

```mermaid
flowchart LR
    subgraph DeployFlow["デプロイパイプライン（イベント駆動・高頻度）"]
        direction LR
        Push["push / PR"] --> Build["ビルド・テスト"] --> Deploy["デプロイ"]
    end

    subgraph TransformFlow["Transform Customパイプライン（定期実行・低頻度）"]
        direction LR
        Schedule["スケジュール実行\n(例: 月次 cron)"] --> Atx["atx custom def exec\n-x -t（非対話モード）"] --> PR["変換結果をPRとして作成"]
    end

    PR -->|"通常のPRとして合流"| Push
```

つまり、Transform Customが直接デプロイまで行うわけではなく、
「アップグレード変更を提案する」部分だけを自動化し、
「検証してデプロイする」部分は既存のデプロイパイプラインをそのまま流用する、という分離です。

## 手動対応が必要なケース（参考）

Transform Custom が自動変換するのは上記のパターンですが、
以下のケースでは手動確認や追加対応が必要です。

- カスタムの `javax.*` パッケージ利用（独自実装）
- Spring Security の複雑なカスタム認証フィルタ
- 非標準の Hibernate 型マッピング
- テストフレームワークのバージョン互換性問題

## 参考リンク

- AWS Transform custom CLI（`atx`）のインストール手順:

https://docs.aws.amazon.com/transform/latest/userguide/custom-get-started.html

- AWS Transform custom ドキュメント:

https://docs.aws.amazon.com/transform/latest/userguide/custom.html

- AWS マネージド変換一覧:

https://docs.aws.amazon.com/transform/latest/userguide/transform-aws-customs.html

- Spring Boot 3.0 Migration Guide:

https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-3.0-Migration-Guide
